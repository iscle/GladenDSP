package com.github.iscle.gladendsp.ui.feature.overview

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.testing.FakeSettingsRepository
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class OverviewViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val tuning = FakeTuningRepository(DspModel.Mode4to6)
    private val viewModel = OverviewViewModel(tuning, FakeSettingsRepository(), rule.dispatcher)
    private val state get() = viewModel.uiState.value

    @Before fun show() {
        with(rule) { viewModel.shown { it.uiState } }
    }

    @Test fun `describes the band of every output`() {
        tuning.edit { CrossoverTemplate.TwoWaySub.applyTo(it) }
        assertEquals(6, state.outputs.size)
        assertEquals(2_500, state.outputs[0].highPass?.frequencyHz)
        assertNull(state.outputs[0].lowPass)
        assertEquals("80 Hz – 2.5 kHz".length, bandLabel(state.outputs[2].highPass, state.outputs[2].lowPass).length)
        assertEquals("Below 80 Hz", bandLabel(state.outputs[4].highPass, state.outputs[4].lowPass))
    }

    @Test fun `curves can be hidden, and muted outputs have none`() {
        viewModel.toggle(1)
        tuning.edit { it.copy(levels = it.levels.withMute(2, true)) }
        assertEquals(listOf(0, 3, 4, 5), state.outputs.filter { it.isShown }.map { it.channel })
        viewModel.toggle(1)
        assertTrue(state.outputs[1].isShown)
        assertFalse(state.outputs[2].isShown)
    }
}
