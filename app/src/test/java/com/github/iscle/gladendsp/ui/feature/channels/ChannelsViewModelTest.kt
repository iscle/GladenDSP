package com.github.iscle.gladendsp.ui.feature.channels

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.usecase.ComputeTimeAlignmentUseCase
import com.github.iscle.gladendsp.testing.FakeSettingsRepository
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ChannelsViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val preset = Preset(levels = LevelSettings(IntArray(8) { it * 10 }))

    private fun viewModel(tuning: FakeTuningRepository) = with(rule) {
        ChannelsViewModel(tuning, FakeSettingsRepository(), ComputeTimeAlignmentUseCase()).shown { it.uiState }
    }

    @Test fun `shows the outputs the model has, in its own decibels`() {
        val state = viewModel(FakeTuningRepository(DspModel.ModeD24, preset)).uiState.value
        assertEquals(6, state.channels.size)
        // The D2-100.4 has 6 dB of headroom.
        assertEquals(6.0, state.channels[0].levelDb, 0.0)
        assertEquals(1.0, state.channels[1].levelDb, 0.0)
    }

    @Test fun `an output that is not linked moves alone`() {
        val tuning = FakeTuningRepository(preset = preset)
        val viewModel = viewModel(tuning)
        viewModel.toggleLink(1)
        viewModel.toggleLink(2)
        viewModel.setLevel(0, 7)
        assertEquals(listOf(7, 10, 20, 30, 40, 50, 60, 70), tuning.preset.levels.rawLevels.toList())
    }

    @Test fun `linked outputs keep their balance, also at the end of the range`() {
        val tuning = FakeTuningRepository(preset = preset)
        val viewModel = viewModel(tuning)
        viewModel.toggleLink(1)
        viewModel.toggleLink(3)
        viewModel.setLevel(3, 35)
        assertEquals(15, tuning.preset.levels.rawLevels[1])
        viewModel.setLevel(3, 0)
        assertEquals(0, tuning.preset.levels.rawLevels[1])
        assertEquals(20, tuning.preset.levels.rawLevels[3])
    }

    @Test fun `linked delays, mutes and polarity follow`() {
        val tuning = FakeTuningRepository()
        val viewModel = viewModel(tuning)
        viewModel.toggleLink(0)
        viewModel.toggleLink(5)
        viewModel.setDelay(0, 51)
        viewModel.setMuted(5, true)
        viewModel.setInverted(0, true)
        assertEquals(51, tuning.preset.timeDelay.unitsPerChannel[5])
        assertTrue(tuning.preset.levels.mutes[0])
        assertTrue(tuning.preset.phase.isInverted(5))
        assertFalse(tuning.preset.phase.isInverted(1))
    }

    @Test fun `distances become delays`() {
        val tuning = FakeTuningRepository()
        viewModel(tuning).alignTo(listOf(134.3, 100.0) + List(6) { null })
        assertEquals(TimeDelaySettings.MIN_UNITS, tuning.preset.timeDelay.unitsPerChannel[0])
        assertEquals(1.0, tuning.preset.timeDelay.ms(1), 0.001)
    }

    @Test fun `the unit is remembered`() {
        val viewModel = viewModel(FakeTuningRepository())
        viewModel.setDelayUnit(DelayUnit.Centimeters)
        assertEquals(DelayUnit.Centimeters, viewModel.uiState.value.delayUnit)
    }
}
