package com.github.iscle.gladendsp.domain.dsp

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.CrossoverSlope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.testing.desktopFile
import com.github.iscle.gladendsp.testing.desktopPreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FrequencyResponseTest {

    /** The points of the desktop chart: `ChartCalculator.CalculateFrequencies`. */
    private val desktopAxis = DoubleArray(110) { i ->
        when {
            i < 18 -> i * 5 + 10.0
            i < 54 -> (i - 18) * 25 + 100.0
            i < 90 -> (i - 54) * 250 + 1_000.0
            else -> (i - 90) * 500 + 10_000.0
        }
    }

    @Test fun `curves match the desktop chart`() {
        val rows = desktopFile("pc-chart.csv").trim().lines().drop(1).map { it.split(',') }
        assertEquals(16, rows.size)
        for ((model, sampleRate, channel, points) in rows) {
            val response = FrequencyResponse(sampleRate.toDouble(), desktopAxis)
            val expected = points.split(';').map { it.toDouble() }
            val actual = response.ofChannel(desktopPreset, DspModel.valueOf(model), channel.toInt())
            for (i in expected.indices) {
                // The desktop app draws the exact centre of a notch as if there were no notch.
                if (actual[i] < -150) continue
                assertEquals("$model, $sampleRate Hz, channel $channel, ${desktopAxis[i]} Hz", expected[i], actual[i], 0.001)
            }
        }
    }

    @Test fun `a model without input equalizer ignores its bands`() {
        val response = FrequencyResponse(48_000.0, doubleArrayOf(200.0))
        val preset = Preset()
            .editEq(4, 0..1) { bands -> bands.map { it.copy(gainDb = 6f) } }
        assertEquals(0.0, response.ofChannel(preset, DspModel.Mode4to6, 0).single(), 1e-9)
    }

    @Test fun `disabled and neutral sections change nothing`() {
        val response = FrequencyResponse(48_000.0, FrequencyResponse.logAxis(20))
        val sections = listOf(
            EqBand(enabled = false, gainDb = 9f).toBiQuad(),
            EqBand(gainDb = 0f).toBiQuad(),
            BiQuadFilter.of(FilterType.LowPass).copy(enabled = false),
        )
        assertArrayEquals(DoubleArray(20), response.of(sections), 0.0)
    }

    @Test fun `an equalizer band peaks at its gain`() {
        val response = FrequencyResponse(48_000.0, doubleArrayOf(1_000.0))
        assertEquals(6.0, response.of(listOf(EqBand(frequencyHz = 1_000, gainDb = 6f).toBiQuad())).single(), 1e-6)
    }

    @Test fun `slopes cross at their nominal level and fall as steeply as they say`() {
        val response = FrequencyResponse(192_000.0, doubleArrayOf(1_000.0, 50.0, 25.0))
        val expected = mapOf(
            CrossoverSlope.Butterworth6 to (-3.0 to 6.0),
            CrossoverSlope.LinkwitzRiley12 to (-6.0 to 12.0),
            CrossoverSlope.Butterworth12 to (-3.0 to 12.0),
            CrossoverSlope.Butterworth18 to (-3.0 to 18.0),
            CrossoverSlope.LinkwitzRiley24 to (-6.0 to 24.0),
            CrossoverSlope.Butterworth24 to (-3.0 to 24.0),
        )
        assertEquals(CrossoverSlope.entries.toSet(), expected.keys)
        for ((slope, figures) in expected) {
            val (corner, octaveAbove, octaveBelow) = response.of(slope.filters(FilterType.HighPass, 1_000))
            assertEquals("$slope corner", figures.first, corner, 0.05)
            assertEquals("$slope per octave", figures.second, octaveAbove - octaveBelow, 0.1)
        }
    }

    @Test fun `the logarithmic axis spans the audible range`() {
        val axis = FrequencyResponse.logAxis(4)
        assertArrayEquals(doubleArrayOf(20.0, 200.0, 2_000.0, 20_000.0), axis, 1e-6)
    }
}
