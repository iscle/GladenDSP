package com.github.iscle.gladendsp.ui.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.domain.repository.AdapterRepository
import com.github.iscle.gladendsp.domain.repository.BluetoothStatus
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * @property saved processors used before, with whether their adapter is in sight.
 * @property others adapters that have not led to a processor yet.
 */
data class DevicesUiState(
    val saved: List<KnownDevice> = emptyList(),
    val others: List<Adapter> = emptyList(),
    val bluetooth: BluetoothStatus = BluetoothStatus.Ready,
    val isScanning: Boolean = false,
    val scanError: Problem? = null,
) {
    data class KnownDevice(val device: SavedDevice, val isPluggedIn: Boolean) {
        val isUsb: Boolean get() = device.address.startsWith("usb:")
    }
}

@HiltViewModel
class DevicesViewModel @Inject constructor(
    private val devices: DeviceRepository,
    private val adapters: AdapterRepository,
) : ViewModel() {

    private val scanError = MutableStateFlow<Problem?>(null)

    val bluetoothPermissions: Array<String> = adapters.bluetoothPermissions.toTypedArray()

    val uiState: StateFlow<DevicesUiState> = combine(
        devices.observeSavedDevices(),
        adapters.adapters,
        adapters.bluetooth,
        adapters.isScanning,
        scanError,
    ) { saved, found, bluetooth, scanning, error ->
        val known = saved.map { it.address }.toSet()
        DevicesUiState(
            saved = saved.map { device ->
                DevicesUiState.KnownDevice(
                    device,
                    isPluggedIn = found.any { it.kind == Adapter.Kind.Usb && it.address == device.address },
                )
            },
            others = found.filter { it.address !in known },
            bluetooth = bluetooth,
            isScanning = scanning,
            scanError = error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DevicesUiState())

    fun refresh() = adapters.refresh()

    fun scan() {
        scanError.value = adapters.startScan().exceptionOrNull()?.problem
    }

    fun stopScan() = adapters.stopScan()

    fun rename(address: String, name: String) {
        viewModelScope.launch { devices.rename(address, name.trim().ifEmpty { null }) }
    }

    fun forget(address: String) {
        viewModelScope.launch { devices.forget(address) }
    }

    override fun onCleared() = adapters.stopScan()
}
