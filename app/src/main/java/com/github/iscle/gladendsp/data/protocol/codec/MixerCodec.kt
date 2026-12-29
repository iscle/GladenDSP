package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlin.math.roundToInt

/**
 * Opcode 0x6D / 0xED, ports 1 to 4: the routing matrix of one mixer source.
 * (Port 5 of the same opcode is the PIN, see [PinCodec].)
 *
 * Percentages travel as `round(percent * 1.28)`, so 100 % becomes 128.
 */
object MixerCodec {

    fun encodeReadMatrix(preset: PresetSlot, mixerInput: Int): Frame {
        require(mixerInput in 1..MixerSettings.INPUT_COUNT)
        return Frame(
            cmd = Opcodes.MIXER_TX,
            port = mixerInput.toByte(),
            status = StatusByte(preset).asReadRequest(),
            payload = ByteArray(0),
        )
    }

    fun encodeWriteMatrix(preset: PresetSlot, mixerInput: Int, matrixPercent: IntArray): Frame {
        require(mixerInput in 1..MixerSettings.INPUT_COUNT)
        require(matrixPercent.size == MixerSettings.MATRIX_CELLS) {
            "matrix must have exactly ${MixerSettings.MATRIX_CELLS} cells"
        }
        val payload = ByteArray(MixerSettings.MATRIX_CELLS) { i ->
            percentToWire(matrixPercent[i])
        }
        return Frame(
            cmd = Opcodes.MIXER_TX,
            port = mixerInput.toByte(),
            status = StatusByte(preset),
            payload = payload,
        )
    }

    /**
     * Decode a matrix read for one of the four input mixers. Returns the 16
     * cell percentages, or null when the reply is too short.
     */
    fun decodeMatrix(reply: Frame): IntArray? {
        if (reply.payload.size < MixerSettings.MATRIX_CELLS) return null
        return IntArray(MixerSettings.MATRIX_CELLS) { i -> wireToPercent(reply.payload[i]) }
    }

    /** Visible for round-trip tests. */
    fun percentToWire(percent: Int): Byte {
        val clamped = percent.coerceIn(MixerSettings.PERCENT_RANGE)
        // 100% → 128 in unsigned, which is -128 in signed byte form. The cast
        // truncates to the low 8 bits, matching `(byte)Math.Round(...)` in C#.
        return (clamped * SCALE).roundToInt().toByte()
    }

    /** Visible for round-trip tests. */
    fun wireToPercent(b: Byte): Int {
        val unsigned = b.toInt() and 0xFF
        return (unsigned / SCALE).roundToInt().coerceIn(MixerSettings.PERCENT_RANGE)
    }

    const val REPLY_LENGTH = 22
    private const val SCALE = 1.28
}
