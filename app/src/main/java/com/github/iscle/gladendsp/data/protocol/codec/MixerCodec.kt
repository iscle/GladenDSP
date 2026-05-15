package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Checksum
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlin.math.roundToInt

/**
 * Opcode 0x6D / 0xED — mixer matrix.
 *
 * The wire layout depends on the `port` byte:
 *   - port 1..4 → 16-byte routing matrix for one of the four input mixers.
 *   - port 5    → 4 ASCII characters + a CRC-8 (poly 0xD5) byte: the device password.
 *
 * The 16 matrix bytes are not raw signed gains — the PC source's
 * `DataMixerMatrix.GetByteArray` stores them as `round(percent * 1.28)` so
 * a 0..100 percentage maps to a 0..128 wire value (100% → 128, which wraps
 * to -128 in signed-byte form). This codec hides that scaling: callers pass
 * and receive `IntArray` percentages in [PERCENT_MIN]..[PERCENT_MAX].
 *
 * Reads carry no payload; the device echoes a 22-byte frame back. Writes
 * carry the 16-byte matrix and get a 7-byte ack with an error code in
 * `payload[0]` (0 = success).
 */
object MixerCodec {

    fun encodeReadMatrix(preset: PresetSlot, mixerInput: Int): Frame {
        require(mixerInput in 1..MixerSettings.INPUT_COUNT)
        return Frame(
            cmd = Opcodes.MIXER_TX,
            port = mixerInput.toByte(),
            status = StatusByte(preset).withReadRequest(true),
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

    fun encodeReadPassword(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.MIXER_TX,
            port = PASSWORD_PORT,
            status = StatusByte(preset).withReadRequest(true),
            payload = ByteArray(0),
        )

    /**
     * Decode a matrix read for one of the four input mixers. Returns the 16
     * cell percentages in [PERCENT_MIN]..[PERCENT_MAX], or null on mismatch.
     */
    fun decodeMatrix(reply: Frame): IntArray? {
        if (reply.cmd != Opcodes.MIXER_RX) return null
        val port = reply.port.toInt() and 0xFF
        if (port !in 1..MixerSettings.INPUT_COUNT) return null
        if (reply.payload.size < MixerSettings.MATRIX_CELLS) return null
        return IntArray(MixerSettings.MATRIX_CELLS) { i -> wireToPercent(reply.payload[i]) }
    }

    /**
     * Decode a password reply (port 5). Returns the 4-character password if the
     * CRC8 check matches, null if there is no password set or the CRC is wrong.
     */
    fun decodePassword(reply: Frame): String? {
        if (reply.cmd != Opcodes.MIXER_RX || reply.port != PASSWORD_PORT) return null
        if (reply.payload.size < PASSWORD_BYTES + 1) return null
        val chars = reply.payload.copyOfRange(0, PASSWORD_BYTES)
        val expected = Checksum.crc8Of(chars)
        val actual = reply.payload[PASSWORD_BYTES]
        if (expected != actual) return null
        return String(chars, Charsets.US_ASCII)
    }

    /** Visible for round-trip tests. */
    fun percentToWire(percent: Int): Byte {
        val clamped = percent.coerceIn(PERCENT_MIN, PERCENT_MAX)
        // 100% → 128 in unsigned, which is -128 in signed byte form. The cast
        // truncates to the low 8 bits, matching `(byte)Math.Round(...)` in C#.
        return (clamped * SCALE).roundToInt().toByte()
    }

    /** Visible for round-trip tests. */
    fun wireToPercent(b: Byte): Int {
        val unsigned = b.toInt() and 0xFF
        return (unsigned / SCALE).roundToInt().coerceIn(PERCENT_MIN, PERCENT_MAX)
    }

    const val PERCENT_MIN = MixerSettings.MATRIX_PERCENT_MIN
    const val PERCENT_MAX = MixerSettings.MATRIX_PERCENT_MAX
    const val PASSWORD_BYTES = 4
    const val PASSWORD_PORT: Byte = 5

    private const val SCALE = 1.28
}
