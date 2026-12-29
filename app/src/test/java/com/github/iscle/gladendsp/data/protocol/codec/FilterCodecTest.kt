package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.QSelection
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.SlewRate
import com.github.iscle.gladendsp.domain.model.CrossoverAlignment
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import com.github.iscle.gladendsp.testing.desktopFile
import com.github.iscle.gladendsp.testing.hexToBytes
import com.github.iscle.gladendsp.testing.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FilterCodecTest {

    @Test fun `writes the same bytes as the desktop app`() {
        val rows = desktopFile("pc-biquads.csv").trim().lines().drop(1).map { it.split(',') }
        assertTrue(rows.size > 300)
        for (row in rows) {
            val filter = BiQuadFilter(
                enabled = row[4].toBoolean(),
                type = FilterType.valueOf(row[1]),
                slewRate = when (row[2]) {
                    "SR6DB" -> SlewRate.SR6dB
                    "SRUndefined" -> SlewRate.Undefined
                    else -> SlewRate.SR12dB
                },
                qSelection = QSelection.valueOf(row[3]),
                frequencyHz = row[5].toInt(),
                q = row[6].toDouble(),
                gainDb = row[7].toFloat(),
            )
            val payload = FilterCodec.encodeWrite(PresetSlot.Preset1, 1, filter, row[0].toDouble()).payload
            assertEquals("$row", row[8], payload.copyOf(20).toHex())

            val expected = row[9].hexToBytes()
            val actual = payload.copyOfRange(20, 29)
            assertEquals("$row", expected.copyOf(5).toHex(), actual.copyOf(5).toHex())
            // The desktop app truncates Q and gain, we round: never more than one step apart.
            assertTrue("$row q", abs(expected.word(5) - actual.word(5)) <= 1)
            assertTrue("$row gain", abs(expected.word(7) - actual.word(7)) <= 1)
        }
    }

    @Test fun `a read addresses the section and carries no payload`() {
        val frame = FilterCodec.encodeRead(PresetSlot.Preset3, componentIndex = 191)
        assertEquals("0762BF120D47", frame.encode().toHex())
    }

    @Test fun `every filter survives a round trip`() {
        val filters = CrossoverAlignment.entries.flatMap { alignment ->
            listOf(FilterType.HighPass, FilterType.LowPass).map {
                BiQuadFilter(true, it, frequencyHz = 3_333, q = 1.234).withAlignment(alignment)
            }
        } + listOf(
            BiQuadFilter.of(FilterType.Notch).copy(frequencyHz = 1_000, q = 20.0),
            BiQuadFilter.of(FilterType.HighShelf).copy(q = 0.75, gainDb = -7.3f),
            BiQuadFilter.of(FilterType.LowShelf).copy(q = 2.0, gainDb = 11.9f),
            BiQuadFilter.of(FilterType.BandPass).copy(q = 1.5),
            EqBand(frequencyHz = 20_000, q = 40.0, gainDb = -12f).toBiQuad(),
            EqBand(enabled = false, frequencyHz = 25, gainDb = 0.1f).toBiQuad(),
        )
        for (filter in filters) assertEquals(filter, readBack(filter))
    }

    @Test fun `tenths of a decibel read back as they were entered`() {
        for (tenths in -120..120) {
            val gain = tenths / 10f
            assertEquals(gain, readBack(EqBand(gainDb = gain).toBiQuad()).gainDb, 0f)
        }
    }

    @Test fun `a wiped slot is a blank filter`() {
        assertEquals(BiQuadFilter(), decode("00 00 00 00 00 00 00 00 00"))
        assertEquals(BiQuadFilter(), decode("7F FE FF 00 00 00 00 00 00"))
    }

    @Test fun `erased memory means the device was never set up`() {
        assertThrows(UninitializedDeviceException::class.java) { decode("FF FF FF FF FF FF FF FF FF") }
    }

    private fun readBack(filter: BiQuadFilter): BiQuadFilter =
        decode(FilterCodec.encodeWrite(PresetSlot.Preset1, 1, filter, 48_000.0).payload.copyOfRange(20, 29).toHex())!!

    private fun decode(realValues: String): BiQuadFilter? = FilterCodec.decodeReply(
        Frame(Opcodes.FILTER_RX, 1, StatusByte(PresetSlot.Preset1), realValues.hexToBytes() + ByteArray(3)),
    )

    private fun ByteArray.word(index: Int): Int = ((this[index].toInt() and 0xFF) shl 8) or (this[index + 1].toInt() and 0xFF)
}
