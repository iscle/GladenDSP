package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Checksum
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x6D / 0xED — mixer matrix.
 *
 * The wire layout depends on the `port` byte:
 *   - port 1..4 → 16-byte routing matrix for one of the four input mixers.
 *   - port 5    → 4 ASCII characters + a CRC-8 (poly 0xD5) byte: the device password.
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

    fun encodeWriteMatrix(preset: PresetSlot, mixerInput: Int, matrix: ByteArray): Frame {
        require(mixerInput in 1..MixerSettings.INPUT_COUNT)
        require(matrix.size == MixerSettings.MATRIX_BYTES) {
            "matrix must be exactly ${MixerSettings.MATRIX_BYTES} bytes"
        }
        return Frame(
            cmd = Opcodes.MIXER_TX,
            port = mixerInput.toByte(),
            status = StatusByte(preset),
            payload = matrix.copyOf(),
        )
    }

    fun encodeReadPassword(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.MIXER_TX,
            port = PASSWORD_PORT,
            status = StatusByte(preset).withReadRequest(true),
            payload = ByteArray(0),
        )

    /** Decode a matrix read for one of the four input mixers. Returns null on mismatch. */
    fun decodeMatrix(reply: Frame): ByteArray? {
        if (reply.cmd != Opcodes.MIXER_RX) return null
        val port = reply.port.toInt() and 0xFF
        if (port !in 1..MixerSettings.INPUT_COUNT) return null
        if (reply.payload.size < MixerSettings.MATRIX_BYTES) return null
        return reply.payload.copyOfRange(0, MixerSettings.MATRIX_BYTES)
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

    const val PASSWORD_BYTES = 4
    const val PASSWORD_PORT: Byte = 5
}
