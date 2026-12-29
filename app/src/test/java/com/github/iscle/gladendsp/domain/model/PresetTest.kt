package com.github.iscle.gladendsp.domain.model

import com.github.iscle.gladendsp.testing.desktopPreset
import com.github.iscle.gladendsp.testing.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetTest {

    @Test fun `the default preset plays inputs 1+2 on every output`() {
        val main = Preset().mixer.inputs[MixerSource.Main.ordinal]
        assertTrue(main.enabled)
        for (output in 0..3) for (input in 0..3) {
            assertEquals(if (input == 0) 100 else 0, main.matrix[MixerSettings.cell(output, input)])
        }
        assertTrue(Preset().mixer.inputs.drop(1).none { it.enabled })
    }

    @Test fun `the banks have exactly the slots of the device`() {
        val preset = Preset()
        assertEquals(listOf(5, 5, 4, 4), (0..3).map { preset.filters(it, 1).size })
        assertEquals(listOf(30, 25, 9, 9, 9), (0..4).map { preset.eq(it, 0).size })
    }

    @Test fun `edits reach only the chosen side`() {
        val edited = Preset().editEq(1, sides = 1..1) { it.with(0, EqBand(gainDb = 3f)) }
        assertEquals(Preset().eq(1, 0), edited.eq(1, 0))
        assertEquals(3f, edited.eq(1, 1)[0].gainDb)
        val both = Preset().editFilters(2, sides = 0..1) { it.with(0, BiQuadFilter(enabled = true)) }
        assertTrue(both.filters(2, 0)[0].enabled && both.filters(2, 1)[0].enabled)
    }

    @Test fun `the input equalizer is mono`() {
        val edited = Preset().editEq(ChannelLayout.INPUT_EQ_PAIR, sides = 0..0) { it.with(0, EqBand(gainDb = 3f)) }
        assertEquals(edited.eq(4, 0), edited.eq(4, 1))
    }

    @Test fun `normalizing leaves a valid preset alone`() {
        assertEquals(desktopPreset, desktopPreset.normalized())
    }

    @Test fun `normalizing repairs presets of older versions`() {
        val old = Preset(
            timeDelay = TimeDelaySettings(IntArray(8)),
            levels = LevelSettings(IntArray(8) { 400 }),
            filters = Preset.FilterBank(
                List(4) { Preset.FilterBank.FilterPair(List(5) { BiQuadFilter(frequencyHz = 5) }, emptyList()) },
            ),
            eqs = Preset.EqBank(List(5) { Preset.EqBank.EqPair(List(30) { EqBand(gainDb = 40f, q = 0.1) }, emptyList()) }),
            mixer = MixerSettings(List(4) { MixerSettings.MixerInput(IntArray(16) { 200 }, threshold = 0) }, offDelaySteps = 99),
        ).normalized()

        assertEquals(List(8) { 1 }, old.timeDelay.unitsPerChannel.toList())
        assertEquals(List(8) { 254 }, old.levels.rawLevels.toList())
        assertEquals(4, old.filters(3, 0).size)
        assertEquals(10, old.filters(3, 0)[0].frequencyHz)
        assertEquals(Preset().filters(0, 1), old.filters(0, 1))
        assertEquals(EqBand(gainDb = 12f, q = 0.5), old.eq(2, 0).last())
        assertEquals(9, old.eq(2, 0).size)
        assertEquals(45, old.mixer.inputs[1].threshold)
        assertEquals(100, old.mixer.inputs[1].matrix[0])
        assertEquals(60, old.mixer.offDelaySteps)
        assertTrue("the main source cannot be off", old.mixer.inputs[0].enabled)
    }

    @Test fun `malformed settings are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { LevelSettings(rawLevels = IntArray(7)) }
        assertThrows(IllegalArgumentException::class.java) { TimeDelaySettings(IntArray(9)) }
        assertThrows(IllegalArgumentException::class.java) { MixerSettings.MixerInput(IntArray(8)) }
        assertThrows(IllegalArgumentException::class.java) { MixerSettings(inputs = emptyList()) }
    }

    @Test fun `delays convert between units and milliseconds`() {
        assertEquals(1, TimeDelaySettings.unitsFromMs(0.0))
        assertEquals(49, TimeDelaySettings.unitsFromMs(1.0))
        assertEquals(721, TimeDelaySettings.unitsFromMs(15.0))
        assertEquals(15.625, TimeDelaySettings.unitsToMs(751), 0.0)
        assertEquals(751, TimeDelaySettings.unitsFromMs(20.0))
        for (units in TimeDelaySettings.UNIT_RANGE) {
            assertEquals(units, TimeDelaySettings.unitsFromMs(TimeDelaySettings.unitsToMs(units)))
        }
    }

    @Test fun `equalizer layouts follow the third-octave series`() {
        assertEquals(25, EqRange.Fullrange.frequencies(0).first())
        assertEquals(50 to 12_500, EqRange.Fullrange.frequencies(1).let { it.first() to it.last() })
        assertEquals(50 to 12_800, EqRange.Fullrange.frequencies(2).let { it.first() to it.last() })
        assertEquals(50 to 315, EqRange.Woofer.frequencies(2).let { it.first() to it.last() })
        assertEquals(400 to 2_500, EqRange.Midrange.frequencies(3).let { it.first() to it.last() })
        assertEquals(3_150 to 20_000, EqRange.Tweeter.frequencies(3).let { it.first() to it.last() })
        for (range in EqRange.entries) for (pair in 0..4) {
            assertEquals(ChannelLayout.eqBands(pair), range.frequencies(pair).size)
        }
    }
}
