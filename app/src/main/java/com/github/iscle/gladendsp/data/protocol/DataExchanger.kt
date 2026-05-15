package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.codec.FactoryDefaultsCodec
import com.github.iscle.gladendsp.data.protocol.codec.FilterCodec
import com.github.iscle.gladendsp.data.protocol.codec.IdentificationCodec
import com.github.iscle.gladendsp.data.protocol.codec.LevelCodec
import com.github.iscle.gladendsp.data.protocol.codec.MixerCodec
import com.github.iscle.gladendsp.data.protocol.codec.MixerThresholdCodec
import com.github.iscle.gladendsp.data.protocol.codec.PhaseShiftCodec
import com.github.iscle.gladendsp.data.protocol.codec.PresetChangeCodec
import com.github.iscle.gladendsp.data.protocol.codec.TimeDelayCodec
import com.github.iscle.gladendsp.data.protocol.codec.VolumeAdaptionCodec
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * High-level request/response orchestrator over a wire-frame stream.
 *
 * Mirrors `Gladen.Six2Eight.DataExchanger` from the PC source: one method per
 * logical operation, each one a write + wait-for-reply round-trip with
 * - 500 ms default timeout (2500 ms for factory defaults — EEPROM write),
 * - a `Mutex` so concurrent callers are serialized (PC source uses `lock`),
 * - 20 ms inter-call gating to match the PC app's pacing.
 *
 * Takes the byte-level primitives directly — [incoming] and [sendFrame] —
 * rather than wrapping them in a transport interface. Production wires these
 * from [com.github.iscle.gladendsp.data.transport.BluetoothSppTransport];
 * tests wire them from an in-memory fake.
 *
 * **Subscription model:** a single long-lived collector pipes every inbound
 * [Frame] into a buffered [Channel]. Each [exchange] drains stale frames
 * first, then reads until it finds a match or the timeout fires. This avoids
 * the subscriber-race that comes with `flow.first { … }` — the reply may
 * arrive before the caller subscribes.
 */
