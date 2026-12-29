package com.github.iscle.gladendsp.data.protocol

/**
 * Finds the reply to one request in the raw byte stream.
 *
 * Frames carry no length, and the first byte is a constant that also occurs in
 * payloads, so a reply can only be cut out by knowing how long it should be. The
 * Windows app derives that from the request it just sent
 * (`SerialCom._expectedNumberOfReceivedBytes`), and so do we. Anything that does
 * not line up, such as noise from a serial bridge or a late reply to an earlier
 * request, is skipped one byte at a time.
 */
class ReplyAssembler(private val expected: ExpectedReply) {

    private var pending = ByteArray(0)

    /** Adds received [bytes]; returns the reply once it is complete. */
    fun offer(bytes: ByteArray): Frame? {
        pending += bytes
        var offset = 0
        while (offset < pending.size) {
            if (!couldStartAt(offset)) {
                offset++
                continue
            }
            when (val result = Frame.decode(pending, expected.length, offset)) {
                is Frame.DecodeResult.Ok -> return result.frame
                is Frame.DecodeResult.Invalid -> offset++
                Frame.DecodeResult.Incomplete -> break
            }
        }
        pending = pending.copyOfRange(offset, pending.size)
        return null
    }

    /** Whether the header bytes received so far are those of the expected reply. */
    private fun couldStartAt(offset: Int): Boolean {
        fun matches(index: Int, value: Byte) =
            offset + index >= pending.size || pending[offset + index] == value
        return matches(0, Frame.SOF_MARKER) &&
            matches(1, expected.cmd) &&
            (expected.port == null || matches(2, expected.port))
    }
}

/**
 * @property length total frame length on the wire.
 * @property port component the reply must be about; null when the opcode has only one.
 */
data class ExpectedReply(val cmd: Byte, val length: Int, val port: Byte? = null) {
    companion object {
        /** Every write is confirmed with a one-byte result code. */
        const val ACK_LENGTH = 7
    }
}
