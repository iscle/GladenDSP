package com.github.iscle.gladendsp.ui.feature.devices

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Read-only helper for the set of *paired* Bluetooth Classic devices on the
 * system. The Gladen / Mosconi DSPs require manual pairing first via the
 * system Bluetooth settings — once paired they show up here.
 */
class BluetoothPairedDevices @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    data class PairedDevice(val address: String, val name: String?)

    @SuppressLint("MissingPermission")
    fun list(): List<PairedDevice> {
        if (!hasConnectPermission()) return emptyList()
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

    fun hasConnectPermission(): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