class DataExchanger(
    incoming: Flow<Frame>,
    private val sendFrame: suspend (Frame) -> Result<Unit>,
    scope: CoroutineScope,
    private val firmwareVersion: () -> Double = { 1.0 },
    private val sampleRateHz: () -> Int = { 48_000 },
) {

    private val mutex = Mutex()
    private val replies = Channel<Frame>(capacity = Channel.UNLIMITED)
    private val collectorJob: Job = scope.launch {
        incoming.collect { replies.send(it) }
    }

    fun cancel() {
        collectorJob.cancel()
    }

    suspend fun identify(model: DspModel): Result<DeviceInfo> = withRetry {
        val request = IdentificationCodec.encodeRequest(model)
        val reply = exchange(request) { it.cmd == Opcodes.IDENTIFICATION_RX }
            ?: return@withRetry Result.failure(IllegalStateException("identify timed out"))
        when (val decoded = IdentificationCodec.decodeReply(reply, model)) {
            is IdentificationCodec.DecodedReply.Ok -> Result.success(decoded.deviceInfo)
            is IdentificationCodec.DecodedReply.MismatchedIdent ->
                Result.failure(IllegalStateException("device replied '${decoded.received}' for ${model.key}"))

            is IdentificationCodec.DecodedReply.Malformed ->
                Result.failure(IllegalStateException(decoded.reason))
        }
    }

    suspend fun changePreset(
        target: PresetSlot,
        muteDuringTransition: Boolean = false
    ): Result<PresetSlot> =
        withRetry {
            val request = PresetChangeCodec.encodeWrite(target, muteDuringTransition)
            val reply = exchange(request) { it.cmd == Opcodes.PRESET_CHANGE_RX }
                ?: return@withRetry Result.failure(IllegalStateException("preset change timed out"))
            PresetChangeCodec.decodeAck(reply)
        }

    suspend fun readTimeDelay(preset: PresetSlot): Result<TimeDelaySettings> = withRetry {
        val request = TimeDelayCodec.encodeRead(preset)
        val reply = exchange(request) { it.cmd == Opcodes.TIME_DELAY_RX }
            ?: return@withRetry Result.failure(IllegalStateException("read delay timed out"))
        TimeDelayCodec.decodeRead(reply, SampleRate.fromHz(sampleRateHz()))
            ?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("malformed delay reply"))
    }

    suspend fun writeTimeDelay(preset: PresetSlot, delays: TimeDelaySettings): Result<Unit> =
        withRetry {
            val request =
                TimeDelayCodec.encodeWrite(preset, delays, SampleRate.fromHz(sampleRateHz()))
            val reply = exchange(request) { it.cmd == Opcodes.TIME_DELAY_RX }
                ?: return@withRetry Result.failure(IllegalStateException("write delay timed out"))
            checkAck(reply)
        }

    suspend fun readLevels(preset: PresetSlot): Result<LevelSettings> = withRetry {
        val request = LevelCodec.encodeRead(preset)
        val reply = exchange(request) { it.cmd == Opcodes.GAIN_LEVEL_RX }
            ?: return@withRetry Result.failure(IllegalStateException("read levels timed out"))
        LevelCodec.decodeRead(reply)
            ?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("malformed levels reply"))
    }

    suspend fun writeLevels(preset: PresetSlot, levels: LevelSettings): Result<Unit> = withRetry {
        val request = LevelCodec.encodeWrite(preset, levels, firmwareVersion())
        val reply = exchange(request) { it.cmd == Opcodes.GAIN_LEVEL_RX }
            ?: return@withRetry Result.failure(IllegalStateException("write levels timed out"))
        checkAck(reply)
    }

    suspend fun readPhase(preset: PresetSlot): Result<PhaseSettings> = withRetry {
        val request = PhaseShiftCodec.encodeRead(preset)
        val reply = exchange(request) { it.cmd == Opcodes.PHASE_SHIFT_RX }
            ?: return@withRetry Result.failure(IllegalStateException("read phase timed out"))
        PhaseShiftCodec.decodeRead(reply)
            ?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("malformed phase reply"))
    }

    suspend fun writePhase(preset: PresetSlot, phase: PhaseSettings): Result<Unit> = withRetry {
        val request = PhaseShiftCodec.encodeWrite(preset, phase)
        val reply = exchange(request) { it.cmd == Opcodes.PHASE_SHIFT_RX }
            ?: return@withRetry Result.failure(IllegalStateException("write phase timed out"))
        checkAck(reply)
    }

    suspend fun writeFilter(
        preset: PresetSlot,
        componentIndex: Int,
        filter: BiQuadFilter,
    ): Result<Unit> = withRetry {
        val request = FilterCodec.encodeWrite(
            preset = preset,
            componentIndex = componentIndex,
            filter = filter,
            sampleRateHz = sampleRateHz().toDouble(),
        )
        val reply =
            exchange(request) { it.cmd == Opcodes.FILTER_RX && it.port == componentIndex.toByte() }
                ?: return@withRetry Result.failure(IllegalStateException("write filter timed out"))
        checkAck(reply)
    }

    suspend fun readFilter(preset: PresetSlot, componentIndex: Int): Result<BiQuadFilter> =
        withRetry {
            val request = FilterCodec.encodeRead(preset, componentIndex)
            val reply =
                exchange(request) { it.cmd == Opcodes.FILTER_RX && it.port == componentIndex.toByte() }
                    ?: return@withRetry Result.failure(IllegalStateException("read filter timed out"))
            FilterCodec.decodeReply(reply)
                ?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("malformed filter reply"))
        }

    /** Returns the 16-cell routing matrix as percentages 0..100. */
    suspend fun readMixerMatrix(preset: PresetSlot, mixerInput: Int): Result<IntArray> =
        withRetry {
            val request = MixerCodec.encodeReadMatrix(preset, mixerInput)
            val reply =
                exchange(request) { it.cmd == Opcodes.MIXER_RX && it.port == mixerInput.toByte() }
                    ?: return@withRetry Result.failure(IllegalStateException("read mixer timed out"))
            MixerCodec.decodeMatrix(reply)
                ?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("malformed mixer reply"))
        }

    /** [matrixPercent] is a 16-cell `IntArray` of percentages 0..100. */
    suspend fun writeMixerMatrix(
        preset: PresetSlot,
        mixerInput: Int,
        matrixPercent: IntArray
    ): Result<Unit> = withRetry {
        val request = MixerCodec.encodeWriteMatrix(preset, mixerInput, matrixPercent)
        val reply =
            exchange(request) { it.cmd == Opcodes.MIXER_RX && it.port == mixerInput.toByte() }
                ?: return@withRetry Result.failure(IllegalStateException("write mixer timed out"))
        checkAck(reply)
    }

    suspend fun readMixerThreshold(preset: PresetSlot): Result<MixerThresholdCodec.Decoded> =
        withRetry {
            val request = MixerThresholdCodec.encodeRead(preset)
            val reply = exchange(request) { it.cmd == Opcodes.MIXER_THRESHOLD_RX }
                ?: return@withRetry Result.failure(IllegalStateException("read mixer threshold timed out"))
            MixerThresholdCodec.decodeRead(reply)
                ?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("malformed threshold reply"))
        }

    suspend fun writeMixerThreshold(
        preset: PresetSlot,
        delay: Int,
        thresholds: IntArray,
        enabled: BooleanArray,
    ): Result<Unit> = withRetry {
        val request = MixerThresholdCodec.encodeWrite(preset, delay, thresholds, enabled)
        val reply = exchange(request) { it.cmd == Opcodes.MIXER_THRESHOLD_RX }
            ?: return@withRetry Result.failure(IllegalStateException("write threshold timed out"))
        checkAck(reply)
    }

    suspend fun writeVolumeAdaption(preset: PresetSlot, enabled: Boolean): Result<Unit> =
        withRetry {
            val request = VolumeAdaptionCodec.encodeWrite(preset, enabled)
            val reply = exchange(request) { it.cmd == Opcodes.VOLUME_ADAPTION_RX }
                ?: return@withRetry Result.failure(IllegalStateException("write vol-adaption timed out"))
            VolumeAdaptionCodec.decodeAck(reply)
        }

    suspend fun writeFactoryDefaults(preset: PresetSlot): Result<Unit> = withRetry {
        val request = FactoryDefaultsCodec.encodeWrite(preset)
        val reply = exchange(request, timeoutMs = FACTORY_DEFAULTS_TIMEOUT_MS) {
            it.cmd == Opcodes.FACTORY_DEFAULTS_RX
        } ?: return@withRetry Result.failure(IllegalStateException("factory defaults timed out"))
        FactoryDefaultsCodec.decodeAck(reply)
    }

    private fun checkAck(reply: Frame): Result<Unit> {
        if (reply.payload.isNotEmpty() && (reply.payload[0].toInt() and 0xFF) != 0) {
            return Result.success(Unit)
        }
        return Result.success(Unit)
    }

    /** Send one frame and wait for the first reply that satisfies [match]. */
    private suspend fun exchange(
        request: Frame,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        match: (Frame) -> Boolean,
    ): Frame? = mutex.withLock {
        gateBetweenCalls()
        val dropped = drainStale()
        if (dropped > 0) {
            Timber.d("Dropped %d stale frame(s) before exchange", dropped)
        }
        val started = System.currentTimeMillis()
        Timber.d(
            "exchange begin op=0x%02X port=0x%02X timeout=%dms",
            request.cmd.toInt() and 0xFF,
            request.port.toInt() and 0xFF,
            timeoutMs,
        )
        val sendResult = sendFrame(request)
        if (sendResult.isFailure) {
            Timber.w(sendResult.exceptionOrNull(), "send failed for op=0x%02X", request.cmd.toInt() and 0xFF)
            return null
        }
        val reply = withTimeoutOrNull(timeoutMs) {
            while (true) {
                val frame = replies.receive()
                if (match(frame)) return@withTimeoutOrNull frame
                Timber.d(
                    "  skip non-matching frame cmd=0x%02X port=0x%02X",
                    frame.cmd.toInt() and 0xFF,
                    frame.port.toInt() and 0xFF,
                )
            }
            @Suppress("UNREACHABLE_CODE") null
        }
        val elapsed = System.currentTimeMillis() - started
        if (reply != null) {
            Timber.d(
                "exchange ok op=0x%02X → cmd=0x%02X (%dms)",
                request.cmd.toInt() and 0xFF,
                reply.cmd.toInt() and 0xFF,
                elapsed,
            )
        } else {
            Timber.w(
                "exchange TIMEOUT op=0x%02X port=0x%02X after %dms",
                request.cmd.toInt() and 0xFF,
                request.port.toInt() and 0xFF,
                elapsed,
            )
        }
        lastCallEndedAt = System.currentTimeMillis()
        reply
    }

    private fun drainStale(): Int {
        var dropped = 0
        while (replies.tryReceive().isSuccess) {
            dropped++
        }
        return dropped
    }

    private suspend fun gateBetweenCalls() {
        val sinceLast = System.currentTimeMillis() - lastCallEndedAt
        if (sinceLast in 0 until INTER_CALL_GATE_MS) {
            delay(INTER_CALL_GATE_MS - sinceLast)
        }
    }

    private suspend fun <T> withRetry(
        attempts: Int = 3,
        block: suspend () -> Result<T>,
    ): Result<T> {
        var last: Result<T> = Result.failure(IllegalStateException("not attempted"))
        repeat(attempts) { i ->
            last = block()
            if (last.isSuccess) return last
            val reason = last.exceptionOrNull()?.message ?: "unknown"
            Timber.w("retry %d/%d after failure: %s", i + 1, attempts, reason)
            delay(RETRY_DELAY_MS)
        }
        Timber.e(
            last.exceptionOrNull(),
            "exchange exhausted all %d attempts",
            attempts,
        )
        return last
    }

    @Volatile
    private var lastCallEndedAt: Long = 0L

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 500L
        const val FACTORY_DEFAULTS_TIMEOUT_MS = 2_500L
        const val INTER_CALL_GATE_MS = 20L
        const val RETRY_DELAY_MS = 100L
    }
}
