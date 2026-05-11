package com.github.iscle.gladendsp.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wraps [BluetoothAdapter.startDiscovery] with a [BroadcastReceiver] that
 * collects discovered devices into a flow. Designed for the in-app "Scan for
 * devices" affordance — start scanning, watch [devices] populate, then either
 * pick one or let [stop] cancel the search.
 *
 * Discovery is unicast: the system runs it for ~12 s then fires
 * `ACTION_DISCOVERY_FINISHED`. Callers can re-invoke [start] to scan again.
 */
@Singleton
class BluetoothScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissions: BluetoothPermissions,
) {

    data class Discovered(val address: String, val name: String?, val bonded: Boolean)

    private val _devices = MutableStateFlow<List<Discovered>>(emptyList())
    val devices: StateFlow<List<Discovered>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var receiver: BroadcastReceiver? = null

    @SuppressLint("MissingPermission")
    fun start(): Result<Unit> {
        if (!permissions.hasScan()) {
            return Result.failure(SecurityException("Missing BLUETOOTH_SCAN permission"))
        }
        val adapter = adapter()
            ?: return Result.failure(IllegalStateException("Bluetooth not available"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth is off"))
        }

        _devices.value = emptyList()
        ensureReceiver()
        if (adapter.isDiscovering) adapter.cancelDiscovery()
        return if (adapter.startDiscovery()) {
            _isScanning.value = true
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Could not start discovery"))
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        adapter()?.takeIf { permissions.hasScan() }?.runCatching { cancelDiscovery() }
        _isScanning.value = false
        _devices.value = emptyList()
        unregisterReceiver()
    }

    private fun ensureReceiver() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            @SuppressLint("MissingPermission")
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = intent.bluetoothDeviceExtra() ?: return
                        if (!permissions.hasConnect()) return
                        val entry = Discovered(
                            address = device.address,
                            name = runCatching { device.name }.getOrNull(),
                            bonded = device.bondState == BluetoothDevice.BOND_BONDED,
                        )
                        _devices.update { current ->
                            if (current.any { it.address == entry.address }) current
                            else current + entry
                        }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _isScanning.value = true
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isScanning.value = false
                        unregisterReceiver()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(r, filter)
        }
        receiver = r
    }

    private fun unregisterReceiver() {
        val r = receiver ?: return
        runCatching { context.unregisterReceiver(r) }
            .onFailure { Timber.tag(TAG).d(it, "receiver was not registered") }
        receiver = null
    }

    private fun adapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @Suppress("DEPRECATION")
    private fun Intent.bluetoothDeviceExtra(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private companion object {
        const val TAG = "BluetoothScanner"
    }
}
