package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.codec.FactoryDefaultsCodec
import com.github.iscle.gladendsp.data.protocol.codec.FilterCodec
import com.github.iscle.gladendsp.data.protocol.codec.IdentificationCodec
import com.github.iscle.gladendsp.data.protocol.codec.LevelCodec
import com.github.iscle.gladendsp.data.protocol.codec.MixerCodec
import com.github.iscle.gladendsp.data.protocol.codec.MixerThresholdCodec
import com.github.iscle.gladendsp.data.protocol.codec.PhaseShiftCodec
import com.github.iscle.gladendsp.data.protocol.codec.PinCodec
import com.github.iscle.gladendsp.data.protocol.codec.PresetChangeCodec
import com.github.iscle.gladendsp.data.protocol.codec.TimeDelayCodec
import com.github.iscle.gladendsp.data.protocol.codec.VolumeAdaptionCodec
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * Request/response layer over the raw serial link; the only code that talks to
 * the device. One method per operation of `Gladen.Six2Eight.DataExchanger`.
 *
 * Follows the Windows app's timing: 500 ms per reply (2.5 s for the EEPROM write
 * behind the factory defaults), three attempts, and a 20 ms pause between calls.
 * Requests never overlap.
 *
 * @param incoming raw bytes from the active transport.
 */
