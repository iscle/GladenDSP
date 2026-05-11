package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.Frame.Companion.decode


/**
 * One wire frame for the Gladen / Mosconi DSP protocol.
 *
 * ```
 * +--------+--------+--------+--------+----------- ... -----------+--------+--------+
 * |  0x07  |  cmd   |  port  | status |          payload          |  0x0D  |  csum  |
 * +--------+--------+--------+--------+----------- ... -----------+--------+--------+
 *      0        1        2        3            4 .. N-3              N-2      N-1
 * ```
 *
 * - **byte 0** is the literal value `0x07` — a fixed start-of-frame marker.
 *   It is **not** a length field. The C# source happens to use the constant 7
 *   because the smallest legitimate frame is 7 bytes; longer frames keep
 *   byte 0 at `0x07` while their true length is determined by the opcode.
 * - `cmd` is the opcode (see [Opcodes]).
 * - `port` is the "component / sub-command" byte — meaning depends on `cmd`.
 * - `status` is the bit-packed [StatusByte].
 * - `payload` is opcode-specific (always at least 1 byte in PC frames).
 * - `terminator` is `0x0D`.
 * - `checksum` is [Checksum.simpleCheck] over bytes `0 .. N-2` (everything
 *   except the checksum byte itself).
 *
 * **Decoding from a byte stream.** Because byte 0 is constant, callers can't
 * use it to delimit frames. The transport layer instead consults
 * [FrameLengths.replyLengthFor] — which uses `(cmd, status, port)` to pick the
 * expected total length — then calls [decode] with that exact length.
 */
data class Frame(
    val cmd: Byte,
    val port: Byte,
    val status: StatusByte,
    val payload: ByteArray = ByteArray(0),
) {

    /** Total byte length of this frame on the wire. */
    val byteLength: Int get() = HEADER_BYTES + payload.size + footerSize

    /**
     * Standard frames carry a `0x0D` terminator + checksum (2-byte footer).
     * The identification *request* (opcode 0x80) is the lone exception in the
     * PC source — it ends with the checksum byte directly, no terminator.
     * Confirmed by lines 1417–1425 of `SerialCom.cs`: `numArray[last] = 0x0D`
     * is assigned and then immediately overwritten with the checksum.
     */
    private val footerSize: Int
        get() = if (cmd == Opcodes.IDENTIFICATION_TX) 1 else FOOTER_BYTES

    /**
     * Serialize this frame to the wire shape:
     * `[SOF][cmd][port][status][payload][0x0D][csum]` for everything except the
     * identification request, which omits the `0x0D` terminator.
     */
    fun encode(): ByteArray {
        val total = byteLength
        val buf = ByteArray(total)
        buf[0] = SOF_MARKER
        buf[1] = cmd
        buf[2] = port
        buf[3] = status.value
        payload.copyInto(buf, destinationOffset = 4)
        if (footerSize == FOOTER_BYTES) {
            buf[total - 2] = FRAME_TERMINATOR
        }
        buf[total - 1] = Checksum.simpleCheck(buf, total - 1)
        return buf
    }

    override fun equals(other: Any?): Boolean = other is Frame &&
            cmd == other.cmd &&
            port == other.port &&
            status.value == other.status.value &&
            payload.contentEquals(other.payload)

    override fun hashCode(): Int {
        var h = cmd.toInt()
        h = 31 * h + port.toInt()
        h = 31 * h + status.value.toInt()
        h = 31 * h + payload.contentHashCode()
        return h
    }

    sealed interface DecodeResult {
        data class Ok(val frame: Frame) : DecodeResult
        data object Incomplete : DecodeResult
        data class Invalid(val reason: String, val bytesToSkip: Int) : DecodeResult
    }

    companion object {
        /** Literal start-of-frame byte that every standard frame begins with. */
        const val SOF_MARKER: Byte = 0x07
        const val FRAME_TERMINATOR: Byte = 0x0D
        const val HEADER_BYTES: Int = 4 // SOF + cmd + port + status
        const val FOOTER_BYTES: Int = 2 // 0x0D + checksum

        /** Smallest valid frame size — 4 header + 1 payload byte + 2 footer. */
        const val MIN_FRAME_BYTES: Int = HEADER_BYTES + 1 + FOOTER_BYTES

        /**
         * Parse exactly [length] bytes from [buf] starting at [offset] as one
         * standard-format frame. Caller must already know the expected length
         * (see [FrameLengths] for the lookup).
         */
        fun decode(buf: ByteArray, length: Int = buf.size, offset: Int = 0): DecodeResult {
            if (length < MIN_FRAME_BYTES) {
                return DecodeResult.Invalid(
                    "frame length=$length below min $MIN_FRAME_BYTES",
                    bytesToSkip = 1
                )
            }
            if (buf.size - offset < length) return DecodeResult.Incomplete

            if (buf[offset] != SOF_MARKER) {
                return DecodeResult.Invalid(
                    "missing 0x07 SOF (got 0x${
                        buf[offset].toUByte().toString(16)
                    })", bytesToSkip = 1
                )
            }
            if (buf[offset + length - 2] != FRAME_TERMINATOR) {
                return DecodeResult.Invalid("missing 0x0D terminator", bytesToSkip = 1)
            }
            val expectedCsum = Checksum.simpleCheck(
                buf.copyOfRange(offset, offset + length - 1),
                length - 1,
            )
            val actualCsum = buf[offset + length - 1]
            if (expectedCsum != actualCsum) {
                return DecodeResult.Invalid(
                    reason = "checksum mismatch (expected 0x${
                        expectedCsum.toUByte().toString(16)
                    }, " +
                            "got 0x${actualCsum.toUByte().toString(16)})",
                    bytesToSkip = 1,
                )
            }

            val payloadSize = length - HEADER_BYTES - FOOTER_BYTES
            val payload = if (payloadSize <= 0) ByteArray(0)
            else buf.copyOfRange(offset + 4, offset + 4 + payloadSize)

            return DecodeResult.Ok(
                Frame(
                    cmd = buf[offset + 1],
                    port = buf[offset + 2],
                    status = StatusByte(buf[offset + 3]),
                    payload = payload,
                ),
            )
        }
    }
}
