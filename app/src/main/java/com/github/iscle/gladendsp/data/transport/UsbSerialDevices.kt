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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks attached USB serial devices reactively. Registers a system-wide
 * receiver for `ACTION_USB_DEVICE_ATTACHED` / `_DETACHED`, refreshes its list
 * on every event, and exposes the result as a [StateFlow] so observers don't
 * have to poll.
 *
 * This is intentionally independent of any Bluetooth state: it works without
 * `BLUETOOTH_CONNECT`, without Bluetooth being powered on, and without the
 * user picking anything. Auto-connect logic lives in [UsbAutoConnect].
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

    private val _devices = MutableStateFlow<List<Available>>(emptyList())
    val devices: StateFlow<List<Available>> = _devices.asStateFlow()

    init {
        // Seed with whatever's already attached at app start so consumers
        // don't need to wait for an event to learn about pre-plugged devices.
        refresh()

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                Timber.tag(TAG).d("USB intent: %s", intent.action)
                refresh()
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
    }

    /** Synchronous snapshot — same as [devices].value, for callers outside Flow-land. */
    fun list(): List<Available> = _devices.value

    /** Force a re-scan; usually you don't need to call this — the receiver does it. */
    fun refresh() {
        _devices.value = scan()
    }

    private fun scan(): List<Available> {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: run {
                Timber.tag(TAG).w("scan() — no UsbManager available")
                return emptyList()
            }
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(manager)
        if (drivers.isEmpty()) {
            Timber.tag(TAG).d("No usb-serial-compatible devices currently attached")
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
                Timber.tag(TAG).i(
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

    private companion object {
        const val TAG = "UsbSerialDevices"
    }
}
