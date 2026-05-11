package com.github.iscle.gladendsp.ui.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.bluetooth.BluetoothPermissions
import com.github.iscle.gladendsp.data.bluetooth.BluetoothScanner
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
import com.github.iscle.gladendsp.data.transport.UsbSerialDevices
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DevicesUiState(
    val saved: List<SavedDevice> = emptyList(),
    val paired: List<BluetoothPairedDevices.PairedDevice> = emptyList(),
    val discovered: List<BluetoothScanner.Discovered> = emptyList(),
    val usbDevices: List<UsbSerialDevices.Available> = emptyList(),
    val hasBtPermission: Boolean = false,
    val isScanning: Boolean = false,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val isConnecting: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class DevicesViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val deviceRepo: DeviceRepository,
    private val bluetoothPaired: BluetoothPairedDevices,
    private val bluetoothPermissions: BluetoothPermissions,
    private val bluetoothScanner: BluetoothScanner,
    private val usbDevices: UsbSerialDevices,
    private val settings: SettingsDataStore,
) : ViewModel() {

    private val transient = MutableStateFlow(DevicesUiState())

    /** Bumped whenever the screen comes back into focus so the permission/paired checks re-run. */
    private val permissionTick = MutableStateFlow(0)

    val uiState: StateFlow<DevicesUiState> = combine(
        deviceRepo.observeSavedDevices(),
        connectionRepo.state,
        bluetoothScanner.devices,
        bluetoothScanner.isScanning,
        usbDevices.devices,
        combine(transient, permissionTick) { t, _ -> t },
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val saved = values[0] as List<SavedDevice>
        @Suppress("UNCHECKED_CAST")
        val conn = values[1] as ConnectionState
        @Suppress("UNCHECKED_CAST")
        val discovered = values[2] as List<BluetoothScanner.Discovered>
        val scanning = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val usb = values[4] as List<com.github.iscle.gladendsp.data.transport.UsbSerialDevices.Available>
        val t = values[5] as DevicesUiState

        val hasPermission = bluetoothPermissions.hasConnect()
        t.copy(
            saved = saved,
            connection = conn,
            // Paired-Bluetooth requires BLUETOOTH_CONNECT to read; USB does not.
            paired = if (hasPermission) bluetoothPaired.list() else emptyList(),
            discovered = discovered,
            isScanning = scanning,
            hasBtPermission = hasPermission,
            usbDevices = usb,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DevicesUiState())

    val requiredPermissions: Array<String> = bluetoothPermissions.required

    /** Call from the UI on resume / after a permission grant so derived state refreshes. */
    fun refreshPermissions() = permissionTick.update { it + 1 }

    fun startScan() {
        if (!bluetoothPermissions.hasScan()) return
        val result = bluetoothScanner.start()
        result.onFailure { e ->
            transient.update { it.copy(errorMessage = e.message ?: "Could not start scan") }
        }
    }

    fun stopScan() = bluetoothScanner.stop()

    fun connect(address: String, alias: String?) = viewModelScope.launch {
        bluetoothScanner.stop()
        transient.update { it.copy(isConnecting = true, errorMessage = null) }
        connectionRepo.connect(address)
        val state = connectionRepo.state.value
        if (state is ConnectionState.Connected) {
            deviceRepo.remember(address, alias, state.device)
            settings.setLastDeviceAddress(address)
            deviceRepo.touchLastConnected(address)
        }
        val message = when (state) {
            is ConnectionState.Connected -> null
            is ConnectionState.Error -> state.message
            else -> "Could not connect"
        }
        transient.update { it.copy(isConnecting = false, errorMessage = message) }
    }

    fun disconnect() = viewModelScope.launch { connectionRepo.disconnect() }

    fun forget(address: String) = viewModelScope.launch {
        deviceRepo.forget(address)
        if (settings.snapshot.first().lastDeviceAddress == address) {
            settings.setLastDeviceAddress(null)
        }
    }

    fun rename(address: String, newAlias: String?) = viewModelScope.launch {
        deviceRepo.rename(address, newAlias?.takeIf { it.isNotBlank() })
    }

    fun dismissError() = transient.update { it.copy(errorMessage = null) }

    override fun onCleared() {
        bluetoothScanner.stop()
        super.onCleared()
    }
}
