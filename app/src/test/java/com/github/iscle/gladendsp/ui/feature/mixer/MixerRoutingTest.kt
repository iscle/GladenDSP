package com.github.iscle.gladendsp.ui.feature.mixer

import com.github.iscle.gladendsp.data.protocol.codec.MixerCodec
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the mixer routing UI ↔ wire alignment: when the user moves the
 * "Output O ← Input I" slider, the byte at wire offset `O*4 + I` must change.
 * If `MixerRouting.cellIndex` ever gets transposed, the wrong physical output
 * would receive the new mix value — these tests catch that.
 */
class MixerRoutingTest {

    @Test fun `cellIndex matches the wire layout`() {
        assertEquals(0, MixerRouting.cellIndex(0, 0))
        assertEquals(1, MixerRouting.cellIndex(0, 1))
        assertEquals(4, MixerRouting.cellIndex(1, 0))
        assertEquals(5, MixerRouting.cellIndex(1, 1))
        assertEquals(15, MixerRouting.cellIndex(3, 3))
    }

    @Test fun `cellIndex is bijective across the 4x4 grid`() {
        val seen = mutableSetOf<Int>()
        for (o in 0 until MixerSettings.MATRIX_DIM) {
            for (i in 0 until MixerSettings.MATRIX_DIM) {
                val idx = MixerRouting.cellIndex(o, i)
                assertTrue("index $idx outside matrix", idx in 0 until MixerSettings.MATRIX_CELLS)
                assertTrue("duplicate index $idx for ($o,$i)", seen.add(idx))
            }
        }
        assertEquals(MixerSettings.MATRIX_CELLS, seen.size)
    }

    @Test fun `cellIndex rejects out-of-range coords`() {
        assertTrue(runCatching { MixerRouting.cellIndex(-1, 0) }.isFailure)
        assertTrue(runCatching { MixerRouting.cellIndex(0, 4) }.isFailure)
    }

    @Test fun `output and input labels cover the 4x4 routing`() {
        assertEquals(MixerSettings.MATRIX_DIM, MixerRouting.outputLabels.size)
        assertEquals(MixerSettings.MATRIX_DIM, MixerRouting.inputLabels.size)
        assertFalse(MixerRouting.outputLabels.any { it.isBlank() })
        assertFalse(MixerRouting.inputLabels.any { it.isBlank() })
        // The fourth input is the optical/SP-DIF source — not an analog pair.
        assertTrue(MixerRouting.inputLabels.last().contains("Optical", ignoreCase = true))
    }

    @Test fun `setting the (output=2, input=1) cell lands in wire byte 9`() {
        val matrix = IntArray(MixerSettings.MATRIX_CELLS)
        matrix[MixerRouting.cellIndex(output = 2, input = 1)] = 75
        val frame = MixerCodec.encodeWriteMatrix(
            preset = PresetSlot.Preset1,
            mixerInput = 1,
            matrixPercent = matrix,
        )
        // 2 * 4 + 1 = 9, and 75% → round(75 * 1.28) = 96.
        assertEquals(96.toByte(), frame.payload[9])
        // Every other byte stays 0.
        for (i in frame.payload.indices) {
            if (i != 9) assertEquals("byte $i should be zero", 0.toByte(), frame.payload[i])
        }
    }

}
