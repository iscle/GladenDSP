package com.github.iscle.gladendsp.domain.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixerSettingsTest {

    @Test fun `defaults mirror the Windows tuner`() {
        val s = MixerSettings()
        assertEquals("DataMixer.Delay default", 6, s.delay)
        assertEquals(MixerSettings.DELAY_DEFAULT, s.delay)
        assertFalse(s.volumeAdaption)
        assertEquals(MixerSettings.INPUT_COUNT, s.inputs.size)
    }

    @Test fun `main input is enabled by default and the rest are disabled`() {
        val s = MixerSettings()
        assertTrue(s.inputs[MixerSettings.MAIN_INDEX].enabled)
        assertFalse(s.inputs[1].enabled)
        assertFalse(s.inputs[2].enabled)
        assertFalse(s.inputs[MixerSettings.OPTICAL_INDEX].enabled)
    }

    @Test fun `matrix cells default to zero percent`() {
        val s = MixerSettings()
        for (input in s.inputs) {
            assertEquals(MixerSettings.MATRIX_CELLS, input.matrix.size)
            assertArrayEquals(IntArray(MixerSettings.MATRIX_CELLS), input.matrix)
        }
    }

    @Test fun `threshold default is inside the valid range`() {
        val s = MixerSettings()
        for (input in s.inputs) {
            assertTrue(
                "threshold ${input.threshold} not in [${MixerSettings.THRESHOLD_MIN}..${MixerSettings.THRESHOLD_MAX}]",
                input.threshold in MixerSettings.THRESHOLD_MIN..MixerSettings.THRESHOLD_MAX,
            )
        }
    }

    @Test fun `mixer input rejects wrong matrix size`() {
        runCatching {
            MixerSettings.MixerInput(matrix = IntArray(8))
        }.also { assertTrue(it.isFailure) }
    }
}
