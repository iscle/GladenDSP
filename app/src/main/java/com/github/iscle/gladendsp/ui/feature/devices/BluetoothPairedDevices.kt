package com.github.iscle.gladendsp.ui.feature.devices

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import com.github.iscle.gladendsp.data.bluetooth.BluetoothPermissions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Read-only helper for the set of *paired* Bluetooth Classic devices on the
 * system. The Gladen / Mosconi DSPs require manual pairing first via the
 * system Bluetooth settings — once paired they show up here.
 */
class BluetoothPairedDevices @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissions: BluetoothPermissions,
) {

    data class PairedDevice(val address: String, val name: String?)

    @SuppressLint("MissingPermission")
    fun list(): List<PairedDevice> {
        if (!permissions.hasConnect()) return emptyList()
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: return emptyList()
        val adapter = manager.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return try {
            adapter.bondedDevices.map { device ->
                PairedDevice(address = device.address, name = device.name)
            }
        } catch (e: SecurityException) {
            emptyList()
        }
    }
}
