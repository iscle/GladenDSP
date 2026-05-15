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
import kotlin.math.roundToInt

/**
 * The Windows tuner's `DataMixerMatrix.GetByteArray()` does
 * `(byte)Math.Round(value * 1.28f)` on each 0..100 percentage. These tests
 * pin that scaling so we don't regress to raw signed-byte values again.
 */
class MixerCodecTest {

    @Test fun `read matrix request sets read flag and correct port`() {
        val frame = MixerCodec.encodeReadMatrix(PresetSlot.Preset1, mixerInput = 2)
        assertEquals(Opcodes.MIXER_TX, frame.cmd)
        assertEquals(2.toByte(), frame.port)
        assertEquals(true, frame.status.isReadRequest())
        assertEquals(0, frame.payload.size)
    }

    @Test fun `percent to wire matches the Windows scaling formula`() {
        // (byte)Math.Round(percent * 1.28f)
        assertEquals(0.toByte(), MixerCodec.percentToWire(0))
        assertEquals(1.toByte(), MixerCodec.percentToWire(1))
        assertEquals(13.toByte(), MixerCodec.percentToWire(10))
        assertEquals(64.toByte(), MixerCodec.percentToWire(50))
        assertEquals(96.toByte(), MixerCodec.percentToWire(75))
        assertEquals(127.toByte(), MixerCodec.percentToWire(99))
        // 100% → 128 unsigned, which wraps to -128 in signed-byte form.
        assertEquals((-128).toByte(), MixerCodec.percentToWire(100))
    }

    @Test fun `wire to percent matches the Windows inverse formula`() {
        assertEquals(0, MixerCodec.wireToPercent(0))
        assertEquals(50, MixerCodec.wireToPercent(64))
        assertEquals(75, MixerCodec.wireToPercent(96))
        // 128 (unsigned) is -128 as a signed Byte literal.
        assertEquals(100, MixerCodec.wireToPercent((-128).toByte()))
    }

    @Test fun `percent to wire clamps out-of-range values`() {
        assertEquals(0.toByte(), MixerCodec.percentToWire(-25))
        assertEquals((-128).toByte(), MixerCodec.percentToWire(250))
    }

    @Test fun `percent round-trip is lossless across the valid domain`() {
        for (p in 0..100) {
            val wire = MixerCodec.percentToWire(p)
            assertEquals("round trip failed for $p%", p, MixerCodec.wireToPercent(wire))
        }
    }

    @Test fun `encode write matrix scales every cell`() {
        val percents = IntArray(MixerSettings.MATRIX_CELLS) { i -> i * 5 } // 0,5,10,...,75
        val frame = MixerCodec.encodeWriteMatrix(PresetSlot.Preset3, mixerInput = 4, percents)
        assertEquals(Opcodes.MIXER_TX, frame.cmd)
        assertEquals(4.toByte(), frame.port)
        assertEquals(false, frame.status.isReadRequest())
        assertEquals(MixerSettings.MATRIX_CELLS, frame.payload.size)
        val expected = ByteArray(MixerSettings.MATRIX_CELLS) { i ->
            (percents[i] * 1.28).roundToInt().toByte()
        }
        assertArrayEquals(expected, frame.payload)
    }

    @Test fun `decode matrix returns percentages`() {
        // Build a payload mixing pre- and post-wrap values to exercise the full range.
        val originalPercents = intArrayOf(
            0, 100, 50, 25,
            75, 1, 99, 33,
            66, 10, 90, 40,
            60, 20, 80, 100,
        )
        val payload = ByteArray(originalPercents.size) { MixerCodec.percentToWire(originalPercents[it]) }
        val reply = Frame(Opcodes.MIXER_RX, 1, StatusByte(PresetSlot.Preset1), payload)
        val decoded = MixerCodec.decodeMatrix(reply)
        assertNotNull(decoded)
        assertArrayEquals(originalPercents, decoded)
    }

    @Test fun `decode matrix returns null for wrong port`() {
        val reply = Frame(Opcodes.MIXER_RX, 9, StatusByte.ZERO, ByteArray(16))
        assertNull(MixerCodec.decodeMatrix(reply))
    }

    @Test fun `encode write matrix rejects wrong size`() {
        val tooShort = IntArray(8)
        runCatching {
            MixerCodec.encodeWriteMatrix(PresetSlot.Preset1, 1, tooShort)
        }.also { assertNotNull(it.exceptionOrNull()) }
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
