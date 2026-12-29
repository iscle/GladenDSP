package com.github.iscle.gladendsp.ui.feature.devices

import com.github.iscle.gladendsp.data.repository.FakeDeviceRepository
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.testing.FakeAdapterRepository
import com.github.iscle.gladendsp.testing.ViewModelRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DevicesViewModelTest {

    @get:Rule val rule = ViewModelRule()

    private val devices = FakeDeviceRepository()
    private val adapters = FakeAdapterRepository()
    private val viewModel = DevicesViewModel(devices, adapters)
    private val state get() = viewModel.uiState.value

    @Before fun show() {
        with(rule) { viewModel.shown { it.uiState } }
    }

    @Test fun `a known processor is not listed again as an adapter`() {
        devices.devices.value = listOf(SavedDevice("usb:1", "Car", DspModel.Mode6to8, 0))
        adapters.adapters.value = listOf(
            Adapter("usb:1", "FT232", Adapter.Kind.Usb),
            Adapter("AA:BB", "HC-05", Adapter.Kind.Paired),
        )
        assertTrue(state.saved.single().isPluggedIn)
        assertEquals(listOf("AA:BB"), state.others.map { it.address })
    }

    @Test fun `a scan that cannot start says why, until one does`() {
        adapters.scanResult = Result.failure(ProblemException(Problem.BluetoothOff))
        viewModel.scan()
        assertEquals(Problem.BluetoothOff, state.scanError)
        adapters.scanResult = Result.success(Unit)
        viewModel.scan()
        assertNull(state.scanError)
        assertTrue(state.isScanning)
    }

    @Test fun `clearing the name goes back to the model's`() {
        devices.devices.value = listOf(SavedDevice("usb:1", "Car", DspModel.Mode6to8, 0))
        viewModel.rename("usb:1", "  ")
        assertNull(state.saved.single().device.alias)
        viewModel.forget("usb:1")
        assertTrue(state.saved.isEmpty())
    }
}
