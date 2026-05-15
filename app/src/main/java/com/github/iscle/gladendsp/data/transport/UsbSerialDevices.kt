package com.github.iscle.gladendsp.data.transport

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialProber
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks attached USB serial devices reactively. Exposes a cold [Flow] that
 * registers a [BroadcastReceiver] for `ACTION_USB_DEVICE_ATTACHED` /
 * `_DETACHED` only while there are active collectors, and unregisters it
 * when collection stops.
 *
 * This is intentionally independent of any Bluetooth state: it works without
 * `BLUETOOTH_CONNECT`, without Bluetooth being powered on, and without the
 * user picking anything. The devices list shows USB serial devices alongside
 * Bluetooth devices so the user can manually choose which to connect to.
 */
@Singleton
class UsbSerialDevices @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    data class Available(
        val device: UsbDevice,
        val driver: UsbSerialDriver,
        val address: String,
        val displayName: String,
        val vendorId: Int,
        val productId: Int,
        val hasPermission: Boolean,
    )

    /**
     * Cold flow that emits the current list of attached USB serial devices.
     * The BroadcastReceiver is registered when collection starts and
     * unregistered when collection stops — no resources held while idle.
     */
    val devices: Flow<List<Available>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                Timber.d("USB intent: %s", intent.action)
                trySend(scan())
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        Timber.d("USB receiver registered")

        // Emit the initial scan immediately so collectors see pre-plugged devices.
        trySend(scan())

        awaitClose {
            context.unregisterReceiver(receiver)
            Timber.d("USB receiver unregistered")
        }
    }

    private fun scan(): List<Available> {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: run {
                Timber.w("scan() — no UsbManager available")
                return emptyList()
            }
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(manager)
        if (drivers.isEmpty()) {
            Timber.d("No usb-serial-compatible devices currently attached")
            return emptyList()
        }
        return drivers.map { driver ->
            val device = driver.device
            val name = device.productName ?: device.deviceName
            Available(
                device = device,
                driver = driver,
                address = "usb:%04x:%04x".format(device.vendorId, device.productId),
                displayName = name,
                vendorId = device.vendorId,
                productId = device.productId,
                hasPermission = manager.hasPermission(device),
            ).also {
                Timber.i(
                    "USB serial: %s vid=0x%04x pid=0x%04x driver=%s permission=%s",
                    it.displayName,
                    it.vendorId,
                    it.productId,
                    driver.javaClass.simpleName,
                    it.hasPermission,
                )
            }
        }
    }
}
