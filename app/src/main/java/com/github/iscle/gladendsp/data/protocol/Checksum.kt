package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.Checksum.simpleCheck


/**
 * Checksum primitives for the Gladen DSP wire protocol.
 *
 * Two algorithms are in use:
 *
 *   - **SimpleCheck** — every frame's trailing byte. Confirmed against the
 *     decompiled `Softics.Core.Encoding.ByteEncoder.SimpleCheck`:
 *     unsigned byte sum, with the natural byte-wraparound providing the
 *     `mod 256`. Implemented in [simpleCheck].
 *
 *   - **CRC8** with polynomial **0xD5** — used only for the 4-byte mixer
 *     password (opcode 0x6D port 5). Confirmed against
 *     `Gladen.Core.Helper.CRC8Calc` + `CRC8_POLY.CRC8` = 0xD5. The PC source
 *     pre-builds a 256-entry table for speed; we compute bit-by-bit, MSB-first,
 *     init = 0, xorout = 0, no reflection — equivalent results.
 */
object Checksum {

    /**
     * Per-frame "simple check" byte — the algorithm shipped in
     * `Softics.Core.Encoding.ByteEncoder.SimpleCheck`.
     *
     * @param buf bytes to checksum
     * @param length how many bytes to include (typically `buf.size - 1`,
     *               excluding the checksum byte itself)
     */
    fun simpleCheck(buf: ByteArray, length: Int = buf.size): Byte {
        require(length in 0..buf.size) { "length=$length out of bounds for buf.size=${buf.size}" }
        var sum = 0
        for (i in 0 until length) sum += buf[i].toInt() and 0xFF
        return (sum and 0xFF).toByte()
    }

    /**
     * CRC-8 with polynomial 0xD5, MSB-first, init=0, xorout=0, no reflection.
     * Bit-by-bit implementation matching the PC app's `CRC8Calc.Checksum(b0..b3)`.
     */
    fun crc8(vararg bytes: Byte): Byte = crc8Of(bytes)

    fun crc8Of(bytes: ByteArray): Byte {
        var crc = 0
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor CRC8_POLY) and 0xFF
                else (crc shl 1) and 0xFF
            }
        }
        return crc.toByte()
    }

    /** The Gladen mixer-password CRC8 polynomial. */
    const val CRC8_POLY: Int = 0xD5
}
