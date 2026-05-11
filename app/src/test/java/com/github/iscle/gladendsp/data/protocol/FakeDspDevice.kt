package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.codec.IdentificationCodec
import com.github.iscle.gladendsp.data.protocol.SampleRate
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * Test-only in-memory DSP that speaks the real wire protocol. Plug it into
 * [DataExchanger] by passing [incoming] as the inbound flow and [handleSend]
 * as the outbound send function:
 *
 * ```
 * val fake = FakeDspDevice(pretendModel = DspModel.Mode6to8)
 * val exchanger = DataExchanger(
 *     incoming = fake.incoming,
 *     sendFrame = { fake.handleSend(it) },
 *     scope = backgroundScope,
 * )
 * ```
 *
 * Lives in `src/test/` because production never simulates a device — only
 * Bluetooth ever shows up at runtime.
 */
class FakeDspDevice(
    val pretendModel: DspModel = DspModel.Mode6to8,
    val firmwareVersion: Double = 1.2,
    val sampleRateHz: Int = 48_000,
) {

    private val _incoming = MutableSharedFlow<Frame>(extraBufferCapacity = 64)
    val incoming: Flow<Frame> = _incoming.asSharedFlow()

    private val sendMutex = Mutex()
    private val slots = MutableList(PresetSlot.entries.size) { Preset() }
    private var activePreset = PresetSlot.Preset1

    /** Hook to feed into [DataExchanger]'s `sendFrame` argument. */
    suspend fun handleSend(frame: Frame): Result<Unit> = runCatching {
        sendMutex.withLock {
            val reply = handle(frame)
            if (reply != null) _incoming.emit(reply)
        }
    }

    private fun handle(frame: Frame): Frame? = when (frame.cmd) {
        Opcodes.IDENTIFICATION_TX -> buildIdentificationReply(frame)
        Opcodes.PRESET_CHANGE_TX -> {
            activePreset = frame.status.preset()
            Frame(Opcodes.PRESET_CHANGE_RX, 0, StatusByte(activePreset), byteArrayOf(0x00))
        }
        Opcodes.TIME_DELAY_TX -> handleTimeDelay(frame)
        Opcodes.GAIN_LEVEL_TX -> handleGainLevel(frame)
        Opcodes.PHASE_SHIFT_TX -> handlePhase(frame)
        Opcodes.MIXER_TX -> handleMixer(frame)
        Opcodes.MIXER_THRESHOLD_TX -> handleMixerThreshold(frame)
        Opcodes.VOLUME_ADAPTION_TX -> handleVolumeAdaption(frame)
        Opcodes.FILTER_TX -> handleFilter(frame)
        Opcodes.FACTORY_DEFAULTS_TX -> {
            slots[frame.status.preset().ordinal] = Preset()
            Frame(Opcodes.FACTORY_DEFAULTS_RX, 1, frame.status, byteArrayOf(0x00, 0x00, 0x00))
        }
        else -> null
    }

    private fun buildIdentificationReply(frame: Frame): Frame? {
        if (frame.payload.size < IdentificationCodec.IDENT_LEN) return null
        val identTx = frame.payload.toString(Charsets.US_ASCII)
        if (identTx != pretendModel.identTx) return null
        val major = firmwareVersion.toInt()
        val minor = ((firmwareVersion - major) * 10).roundToInt().coerceIn(0, 9)
        val fwByte = (major shl 4) or (minor and 0x0F)
        // Encode the sample-rate enum ordinal as the device does: SF48=1, SF96=2, etc.
        val sfByte = SampleRate.fromHz(sampleRateHz).ordinal8Bit or
            if (pretendModel is DspModel.Mode6to8V8) 0x80 else 0x00
        val payload = pretendModel.identRx.toByteArray(Charsets.US_ASCII) +
            byteArrayOf(fwByte.toByte(), sfByte.toByte())
        return Frame(Opcodes.IDENTIFICATION_RX, 0, frame.status, payload)
    }

    private fun handleTimeDelay(frame: Frame): Frame {
        val preset = frame.status.preset()
        val ordinal = SampleRate.fromHz(sampleRateHz).ordinal8Bit
        if (frame.status.isReadRequest()) {
            val units = slots[preset.ordinal].timeDelay.unitsPerChannel
            val payload = ByteArray(16)
            for (ch in 0 until 8) {
                val wire = (units[ch] * ordinal).coerceIn(0, 0xFFFF)
                payload[ch * 2] = (wire ushr 8 and 0xFF).toByte()
                payload[ch * 2 + 1] = (wire and 0xFF).toByte()
            }
            return Frame(Opcodes.TIME_DELAY_RX, 1, frame.status, payload)
        }
        if (frame.payload.size >= 16) {
            val units = IntArray(8)
            for (ch in 0 until 8) {
                val hi = frame.payload[ch * 2].toInt() and 0xFF
                val lo = frame.payload[ch * 2 + 1].toInt() and 0xFF
                val wire = (hi shl 8) or lo
                units[ch] = if (ordinal > 0) wire / ordinal else 0
            }
            slots[preset.ordinal] = slots[preset.ordinal].copy(timeDelay = TimeDelaySettings(units))
        }
        return Frame(Opcodes.TIME_DELAY_RX, 1, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }

    private fun handleGainLevel(frame: Frame): Frame {
        val preset = frame.status.preset()
        if (frame.status.isReadRequest()) {
            val levels = slots[preset.ordinal].levels
            val payload = ByteArray(16)
            for (ch in 0 until 8) {
                if (levels.mutes[ch]) {
                    payload[ch] = 0xFF.toByte()
                    payload[ch + 8] = levels.rawLevels[ch].toByte()
                } else {
                    payload[ch] = levels.rawLevels[ch].toByte()
                    payload[ch + 8] = 0x28
                }
            }
            return Frame(Opcodes.GAIN_LEVEL_RX, 1, frame.status, payload)
        }
        if (frame.payload.size >= 16) {
            val raw = IntArray(8)
            val mutes = BooleanArray(8)
            for (ch in 0 until 8) {
                val main = frame.payload[ch].toInt() and 0xFF
                if (main == 0xFF) {
                    mutes[ch] = true
                    raw[ch] = frame.payload[ch + 8].toInt() and 0xFF
                } else {
                    raw[ch] = main
                }
            }
            slots[preset.ordinal] = slots[preset.ordinal].copy(levels = LevelSettings(raw, mutes))
        }
        return Frame(Opcodes.GAIN_LEVEL_RX, 1, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }

    private fun handlePhase(frame: Frame): Frame {
        val preset = frame.status.preset()
        if (frame.status.isReadRequest()) {
            val mask = slots[preset.ordinal].phase.invertMask
            return Frame(Opcodes.PHASE_SHIFT_RX, 1, frame.status, byteArrayOf(mask.toByte()))
        }
        if (frame.payload.isNotEmpty()) {
            slots[preset.ordinal] = slots[preset.ordinal].copy(
                phase = PhaseSettings(invertMask = frame.payload[0].toInt() and 0xFF),
            )
        }
        return Frame(Opcodes.PHASE_SHIFT_RX, 1, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }

    private fun handleMixer(frame: Frame): Frame {
        val preset = frame.status.preset()
        val port = frame.port.toInt() and 0xFF
        if (frame.status.isReadRequest()) {
            if (port in 1..MixerSettings.INPUT_COUNT) {
                val matrix = slots[preset.ordinal].mixer.inputs[port - 1].matrix
                val payload = ByteArray(16) { matrix[it].toByte() }
                return Frame(Opcodes.MIXER_RX, frame.port, frame.status, payload)
            }
            return Frame(Opcodes.MIXER_RX, frame.port, frame.status, ByteArray(5))
        }
        if (port in 1..MixerSettings.INPUT_COUNT && frame.payload.size >= 16) {
            val data = IntArray(16) { frame.payload[it].toInt() and 0xFF }
            val newInputs = slots[preset.ordinal].mixer.inputs.toMutableList()
            newInputs[port - 1] = newInputs[port - 1].copy(matrix = data)
            slots[preset.ordinal] = slots[preset.ordinal].copy(
                mixer = slots[preset.ordinal].mixer.copy(inputs = newInputs),
            )
        }
        return Frame(Opcodes.MIXER_RX, frame.port, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }

    private fun handleMixerThreshold(frame: Frame): Frame {
        val preset = frame.status.preset()
        if (frame.status.isReadRequest()) {
            // 6-byte payload (the PC source reads only the first 4 bytes — the rest is padding).
            val mixer = slots[preset.ordinal].mixer
            val payload = ByteArray(6).apply {
                this[0] = (mixer.delay and 0xFF).toByte()
                for (i in 1 until 4) {
                    this[i] = if (mixer.inputs[i].enabled) {
                        (mixer.inputs[i].threshold and 0xFF).toByte()
                    } else 0xFF.toByte()
                }
            }
            return Frame(Opcodes.MIXER_THRESHOLD_RX, 0, frame.status, payload)
        }
        if (frame.payload.size >= 4) {
            val delay = frame.payload[0].toInt() and 0xFF
            val newInputs = slots[preset.ordinal].mixer.inputs.mapIndexed { i, mi ->
                if (i == 0) {
                    // Input 0 is always enabled; its threshold mirrors the master delay.
                    mi.copy(enabled = true, threshold = delay)
                } else {
                    val v = frame.payload[i].toInt() and 0xFF
                    if (v == 0xFF) mi.copy(enabled = false) else mi.copy(enabled = true, threshold = v)
                }
            }
            slots[preset.ordinal] = slots[preset.ordinal].copy(
                mixer = slots[preset.ordinal].mixer.copy(delay = delay, inputs = newInputs),
            )
        }
        return Frame(Opcodes.MIXER_THRESHOLD_RX, 0, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }

    private fun handleVolumeAdaption(frame: Frame): Frame {
        val preset = frame.status.preset()
        val enabled = frame.payload.firstOrNull()?.toInt()?.and(0xFF) == 1
        slots[preset.ordinal] = slots[preset.ordinal].copy(
            mixer = slots[preset.ordinal].mixer.copy(volumeAdaption = enabled),
        )
        return Frame(Opcodes.VOLUME_ADAPTION_RX, 1, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }

    private fun handleFilter(frame: Frame): Frame {
        if (frame.status.isReadRequest()) {
            // 12-byte read reply: 9-byte real-values form + 3-byte firmware padding.
            return Frame(Opcodes.FILTER_RX, frame.port, frame.status, ByteArray(12))
        }
        return Frame(Opcodes.FILTER_RX, frame.port, frame.status, byteArrayOf(0x00, 0x00, 0x00))
    }
}
