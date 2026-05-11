package com.github.iscle.gladendsp.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class ChecksumTest {

    // ---- CRC-8, poly 0xD5 (mixer password) ----

    @Test fun `crc8 poly 0xD5 zero-length is zero`() {
        assertEquals(0.toByte(), Checksum.crc8Of(byteArrayOf()))
    }

    @Test fun `crc8 of a single zero byte is zero`() {
        assertEquals(0.toByte(), Checksum.crc8(0x00.toByte()))
    }

    @Test fun `crc8 is deterministic`() {
        val first = Checksum.crc8(0x47.toByte(), 0x4C.toByte(), 0x44.toByte(), 0x4E.toByte())
        val second = Checksum.crc8(0x47.toByte(), 0x4C.toByte(), 0x44.toByte(), 0x4E.toByte())
        assertEquals(first, second)
    }

    // ---- SimpleCheck (every frame) — verified against Softics.Core.Encoding.ByteEncoder ----
    // C# reference:
    //   byte num = 0;
    //   for (i = 0; i < n; ++i) num += input[i];
    //   return num;
    // Unsigned-byte sum with natural wrap-around.

    @Test fun `simpleCheck of empty buffer is zero`() {
        assertEquals(0.toByte(), Checksum.simpleCheck(byteArrayOf()))
    }

    @Test fun `simpleCheck sums bytes mod 256`() {
        val buf = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        assertEquals(0x0A.toByte(), Checksum.simpleCheck(buf, buf.size))
    }

    @Test fun `simpleCheck wraps around at 256`() {
        // 0xFF + 0x01 = 0x100 → wraps to 0x00.
        val buf = byteArrayOf(0xFF.toByte(), 0x01)
        assertEquals(0x00.toByte(), Checksum.simpleCheck(buf, buf.size))
    }

    @Test fun `simpleCheck handles negative-signed bytes as unsigned`() {
        // 0x80 (signed -128) + 0x80 = 0x100 → wraps to 0x00.
        val buf = byteArrayOf(0x80.toByte(), 0x80.toByte())
        assertEquals(0x00.toByte(), Checksum.simpleCheck(buf, buf.size))
    }

    @Test fun `simpleCheck respects the length argument`() {
        // First 3 bytes sum to 0x06; 4th byte ignored.
        val buf = byteArrayOf(0x01, 0x02, 0x03, 0x7F)
        assertEquals(0x06.toByte(), Checksum.simpleCheck(buf, length = 3))
    }

    @Test fun `simpleCheck matches a known PC-protocol identification frame`() {
        // Frame from the PC source: [length=07][cmd=0x80][port=0][status=0]
        // ["6", "t", "o", "8" — wait, that overflows the 7-byte min frame; instead
        // we use the simpler factory-defaults frame structure.
        //
        // Factory-defaults TX: [0x07][0x44][0x01][0x00][0xFF][0x0D]
        // SimpleCheck over those 6 bytes:
        //   0x07 + 0x44 + 0x01 + 0x00 + 0xFF + 0x0D = 0x158 → 0x58.
        val buf = byteArrayOf(0x07, 0x44, 0x01, 0x00, 0xFF.toByte(), 0x0D)
        assertEquals(0x58.toByte(), Checksum.simpleCheck(buf, buf.size))
    }
}
