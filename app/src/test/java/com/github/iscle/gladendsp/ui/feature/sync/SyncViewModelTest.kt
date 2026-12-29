package com.github.iscle.gladendsp.ui.feature.sync

import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.PhoneCopies
import com.github.iscle.gladendsp.domain.repository.TuningSource
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import com.github.iscle.gladendsp.testing.FakeConnectionRepository
import com.github.iscle.gladendsp.testing.FakeTuningRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import com.github.iscle.gladendsp.testing.testDevice
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class SyncViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val tuning = FakeTuningRepository().apply {
        outcome = CompletableDeferred()
        copies = PhoneCopies(thisDeviceEditedAt = 5)
    }
    private val connection = FakeConnectionRepository(ConnectionState.Connected("usb:1", testDevice))
    private val viewModel by lazy { SyncViewModel(connection, tuning) }
    private val state get() = viewModel.uiState.value

    @Test fun `offers what the phone has for this device`() {
        assertEquals("6to8", state.deviceName)
        assertEquals(5L, state.copies.thisDeviceEditedAt)
    }

    @Test fun `loading reports progress and finishes`() {
        viewModel.load()
        assertEquals(SyncUiState.Transfer(isUpload = false, 0.5f), state.transfer)
        tuning.outcome.complete(Result.success(Unit))
        assertTrue(state.isDone)
        assertNull(state.transfer)
    }

    @Test fun `an erased processor offers to be written instead`() {
        tuning.outcome.complete(Result.failure(UninitializedDeviceException()))
        viewModel.load()
        assertTrue(state.isErased)
        assertNull(state.error)
        assertFalse(state.isDone)
    }

    @Test fun `an interrupted upload says that the processor is incomplete`() {
        viewModel.send(TuningSource.Defaults)
        viewModel.cancel()
        assertNull(state.transfer)
        assertTrue(state.error!!.contains("not sent completely"))
        tuning.outcome = CompletableDeferred(Result.failure(IOException("No answer")))
        viewModel.send(TuningSource.Defaults)
        assertTrue(state.error!!.startsWith("No answer. "))
    }

    @Test fun `cancelling a download has no consequences`() {
        viewModel.load()
        viewModel.cancel()
        assertNull(state.error)
    }

    @Test fun `a second tap does not start a second transfer`() {
        viewModel.send(TuningSource.Offline)
        viewModel.send(TuningSource.Defaults)
        assertEquals(listOf(TuningSource.Offline), tuning.sent)
    }

    @Test fun `leaving disconnects`() {
        viewModel.disconnect()
        assertEquals(ConnectionState.Disconnected, connection.state.value)
    }
}
