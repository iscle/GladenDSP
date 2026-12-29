package com.github.iscle.gladendsp.ui.feature.settings

import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import com.github.iscle.gladendsp.testing.FakeConnectionRepository
import com.github.iscle.gladendsp.testing.FakeSettingsRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.testing.testDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.IOException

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
        assertEquals("PIN set", state.message)
        connection.outcome = Result.failure(IOException("no answer"))
        viewModel.setPin(null)
        assertEquals("1234", connection.pin)
        assertEquals("That did not work: no answer", state.message)
    }

    @Test fun `resets the remote and disconnects`() {
        viewModel.resetRemote()
        assertEquals(1, connection.remoteResets)
        viewModel.leave()
        assertNull(state.device)
    }
}
