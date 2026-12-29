package com.github.iscle.gladendsp.domain.repository

import kotlinx.coroutines.flow.Flow

/** The serial adapters a processor could be behind. */
interface AdapterRepository {
    val adapters: Flow<List<Adapter>>
    val bluetooth: Flow<BluetoothStatus>
    val isScanning: Flow<Boolean>

    /** Runtime permissions Bluetooth needs on this version of Android. */
    val bluetoothPermissions: List<String>

    /** Looks again after the user may have changed something in the system settings. */
    fun refresh()

    fun startScan(): Result<Unit>
    fun stopScan()
}

data class Adapter(val address: String, val name: String?, val kind: Kind) {
    enum class Kind { Usb, Paired, Nearby }
}

enum class BluetoothStatus { Unavailable, PermissionNeeded, Off, Ready }
