package com.github.iscle.gladendsp.ui.feature.workspace

import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.repository.SyncStatus
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class WorkspaceViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val tuning = FakeTuningRepository()
    private val viewModel = WorkspaceViewModel(tuning)
    private val state get() = viewModel.uiState.value

    @Before fun show() {
        with(rule) { viewModel.shown { it.uiState } }
    }

    @Test fun `only a session on the device has a sync state`() {
        assertEquals(SyncStatus.InSync, state.sync)
        tuning.session.update { it!!.copy(isOnDevice = false) }
        assertNull(state.sync)
    }

    @Test fun `switching presets waits for the device`() {
        tuning.outcome = CompletableDeferred()
        viewModel.selectSlot(PresetSlot.Preset3)
        assertEquals(PresetSlot.Preset1, state.activeSlot)
        tuning.outcome.complete(Result.success(Unit))
        assertEquals(PresetSlot.Preset3, state.activeSlot)
    }

    @Test fun `a switch that fails is reported`() {
        tuning.outcome = CompletableDeferred(Result.failure(ProblemException(Problem.NoAnswer)))
        viewModel.selectSlot(PresetSlot.Preset2)
        assertEquals(UiText(R.string.workspace_switch_failed, listOf(2, Problem.NoAnswer.text)), state.message)
        viewModel.messageShown()
        assertNull(state.message)
    }
}
