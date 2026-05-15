package com.github.iscle.gladendsp.ui.feature.devices

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import com.github.iscle.gladendsp.data.bluetooth.BluetoothPermissions
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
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
        if (!permissions.hasConnect()) {
            Timber.d("list() skipped — missing BLUETOOTH_CONNECT")
            return emptyList()
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: run {
                Timber.w("list() skipped — no BluetoothManager available")
                return emptyList()
            }
        val adapter = manager.adapter ?: run {
            Timber.w("list() skipped — no Bluetooth adapter")
            return emptyList()
        }
        if (!adapter.isEnabled) {
            Timber.d("list() skipped — adapter is off")
            return emptyList()
        }
        return try {
            val paired = adapter.bondedDevices.map { device ->
                PairedDevice(address = device.address, name = device.name)
            }
            Timber.i("Paired/bonded devices: %d", paired.size)
            paired.forEach { Timber.d("  • %s (%s)", it.address, it.name ?: "no name") }
            paired
        } catch (e: SecurityException) {
            Timber.w(e, "bondedDevices threw — permission revoked?")
            emptyList()
        }
    }
}
