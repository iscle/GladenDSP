package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Checksum
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MixerCodecTest {

    @Test fun `read matrix request sets read flag and correct port`() {
        val frame = MixerCodec.encodeReadMatrix(PresetSlot.Preset1, mixerInput = 2)
        assertEquals(Opcodes.MIXER_TX, frame.cmd)
        assertEquals(2.toByte(), frame.port)
        assertEquals(true, frame.status.isReadRequest())
        assertEquals(0, frame.payload.size)
    }

    @Test fun `write matrix carries the 16 bytes verbatim`() {
        val matrix = ByteArray(16) { (it * 7 + 1).toByte() }
        val frame = MixerCodec.encodeWriteMatrix(PresetSlot.Preset3, mixerInput = 4, matrix = matrix)
        assertEquals(Opcodes.MIXER_TX, frame.cmd)
        assertEquals(4.toByte(), frame.port)
        assertEquals(false, frame.status.isReadRequest())
        assertArrayEquals(matrix, frame.payload)
    }

    @Test fun `decode matrix reads the 16 byte payload`() {
        val matrix = ByteArray(16) { (it * 3).toByte() }
        val reply = Frame(Opcodes.MIXER_RX, 1, StatusByte(PresetSlot.Preset1), matrix)
        val decoded = MixerCodec.decodeMatrix(reply)
        assertNotNull(decoded)
        assertArrayEquals(matrix, decoded)
    }

    @Test fun `decode matrix returns null for wrong port`() {
        val reply = Frame(Opcodes.MIXER_RX, 9, StatusByte.ZERO, ByteArray(16))
        assertNull(MixerCodec.decodeMatrix(reply))
    }

    @Test fun `decode password validates CRC8`() {
        val chars = byteArrayOf(0x47, 0x4C, 0x44, 0x4E) // "GLDN"
        val crc = Checksum.crc8Of(chars)
        val payload = chars + crc
        val reply = Frame(Opcodes.MIXER_RX, MixerCodec.PASSWORD_PORT, StatusByte.ZERO, payload)
        assertEquals("GLDN", MixerCodec.decodePassword(reply))
    }

    @Test fun `decode password returns null on CRC mismatch`() {
        val payload = byteArrayOf(0x47, 0x4C, 0x44, 0x4E, 0x00)
        val reply = Frame(Opcodes.MIXER_RX, MixerCodec.PASSWORD_PORT, StatusByte.ZERO, payload)
        assertNull(MixerCodec.decodePassword(reply))
    }
}
