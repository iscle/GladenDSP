package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.dsp.FrequencyResponse
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.testing.desktopPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossoverTemplateTest {

    /** Level of an output pair at 40 Hz, 1 kHz and 10 kHz. */
    private fun CrossoverTemplate.levels(pair: Int): List<Double> =
        FrequencyResponse(48_000.0, doubleArrayOf(40.0, 1_000.0, 10_000.0)).of(applyTo(Preset()).filters(pair, 0)).toList()

    @Test fun `each speaker plays its own range`() {
        val (tweeter, midbass, sub) = (0..2).map { CrossoverTemplate.TwoWaySub.levels(it) }
        assertTrue("$tweeter", tweeter[0] < -100 && tweeter[1] < -25 && tweeter[2] > -1)
        assertTrue("$midbass", midbass[0] < -20 && midbass[1] > -1 && midbass[2] < -40)
        assertTrue("$sub", sub[0] > -1 && sub[1] < -60 && sub[2] < -100)
    }

    @Test fun `no template sends bass to a tweeter`() {
        for (template in listOf(CrossoverTemplate.TwoWaySub, CrossoverTemplate.ThreeWaySub)) {
            assertTrue("$template", template.levels(pair = 0)[0] < -100)
        }
    }

    @Test fun `templates replace the filters and nothing else`() {
        for (template in CrossoverTemplate.entries) {
            val result = template.applyTo(desktopPreset)
            assertEquals(desktopPreset, result.copy(filters = desktopPreset.filters))
            assertEquals("no leftovers", template.applyTo(Preset()).filters, result.filters)
        }
        assertEquals(Preset().filters, CrossoverTemplate.Clear.applyTo(desktopPreset).filters)
    }

    @Test fun `a template needs enough outputs`() {
        assertTrue(CrossoverTemplate.ThreeWaySub in CrossoverTemplate.availableOn(DspModel.Mode6to8))
        assertTrue(CrossoverTemplate.ThreeWaySub !in CrossoverTemplate.availableOn(DspModel.ModeD24))
    }
}
