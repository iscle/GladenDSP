package com.github.iscle.gladendsp.ui.feature.settings

import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import com.github.iscle.gladendsp.testing.FakeConnectionRepository
import com.github.iscle.gladendsp.testing.FakeSettingsRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.testing.testDevice
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val connection = FakeConnectionRepository(ConnectionState.Connected("usb:1", testDevice))
    private val viewModel = SettingsViewModel(FakeSettingsRepository(), connection)
    private val state get() = viewModel.uiState.value

    @Before fun show() {
        with(rule) { viewModel.shown { it.uiState } }
    }

    @Test fun `changes the theme`() {
        viewModel.setTheme(ThemeMode.Light)
        assertEquals(ThemeMode.Light, state.settings.theme)
    }

    @Test fun `reports whether the PIN arrived`() {
        viewModel.setPin("1234")
        assertEquals("1234", connection.pin)
        assertEquals(UiText(R.string.settings_done_pin_set), state.message)
        connection.outcome = Result.failure(ProblemException(Problem.NoAnswer))
        viewModel.setPin(null)
        assertEquals("1234", connection.pin)
        assertEquals(UiText(R.string.settings_failed, listOf(Problem.NoAnswer.text)), state.message)
    }

    @Test fun `resets the remote and disconnects`() {
        viewModel.resetRemote()
        assertEquals(1, connection.remoteResets)
        viewModel.leave()
        assertNull(state.device)
    }
}
