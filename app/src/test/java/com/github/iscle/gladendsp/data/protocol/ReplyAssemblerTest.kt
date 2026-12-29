package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.testing.hexToBytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReplyAssemblerTest {

    private val ack = Frame(Opcodes.GAIN_LEVEL_RX, 1, StatusByte.ZERO, byteArrayOf(0))
    private val expected = ExpectedReply(Opcodes.GAIN_LEVEL_RX, ExpectedReply.ACK_LENGTH)

    @Test fun `assembles a reply that arrives byte by byte`() {
        val assembler = ReplyAssembler(expected)
        val bytes = ack.encode()
        bytes.dropLast(1).forEach { assertNull(assembler.offer(byteArrayOf(it))) }
        assertEquals(ack, assembler.offer(byteArrayOf(bytes.last())))
    }

    @Test fun `skips noise, including false starts`() {
        val noise = "00 FF 07 07 E7 41 07".hexToBytes()
        assertEquals(ack, ReplyAssembler(expected).offer(noise + ack.encode()))
    }

    @Test fun `skips a late reply to an earlier request`() {
        val late = Frame(Opcodes.PHASE_SHIFT_RX, 1, StatusByte.ZERO, byteArrayOf(0)).encode()
        assertEquals(ack, ReplyAssembler(expected).offer(late + ack.encode()))
    }

    @Test fun `skips the reply about another section`() {
        fun section(port: Int) = Frame(Opcodes.FILTER_RX, port.toByte(), StatusByte.ZERO, ByteArray(12) { port.toByte() })
        val assembler = ReplyAssembler(ExpectedReply(Opcodes.FILTER_RX, 18, port = 7))
        assertEquals(section(7), assembler.offer(section(6).encode() + section(7).encode()))
    }

    @Test fun `rejects a damaged frame and finds the next good one`() {
        val damaged = ack.encode().also { it[4] = 1 }
        assertNull(ReplyAssembler(expected).offer(damaged))
        assertEquals(ack, ReplyAssembler(expected).offer(damaged + ack.encode()))
    }

    @Test fun `payloads may contain the start marker`() {
        val payload = ByteArray(16) { 0x07 }
        val reply = Frame(Opcodes.GAIN_LEVEL_RX, 1, StatusByte.ZERO, payload)
        val decoded = ReplyAssembler(ExpectedReply(Opcodes.GAIN_LEVEL_RX, 22)).offer(reply.encode())
        assertArrayEquals(payload, decoded?.payload)
    }
}
