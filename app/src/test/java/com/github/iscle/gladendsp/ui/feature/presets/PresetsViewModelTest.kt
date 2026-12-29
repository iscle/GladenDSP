package com.github.iscle.gladendsp.ui.feature.presets

import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.repository.PresetFile
import com.github.iscle.gladendsp.domain.repository.PresetFileRepository
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.testing.desktopPreset
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class PresetsViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private object Files : PresetFileRepository {
        var content: Result<PresetFile> = Result.failure(IOException("empty"))
        val written = mutableListOf<Triple<String, PresetFormat, Preset>>()

        override suspend fun read(uri: String) = content
        override suspend fun write(uri: String, format: PresetFormat, preset: Preset, model: DspModel): Result<Unit> {
            written += Triple(uri, format, preset)
            return Result.success(Unit)
        }
    }

    private val tuning = FakeTuningRepository(preset = desktopPreset)
    private val viewModel = PresetsViewModel(tuning, Files)
    private val state get() = viewModel.uiState.value

    @Before fun show() {
        with(rule) { viewModel.shown { it.uiState } }
    }

    @Test fun `copies the active preset to another slot`() {
        viewModel.copy(PresetSlot.Preset1, PresetSlot.Preset4)
        assertEquals(desktopPreset, tuning.session.value!!.presets[3])
        assertEquals(UiText(R.string.presets_copied, listOf(1, 4)), state.message)
        viewModel.messageShown()
        assertNull(state.message)
    }

    @Test fun `an import waits for confirmation`() {
        Files.content = Result.success(PresetFile("Summer", desktopPreset, DspModel.ModeD26))
        viewModel.openFile("content://x", PresetSlot.Preset2)
        assertEquals("Summer", state.imported?.file?.name)
        assertTrue(state.imported!!.isForAnother(state.model))
        assertEquals(Preset(), tuning.session.value!!.presets[1])
        viewModel.confirmImport()
        assertEquals(desktopPreset, tuning.session.value!!.presets[1])
        assertNull(state.imported)
    }

    @Test fun `a file that cannot be read changes nothing`() {
        Files.content = Result.failure(ProblemException(Problem.NotAPreset))
        viewModel.openFile("content://x", PresetSlot.Preset2)
        assertNull(state.imported)
        assertEquals(Problem.NotAPreset.text, state.message)
    }

    @Test fun `shows that a preset is on its way and why it failed`() {
        tuning.outcome = CompletableDeferred()
        viewModel.copy(PresetSlot.Preset1, PresetSlot.Preset2)
        assertTrue(state.isWriting)
        tuning.outcome.complete(Result.failure(ProblemException(Problem.NoAnswer)))
        assertFalse(state.isWriting)
        assertEquals(UiText(R.string.presets_send_failed, listOf(Problem.NoAnswer.text)), state.message)
    }

    @Test fun `exports the chosen slot`() {
        viewModel.export("content://y", PresetSlot.Preset1, PresetFormat.Windows)
        assertEquals(Triple("content://y", PresetFormat.Windows, desktopPreset), Files.written.last())
    }
}
