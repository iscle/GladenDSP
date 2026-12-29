package com.github.iscle.gladendsp.ui.feature.sound

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.CrossoverSlope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.EqRange
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.testing.with
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SoundViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val tuning = FakeTuningRepository()
    private val viewModel = SoundViewModel(tuning, rule.dispatcher)
    private val state get() = viewModel.uiState.value

    private fun show() = with(rule) { viewModel.shown { it.uiState } }

    @Test fun `equal channels are tuned together`() {
        show()
        assertNull(state.side)
        viewModel.setSlope(FilterType.HighPass, CrossoverSlope.LinkwitzRiley24)
        assertEquals(80, state.highPass.current?.frequencyHz)
        assertEquals(CrossoverSlope.LinkwitzRiley24, state.highPass.current?.slope)
        assertEquals(tuning.preset.filters(0, 0), tuning.preset.filters(0, 1))
        assertEquals(2, state.filters.count { it.enabled })
    }

    @Test fun `channels that differ are never overwritten by accident`() {
        show()
        viewModel.selectSide(1)
        viewModel.setSlope(FilterType.LowPass, CrossoverSlope.Butterworth12)
        val right = tuning.preset.filters(0, 1)
        // Asking for both has no effect until the user says whose tuning wins.
        viewModel.selectSide(null)
        assertTrue(state.sidesDiffer)
        assertEquals(0, state.side)
        viewModel.setSlope(FilterType.HighPass, CrossoverSlope.Butterworth12)
        assertEquals(right, tuning.preset.filters(0, 1))

        viewModel.copySide(1)
        assertNull(state.side)
        assertEquals(right, tuning.preset.filters(0, 0))
    }

    @Test fun `another preset with unequal channels is protected too`() = runTest {
        show()
        tuning.selectSlot(PresetSlot.Preset2)
        tuning.edit { it.editEq(0, listOf(1)) { bands -> bands.with(0, EqBand(gainDb = 3f)) } }
        viewModel.setBand(0) { it.copy(gainDb = -2f) }
        assertEquals(3f, tuning.preset.eq(0, 1)[0].gainDb)
    }

    @Test fun `moving an edge keeps the slope`() {
        show()
        viewModel.setSlope(FilterType.LowPass, CrossoverSlope.Butterworth18)
        viewModel.setEdgeFrequency(FilterType.LowPass, 315)
        assertEquals(315, state.lowPass.current?.frequencyHz)
        assertEquals(CrossoverSlope.Butterworth18, state.lowPass.current?.slope)
    }

    @Test fun `only slopes with enough free filters are offered`() {
        show()
        for (slot in 0..3) viewModel.setFilter(slot, BiQuadFilter.of(FilterType.Notch))
        assertTrue(state.hasFreeFilter)
        assertTrue(CrossoverSlope.Butterworth12 in state.highPass.slopes)
        assertFalse(CrossoverSlope.LinkwitzRiley24 in state.highPass.slopes)
    }

    @Test fun `switching an edge off leaves the other filters`() {
        show()
        viewModel.setFilter(0, BiQuadFilter.of(FilterType.Notch))
        viewModel.setSlope(FilterType.HighPass, CrossoverSlope.LinkwitzRiley24)
        viewModel.setSlope(FilterType.HighPass, null)
        assertNull(state.highPass.current)
        assertEquals(listOf(FilterType.Notch), state.filters.filter { it.enabled }.map { it.type })
    }

    @Test fun `values stay within what the device accepts`() {
        show()
        viewModel.setBand(3) { it.copy(gainDb = 40f, frequencyHz = 90_000, q = 0.0) }
        assertEquals(EqBand(gainDb = 12f, frequencyHz = 20_000, q = 0.5), state.bands[3])
    }

    @Test fun `the input equalizer is one mono channel without crossover`() {
        show()
        viewModel.selectPair(ChannelLayout.INPUT_EQ_PAIR)
        assertEquals(SoundUiState.Tool.Equalizer, state.tool)
        assertEquals(9, state.bands.size)
        viewModel.setBand(2) { it.copy(gainDb = 4f) }
        assertEquals(4f, tuning.preset.eq(ChannelLayout.INPUT_EQ_PAIR, 1)[2].gainDb)
        assertNull(state.side)
    }

    @Test fun `resetting spreads the bands over the speaker's range`() {
        show()
        viewModel.selectPair(3)
        viewModel.setBand(0) { it.copy(gainDb = 4f) }
        viewModel.setAllBandsEnabled(false)
        viewModel.resetBands(EqRange.Woofer)
        assertEquals(EqRange.Woofer.frequencies(3), state.bands.map { it.frequencyHz })
        assertTrue(state.bands.all { it.enabled && it.gainDb == 0f })
    }

    @Test fun `a template sets all outputs at once`() {
        show()
        viewModel.applyTemplate(CrossoverTemplate.TwoWaySub)
        assertEquals(2_500, state.highPass.current?.frequencyHz)
        viewModel.selectPair(2)
        assertEquals(80, state.lowPass.current?.frequencyHz)
    }

    @Test fun `the curve follows the visible tool`() {
        show()
        viewModel.setSlope(FilterType.HighPass, CrossoverSlope.LinkwitzRiley24)
        assertTrue(state.curve.first() < -40)
        assertEquals(DspModel.Mode6to8.outputPairs.toSet() - 0, state.neighbours.keys)
        viewModel.selectTool(SoundUiState.Tool.Equalizer)
        assertEquals(0.0, state.curve.first(), 0.0)
    }
}
