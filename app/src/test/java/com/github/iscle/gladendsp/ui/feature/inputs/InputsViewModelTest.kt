package com.github.iscle.gladendsp.ui.feature.inputs

import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class InputsViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val tuning = FakeTuningRepository()
    private val viewModel = InputsViewModel(tuning)

    @Test fun `each source is edited on its own`() = with(rule) {
        viewModel.shown { it.uiState }
        viewModel.selectSource(MixerSource.AuxB)
        viewModel.setEnabled(true)
        viewModel.setCell(output = 1, input = 2, percent = 60)
        assertEquals(60, viewModel.uiState.value.input.matrix[MixerSettings.cell(1, 2)])
        assertTrue(viewModel.uiState.value.input.enabled)
        assertEquals(MixerSettings().inputs[0], tuning.preset.mixer.inputs[0])
        assertEquals(MixerSettings().inputs[1], tuning.preset.mixer.inputs[1])
    }

    @Test fun `the most sensitive setting is the lowest threshold`() {
        viewModel.selectSource(MixerSource.AuxA)
        viewModel.setSensitivity(1f)
        assertEquals(45, tuning.preset.mixer.inputs[1].threshold)
        viewModel.setSensitivity(0f)
        assertEquals(194, tuning.preset.mixer.inputs[1].threshold)
    }

    @Test fun `every whole percent of sensitivity reads back as itself`() {
        viewModel.selectSource(MixerSource.Optical)
        for (percent in 0..100) {
            viewModel.setSensitivity(percent / 100f)
            val threshold = tuning.preset.mixer.inputs[3].threshold
            assertEquals(percent, Math.round(InputsViewModel.sensitivityOf(threshold) * 100))
        }
    }

    @Test fun `the hold time stays in range`() {
        viewModel.setOffDelay(99)
        assertEquals(60, tuning.preset.mixer.offDelaySteps)
    }
}