class DataExchanger(
    incoming: Flow<ByteArray>,
    private val send: suspend (ByteArray) -> Result<Unit>,
    scope: CoroutineScope,
    private val firmwareVersion: () -> Double,
    private val sampleRateHz: () -> Int,
    private val time: TimeSource,
) {
    private val mutex = Mutex()
    private val received = Channel<ByteArray>(Channel.UNLIMITED)

    private var lastCall: TimeMark? = null

    @Volatile
    private var lastReply: TimeMark = time.markNow()

    /** Whether the last request got any bytes back, even if they were not a valid reply. */
    @Volatile
    var receivedNoise = false
        private set

    /** How long the device has not been heard; it may be gone. */
    fun silence(): Duration = lastReply.elapsedNow()

    init {
        scope.launch { incoming.collect { received.send(it) } }
    }

    /** Asks for [model]. A device of another kind may answer with its own tag, or not at all. */
    suspend fun identify(model: DspModel, attempts: Int = ATTEMPTS): Result<DeviceInfo> = call(
        request = IdentificationCodec.encodeRequest(model),
        expected = ExpectedReply(Opcodes.IDENTIFICATION_RX, IdentificationCodec.REPLY_LENGTH),
        attempts = attempts,
        decode = IdentificationCodec::decodeReply,
    )

    /** @param mute keeps the outputs silent until the next preset change without it. */
    suspend fun changePreset(target: PresetSlot, mute: Boolean = false): Result<Unit> =
        write(PresetChangeCodec.encodeWrite(target, mute), Opcodes.PRESET_CHANGE_RX)

    suspend fun readTimeDelay(preset: PresetSlot): Result<TimeDelaySettings> = call(
        TimeDelayCodec.encodeRead(preset),
        ExpectedReply(Opcodes.TIME_DELAY_RX, TimeDelayCodec.REPLY_LENGTH),
    ) { TimeDelayCodec.decodeRead(it, sampleRate()) }

    suspend fun writeTimeDelay(preset: PresetSlot, delays: TimeDelaySettings): Result<Unit> =
        write(TimeDelayCodec.encodeWrite(preset, delays, sampleRate()), Opcodes.TIME_DELAY_RX)

    suspend fun readLevels(preset: PresetSlot): Result<LevelSettings> = call(
        LevelCodec.encodeRead(preset),
        ExpectedReply(Opcodes.GAIN_LEVEL_RX, LevelCodec.REPLY_LENGTH),
        decode = LevelCodec::decodeRead,
    )

    suspend fun writeLevels(preset: PresetSlot, levels: LevelSettings): Result<Unit> =
        write(LevelCodec.encodeWrite(preset, levels, firmwareVersion()), Opcodes.GAIN_LEVEL_RX)

    suspend fun readPhase(preset: PresetSlot): Result<PhaseSettings> = call(
        PhaseShiftCodec.encodeRead(preset),
        ExpectedReply(Opcodes.PHASE_SHIFT_RX, PhaseShiftCodec.REPLY_LENGTH),
        decode = PhaseShiftCodec::decodeRead,
    )

    suspend fun writePhase(preset: PresetSlot, phase: PhaseSettings): Result<Unit> =
        write(PhaseShiftCodec.encodeWrite(preset, phase), Opcodes.PHASE_SHIFT_RX)

    /** Fails with [UninitializedDeviceException] when the slot has never been written. */
    suspend fun readFilter(preset: PresetSlot, componentIndex: Int): Result<BiQuadFilter> = call(
        FilterCodec.encodeRead(preset, componentIndex),
        ExpectedReply(Opcodes.FILTER_RX, FilterCodec.REPLY_LENGTH, componentIndex.toByte()),
        decode = FilterCodec::decodeReply,
    )

    suspend fun writeFilter(preset: PresetSlot, componentIndex: Int, filter: BiQuadFilter): Result<Unit> = write(
        FilterCodec.encodeWrite(preset, componentIndex, filter, sampleRateHz().toDouble()),
        Opcodes.FILTER_RX,
    )

    /** @param mixerInput 1-based index of the mixer source. */
    suspend fun readMixerMatrix(preset: PresetSlot, mixerInput: Int): Result<IntArray> = call(
        MixerCodec.encodeReadMatrix(preset, mixerInput),
        ExpectedReply(Opcodes.MIXER_RX, MixerCodec.REPLY_LENGTH, mixerInput.toByte()),
        decode = MixerCodec::decodeMatrix,
    )

    suspend fun writeMixerMatrix(preset: PresetSlot, mixerInput: Int, matrixPercent: IntArray): Result<Unit> =
        write(MixerCodec.encodeWriteMatrix(preset, mixerInput, matrixPercent), Opcodes.MIXER_RX)

    suspend fun readMixerThreshold(preset: PresetSlot): Result<MixerThresholdCodec.Decoded> = call(
        MixerThresholdCodec.encodeRead(preset),
        ExpectedReply(Opcodes.MIXER_THRESHOLD_RX, MixerThresholdCodec.REPLY_LENGTH),
        decode = MixerThresholdCodec::decodeRead,
    )

    suspend fun writeMixerThreshold(preset: PresetSlot, mixer: MixerSettings): Result<Unit> =
        write(MixerThresholdCodec.encodeWrite(preset, mixer), Opcodes.MIXER_THRESHOLD_RX)

    suspend fun writeVolumeAdaption(preset: PresetSlot, enabled: Boolean): Result<Unit> =
        write(VolumeAdaptionCodec.encodeWrite(preset, enabled), Opcodes.VOLUME_ADAPTION_RX)

    /** The PIN protecting the device, or null when there is none. */
    suspend fun readPin(preset: PresetSlot): Result<String?> = call(
        PinCodec.encodeRead(preset),
        ExpectedReply(Opcodes.MIXER_RX, MixerCodec.REPLY_LENGTH, PinCodec.PORT),
    ) { Reply(PinCodec.decode(it)) }.map { it.value }

    suspend fun writePin(preset: PresetSlot, pin: String?): Result<Unit> =
        write(PinCodec.encodeWrite(preset, pin), Opcodes.MIXER_RX)

    /** Resets the remote control's adjustments; it does not touch the tuning. */
    suspend fun writeFactoryDefaults(preset: PresetSlot): Result<Unit> = write(
        FactoryDefaultsCodec.encodeWrite(preset),
        Opcodes.FACTORY_DEFAULTS_RX,
        timeout = FACTORY_DEFAULTS_TIMEOUT,
    )

    private class Reply<T>(val value: T)

    private fun sampleRate() = SampleRate.fromHz(sampleRateHz())

    /** Sends a write and checks the result code the device confirms it with. */
    private suspend fun write(
        request: Frame,
        replyCmd: Byte,
        timeout: Duration = REPLY_TIMEOUT,
    ): Result<Unit> = call(
        request = request,
        expected = ExpectedReply(replyCmd, ExpectedReply.ACK_LENGTH),
        timeout = timeout,
    ) { reply ->
        val code = reply.payload[0].toInt() and 0xFF
        if (code != 0) throw ProblemException(Problem.Rejected(code))
    }

    private suspend fun <T : Any> call(
        request: Frame,
        expected: ExpectedReply,
        timeout: Duration = REPLY_TIMEOUT,
        attempts: Int = ATTEMPTS,
        decode: (Frame) -> T?,
    ): Result<T> = mutex.withLock {
        var failure: Exception = ProblemException(Problem.NoAnswer)
        for (attempt in 1..attempts) {
            if (attempt > 1) delay(RETRY_DELAY)
            try {
                val reply = exchange(request, expected, timeout)
                    ?: throw ProblemException(Problem.NoAnswer)
                return@withLock Result.success(
                    decode(reply) ?: throw ProblemException(Problem.UnreadableAnswer),
                )
            } catch (e: UninitializedDeviceException) {
                return@withLock Result.failure(e)
            } catch (e: IOException) {
                Timber.w("op=0x%02X port=%d attempt %d/%d: %s", request.cmd, request.port, attempt, attempts, e.message)
                failure = e
            }
        }
        Result.failure(failure)
    }

    private suspend fun exchange(request: Frame, expected: ExpectedReply, timeout: Duration): Frame? {
        lastCall?.let { delay(INTER_CALL_GAP - it.elapsedNow()) }
        while (received.tryReceive().isSuccess) Unit
        receivedNoise = false

        send(request.encode()).getOrThrow()
        val assembler = ReplyAssembler(expected)
        val reply = withTimeoutOrNull(timeout) {
            var frame: Frame? = null
            while (frame == null) {
                val bytes = received.receive()
                receivedNoise = true
                frame = assembler.offer(bytes)
            }
            frame
        }
        lastCall = time.markNow()
        if (reply != null) lastReply = time.markNow()
        return reply
    }

    private companion object {
        const val ATTEMPTS = 3
        val REPLY_TIMEOUT = 500.milliseconds
        val FACTORY_DEFAULTS_TIMEOUT = 2_500.milliseconds
        val INTER_CALL_GAP = 20.milliseconds
        val RETRY_DELAY = 100.milliseconds
    }
}
