package com.github.iscle.gladendsp.ui.feature.connecting

import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.testing.FakeConnectionRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.testing.testDevice
import com.github.iscle.gladendsp.ui.feature.connecting.ConnectingUiState.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ConnectingViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val connection = FakeConnectionRepository().apply { pin = "1234" }
    private val viewModel = ConnectingViewModel(connection)
    private val state get() = viewModel.uiState.value

    @Before fun show() {
        with(rule) { viewModel.shown { it.uiState } }
    }

    @Test fun `connects once, however often the screen is recreated`() {
        viewModel.start("usb:1", "Cable")
        viewModel.start("usb:1", "Cable")
        assertEquals(listOf<Pair<String, String?>>("usb:1" to "Cable"), connection.connects)
        assertEquals(Phase.Opening, state.phase)
        connection.state.value = ConnectionState.Handshaking("usb:1")
        assertEquals(Phase.Identifying, state.phase)
    }

    @Test fun `a failure can be retried`() {
        viewModel.start("usb:1", null)
        connection.state.value = ConnectionState.Error(Problem.NoAnswer)
        assertEquals(Phase.Failed(Problem.NoAnswer), state.phase)
        viewModel.retry()
        assertEquals(2, connection.connects.size)
        assertEquals(Phase.Opening, state.phase)
    }

    @Test fun `the PIN is checked when it is complete`() {
        connection.state.value = ConnectionState.Locked("usb:1", testDevice)
        assertEquals(Phase.PinNeeded, state.phase)
        viewModel.enterPin("999")
        assertTrue(connection.unlocks.isEmpty())
        viewModel.enterPin("9999")
        assertTrue(state.isPinWrong)
        assertEquals("", state.pin)
        viewModel.enterPin("1")
        assertFalse(state.isPinWrong)
    }
}
