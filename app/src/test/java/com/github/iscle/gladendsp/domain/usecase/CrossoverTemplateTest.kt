package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.Preset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossoverTemplateTest {

    @Test fun `flat template disables every slot`() {
        val full = Preset().withSomeEnabledFilters()
        val result = CrossoverTemplate.Flat.applyTo(full)
        for (pair in result.filters.pairs) {
            for (f in pair.channelA + pair.channelB) {
                assertFalse("expected disabled, got $f", f.enabled)
            }
        }
    }

    @Test fun `2-way active template puts HP on pair 0 and LP on pair 1`() {
        val result = CrossoverTemplate.TwoWayActiveFront.applyTo(Preset())
        val pair0Slot0 = result.filters.pairs[0].channelA[0]
        assertEquals(BiQuadFilter.FilterType.HighPass, pair0Slot0.type)
        assertEquals(2500, pair0Slot0.frequencyHz)
        val pair1Slot0 = result.filters.pairs[1].channelA[0]
        assertEquals(BiQuadFilter.FilterType.LowPass, pair1Slot0.type)
        assertEquals(2500, pair1Slot0.frequencyHz)
        // Other pairs should be all-disabled.
        for (pairIdx in 2 until Preset.FilterBank.PAIR_COUNT) {
            for (f in result.filters.pairs[pairIdx].channelA + result.filters.pairs[pairIdx].channelB) {
                assertFalse("pair $pairIdx should be disabled", f.enabled)
            }
        }
    }

    @Test fun `3-way active template fills three pairs`() {
        val result = CrossoverTemplate.ThreeWayActiveFront.applyTo(Preset())
        assertEquals(BiQuadFilter.FilterType.HighPass, result.filters.pairs[0].channelA[0].type)
        // Pair 1 should have HP then LP (the band-pass cascade).
        assertEquals(BiQuadFilter.FilterType.HighPass, result.filters.pairs[1].channelA[0].type)
        assertEquals(BiQuadFilter.FilterType.LowPass, result.filters.pairs[1].channelA[1].type)
        assertEquals(BiQuadFilter.FilterType.LowPass, result.filters.pairs[2].channelA[0].type)
        for (f in result.filters.pairs[3].channelA + result.filters.pairs[3].channelB) {
            assertFalse(f.enabled)
        }
    }

    @Test fun `sub plus main template configures pair 0 and pair 3`() {
        val result = CrossoverTemplate.SubAndMain.applyTo(Preset())
        assertEquals(BiQuadFilter.FilterType.HighPass, result.filters.pairs[0].channelA[0].type)
        assertEquals(60, result.filters.pairs[0].channelA[0].frequencyHz)
        assertEquals(BiQuadFilter.FilterType.LowPass, result.filters.pairs[3].channelA[0].type)
        assertEquals(80, result.filters.pairs[3].channelA[0].frequencyHz)
        assertEquals(BiQuadFilter.SlewRate.SR24dB, result.filters.pairs[3].channelA[0].slewRate)
    }

    @Test fun `templates leave non-filter state alone`() {
        val preset = Preset().copy(
            levels = com.github.iscle.gladendsp.domain.model.LevelSettings(
                rawLevels = IntArray(8) { 42 + it },
                mutes = BooleanArray(8).also { it[3] = true },
            ),
        )
        val result = CrossoverTemplate.TwoWayActiveFront.applyTo(preset)
        assertEquals(preset.levels, result.levels)
        assertEquals(preset.eqs, result.eqs)
        assertEquals(preset.mixer, result.mixer)
        assertEquals(preset.phase, result.phase)
        assertEquals(preset.timeDelay, result.timeDelay)
    }

    @Test fun `byId resolves every template in ALL`() {
        for (t in CrossoverTemplate.ALL) {
            assertEquals(t, CrossoverTemplate.byId(t.id))
        }
        assertNotNull(CrossoverTemplate.ALL.find { it.id == "flat" })
    }

    private fun Preset.withSomeEnabledFilters(): Preset = copy(
        filters = Preset.FilterBank(
            pairs = List(Preset.FilterBank.PAIR_COUNT) {
                Preset.FilterBank.FilterPair(
                    channelA = List(Preset.FilterBank.FILTERS_PER_PAIR) {
                        BiQuadFilter(enabled = true, type = BiQuadFilter.FilterType.EQ, frequencyHz = 1000)
                    },
                )
            },
        ),
    )
}
