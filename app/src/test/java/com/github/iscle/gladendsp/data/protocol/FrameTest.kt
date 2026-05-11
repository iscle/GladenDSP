package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.PresetSlot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameTest {

    @Test fun `encode writes the 0x07 SOF marker, not the total length`() {
        val frame = Frame(
            cmd = Opcodes.PHASE_SHIFT_TX,
            port = 1.toByte(),
            status = StatusByte(PresetSlot.Preset1),
            payload = byteArrayOf(0x55),
        )

        val bytes = frame.encode()
        // SOF(1) + cmd(1) + port(1) + status(1) + payload(1) + 0x0D + csum = 7.
        assertEquals(7, bytes.size)
        assertEquals(Frame.SOF_MARKER, bytes[0])
        assertEquals(Opcodes.PHASE_SHIFT_TX, bytes[1])
        assertEquals(1.toByte(), bytes[2])
        assertEquals(Frame.FRAME_TERMINATOR, bytes[bytes.size - 2])
    }

    @Test fun `byte 0 stays at 0x07 for longer payloads`() {
        val frame = Frame(
            cmd = Opcodes.TIME_DELAY_TX,
            port = 1.toByte(),
            status = StatusByte(PresetSlot.Preset1),
            payload = ByteArray(16) { (it * 3).toByte() },
        )
        val bytes = frame.encode()
        assertEquals(22, bytes.size)
        assertEquals(Frame.SOF_MARKER, bytes[0]) // *not* 22
    }

    @Test fun `identification TX omits the 0x0D terminator, matching SerialCom_SendIdentification`() {
        // PC source produces a 9-byte frame: [07][80][00][00][I0..I3][csum]
        // Notice: no 0x0D in there at all.
        val frame = Frame(
            cmd = Opcodes.IDENTIFICATION_TX,
            port = 0,
            status = StatusByte.ZERO,
            payload = "6to8".toByteArray(Charsets.US_ASCII),
        )
        val bytes = frame.encode()
        assertEquals(9, bytes.size)
        assertEquals(Frame.SOF_MARKER, bytes[0])
        assertEquals(Opcodes.IDENTIFICATION_TX, bytes[1])
        // Last byte is the checksum, not the terminator.
        assertEquals(Checksum.simpleCheck(bytes, bytes.size - 1), bytes[bytes.size - 1])
        // Make sure 0x0D doesn't accidentally appear before the checksum.
        assertNotEquals(Frame.FRAME_TERMINATOR, bytes[bytes.size - 2])
    }

    @Test fun `encode then decode is round-trip`() {
        val frame = Frame(
            cmd = Opcodes.TIME_DELAY_TX,
            port = 1.toByte(),
            status = StatusByte(PresetSlot.Preset2).withReadRequest(true),
            payload = ByteArray(16) { (it * 7 + 3).toByte() },
        )

        val bytes = frame.encode()
        val decoded = Frame.decode(bytes, length = bytes.size)
        assertTrue("decode failed: $decoded", decoded is Frame.DecodeResult.Ok)
        val ok = (decoded as Frame.DecodeResult.Ok).frame
        assertEquals(frame.cmd, ok.cmd)
        assertEquals(frame.port, ok.port)
        assertEquals(frame.status.value, ok.status.value)
        assertArrayEquals(frame.payload, ok.payload)
    }

    @Test fun `decode reports incomplete when buffer is shorter than declared length`() {
        // Only two bytes available but caller says the frame is 7 bytes long.
        val buf = byteArrayOf(0x07, 0x80.toByte())
        assertEquals(Frame.DecodeResult.Incomplete, Frame.decode(buf, length = 7))
    }

    @Test fun `decode flags bad SOF`() {
        val frame = Frame(
            cmd = Opcodes.PHASE_SHIFT_TX,
            port = 1.toByte(),
            status = StatusByte.ZERO,
            payload = byteArrayOf(0x00),
        )
        val bytes = frame.encode()
        bytes[0] = 0x09.toByte()
        val result = Frame.decode(bytes, length = bytes.size)
        assertTrue(result is Frame.DecodeResult.Invalid)
        assertTrue((result as Frame.DecodeResult.Invalid).reason.contains("SOF"))
    }

    @Test fun `decode flags bad terminator`() {
        val frame = Frame(
            cmd = Opcodes.PHASE_SHIFT_TX,
            port = 1.toByte(),
            status = StatusByte.ZERO,
            payload = byteArrayOf(0x00),
        )
        val bytes = frame.encode()
        bytes[bytes.size - 2] = 0x42.toByte()
        val result = Frame.decode(bytes, length = bytes.size)
        assertTrue(result is Frame.DecodeResult.Invalid)
        assertTrue((result as Frame.DecodeResult.Invalid).reason.contains("terminator"))
    }

    @Test fun `decode flags checksum mismatch`() {
        val frame = Frame(
            cmd = Opcodes.PHASE_SHIFT_TX,
            port = 1.toByte(),
            status = StatusByte.ZERO,
            payload = byteArrayOf(0x00),
        )
        val bytes = frame.encode()
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0xFF).toByte()
        val result = Frame.decode(bytes, length = bytes.size)
        assertTrue(result is Frame.DecodeResult.Invalid)
        assertTrue((result as Frame.DecodeResult.Invalid).reason.contains("checksum"))
    }

    @Test fun `frames are equal by content not reference`() {
        val a = Frame(0x70.toByte(), 1.toByte(), StatusByte.ZERO, byteArrayOf(0x55))
        val b = Frame(0x70.toByte(), 1.toByte(), StatusByte.ZERO, byteArrayOf(0x55))
        val c = Frame(0x70.toByte(), 1.toByte(), StatusByte.ZERO, byteArrayOf(0x56))
        assertEquals(a, b)
        assertNotEquals(a, c)
    }
}
