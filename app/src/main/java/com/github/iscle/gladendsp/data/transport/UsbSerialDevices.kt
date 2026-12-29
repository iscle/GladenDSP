package com.github.iscle.gladendsp.data.transport

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.github.iscle.gladendsp.data.transport.UsbSerialTransport.Companion.usbAddress
import com.hoho.android.usbserial.driver.UsbSerialProber
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Watches which USB serial adapters are plugged in. */
@Singleton
class UsbSerialDevices @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    data class Available(val address: String, val name: String)

    /** The attached adapters; listens for changes only while collected. */
    val devices: Flow<List<Available>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                trySend(scan())
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(scan())
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private fun scan(): List<Available> {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return UsbSerialProber.getDefaultProber().findAllDrivers(manager).map { driver ->
            val device = driver.device
            Available(address = device.usbAddress, name = device.productName ?: device.deviceName)
        }
    }
}
