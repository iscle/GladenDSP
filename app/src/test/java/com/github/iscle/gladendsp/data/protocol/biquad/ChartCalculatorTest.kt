package com.github.iscle.gladendsp.data.protocol.biquad

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.Preset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartCalculatorTest {

    private val calc = ChartCalculator(sampleRateHz = 48_000.0)

    @Test fun `frequency axis has 110 points`() {
        assertEquals(110, calc.frequencyAxisHz.size)
        assertEquals(10.0, calc.frequencyAxisHz[0], 0.0)
        assertEquals(95.0, calc.frequencyAxisHz[17], 0.0)
        assertEquals(100.0, calc.frequencyAxisHz[18], 0.0)
        assertEquals(975.0, calc.frequencyAxisHz[53], 0.0)
        assertEquals(1000.0, calc.frequencyAxisHz[54], 0.0)
        assertEquals(9750.0, calc.frequencyAxisHz[89], 0.0)
        assertEquals(10_000.0, calc.frequencyAxisHz[90], 0.0)
        assertEquals(19_500.0, calc.frequencyAxisHz[109], 0.0)
    }

    @Test fun `empty preset with default level produces 20 dB attenuation (DEFAULT_RAW=40)`() {
        // No filters enabled → only the gain bias (-rawLevel/2 = -20) and no 8V bias.
        val preset = Preset()
        val curve = calc.responseForChannel(preset, channel = 0)
        for ((i, db) in curve.withIndex()) {
            assertEquals("idx=$i", -20.0, db, 1e-6)
        }
    }

    @Test fun `peaking EQ at 1 kHz with +6 dB shows the boost in the curve`() {
        val band = EqBand(enabled = true, frequencyHz = 1000, q = 1.0, gainDb = 6f)
        val eqPair = Preset.EqBank.EqPair(
            channelA = listOf(band) + List(29) { EqBand() },
        )
        val preset = Preset(
            eqs = Preset.EqBank(
                pairs = listOf(eqPair) + List(4) { Preset.EqBank.EqPair() },
            ),
            levels = LevelSettings(rawLevels = IntArray(8), mutes = BooleanArray(8)),
        )
        val curve = calc.responseForChannel(preset, channel = 0)
        // Find the index closest to 1000 Hz in the chart axis.
        val idxAt1k = calc.frequencyAxisHz.indexOfFirst { it == 1000.0 }
        assertTrue("could not find 1 kHz in axis", idxAt1k >= 0)
        // No gain bias here (raw=0 → -0/2 = 0). EQ should push us up near +6 dB at the centre.
        assertTrue("expected boost near 1 kHz, got ${curve[idxAt1k]}", curve[idxAt1k] > 4.0)
    }

    @Test fun `disabled filters contribute zero`() {
        val band = EqBand(enabled = false, frequencyHz = 1000, q = 1.0, gainDb = 12f)
        val eqPair = Preset.EqBank.EqPair(
            channelA = listOf(band) + List(29) { EqBand() },
        )
        val preset = Preset(
            eqs = Preset.EqBank(
                pairs = listOf(eqPair) + List(4) { Preset.EqBank.EqPair() },
            ),
            levels = LevelSettings(rawLevels = IntArray(8), mutes = BooleanArray(8)),
        )
        val curve = calc.responseForChannel(preset, channel = 0)
        // Zero bias on disabled band, zero gain bias → curve should be all 0 dB.
        for (db in curve) assertEquals(0.0, db, 1e-9)
    }

    @Test fun `high-pass at 80 Hz attenuates 20 Hz more than 200 Hz`() {
        val filter = BiQuadFilter(
            enabled = true,
            type = BiQuadFilter.FilterType.HighPass,
            slewRate = BiQuadFilter.SlewRate.SR12dB,
            frequencyHz = 80,
            q = 0.707,
            gainDb = 0f,
        )
        val pair = Preset.FilterBank.FilterPair(channelA = listOf(filter) + List(4) { BiQuadFilter() })
        val preset = Preset(
            filters = Preset.FilterBank(pairs = listOf(pair) + List(3) { Preset.FilterBank.FilterPair() }),
            levels = LevelSettings(rawLevels = IntArray(8), mutes = BooleanArray(8)),
        )
        val curve = calc.responseForChannel(preset, channel = 0)
        // At 20 Hz we expect substantial attenuation (12 dB/oct below cutoff).
        val idx20 = calc.frequencyAxisHz.indexOfFirst { it >= 20.0 }
        val idx200 = calc.frequencyAxisHz.indexOfFirst { it == 200.0 }
        assertTrue(
            "expected stronger attenuation at 20 Hz than 200 Hz; got ${curve[idx20]} vs ${curve[idx200]}",
            curve[idx20] < curve[idx200] - 6.0,
        )
    }

    @Test fun `6to8V8 adds +6 dB constant`() {
        val preset = Preset(
            levels = LevelSettings(rawLevels = IntArray(8), mutes = BooleanArray(8)),
        )
        val baseline = calc.responseForChannel(preset, channel = 0, is6to8V8 = false)
        val bumped = calc.responseForChannel(preset, channel = 0, is6to8V8 = true)
        for (i in baseline.indices) {
            assertEquals(baseline[i] + 6.0, bumped[i], 1e-9)
        }
    }
}
