package com.github.iscle.gladendsp.ui.feature.connecting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.bluetooth.BluetoothScanner
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Owns the connection attempt for a single device. The Devices screen routes
 * here on connect, and this VM kicks off the actual [ConnectionRepository.connect]
 * call, persists "remember device" side effects on success, and the screen
 * navigates onward via [ConnectionState] observation.
 */
@HiltViewModel
class ConnectingViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val deviceRepo: DeviceRepository,
    private val bluetoothScanner: BluetoothScanner,
    private val settings: SettingsDataStore,
) : ViewModel() {

    /** Live connection state for the screen to render. */
    val connectionState: StateFlow<ConnectionState> = connectionRepo.state

    private val started = AtomicBoolean(false)

    /** Idempotent — only the first call (per VM instance) launches the connection. */
    fun start(address: String, alias: String?) {
        if (!started.compareAndSet(false, true)) return
        attempt(address, alias)
    }

    fun retry(address: String, alias: String?) {
        // Allow a fresh attempt after an Error state.
        started.set(true)
        attempt(address, alias)
    }

    fun cancel() = viewModelScope.launch { connectionRepo.disconnect() }

    private fun attempt(address: String, alias: String?) = viewModelScope.launch {
        bluetoothScanner.stop()
        connectionRepo.connect(address)
        val s = connectionRepo.state.value
        if (s is ConnectionState.Connected) {
            deviceRepo.remember(address, alias, s.device)
            settings.setLastDeviceAddress(address)
            deviceRepo.touchLastConnected(address)
        }
    }
}
