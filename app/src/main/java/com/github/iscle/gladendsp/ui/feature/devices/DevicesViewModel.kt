package com.github.iscle.gladendsp.ui.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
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
    val hasBtPermission: Boolean = false,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val isConnecting: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class DevicesViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val deviceRepo: DeviceRepository,
    private val bluetoothPaired: BluetoothPairedDevices,
    private val settings: SettingsDataStore,
) : ViewModel() {

    private val transient = MutableStateFlow(DevicesUiState())

    val uiState: StateFlow<DevicesUiState> = combine(
        deviceRepo.observeSavedDevices(),
        connectionRepo.state,
        transient,
    ) { saved, conn, t ->
        t.copy(
            saved = saved,
            connection = conn,
            paired = if (bluetoothPaired.hasConnectPermission()) bluetoothPaired.list() else emptyList(),
            hasBtPermission = bluetoothPaired.hasConnectPermission(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DevicesUiState())

    /** Re-runs the paired-device scan via the combine above. */
    fun refreshPaired() = transient.update { it.copy() }

    fun connect(address: String, alias: String?) = viewModelScope.launch {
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
}
