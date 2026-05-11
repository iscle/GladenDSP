package com.github.iscle.gladendsp.data.transport

import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watches for attached USB serial devices and connects to one automatically
 * whenever the app has no active session. The intent is that plugging a DSP
 * into the phone via an OTG cable Just Works — no Bluetooth, no manual
 * selection, no extra screen tap beyond the system USB-permission dialog.
 *
 * Triggering rules:
 *   - A USB device is present in [UsbSerialDevices.devices], AND
 *   - the [ConnectionRepository] is in [ConnectionState.Disconnected].
 *
 * We do NOT auto-connect when the user is already connected (BT or USB),
 * handshaking, in offline-editing, or in an error state — those are deliberate
 * user contexts we don't want to override.
 *
 * Re-runs are debounced by the (devices, state) pair so plugging the same
 * device in once results in exactly one connect attempt.
 */
@Singleton
class UsbAutoConnect @Inject constructor(
    private val usbDevices: UsbSerialDevices,
    private val connectionRepo: ConnectionRepository,
    private val deviceRepo: DeviceRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) {

    /** Start observing. Called once from `GladenDspApp.onCreate()`. */
    fun start() {
        appScope.launch {
            combine(
                usbDevices.devices,
                connectionRepo.state,
            ) { devices, state -> devices.firstOrNull()?.address to state }
                .distinctUntilChanged()
                .collect { (address, state) ->
                    if (address == null) return@collect
                    if (state !is ConnectionState.Disconnected) return@collect
                    Timber.tag(TAG).i("Auto-connecting to USB device %s", address)
                    runCatching { connectionRepo.connect(address) }
                        .onFailure { Timber.tag(TAG).w(it, "Auto-connect threw") }

                    // Remember the device so it shows up in saved-devices lists.
                    val current = connectionRepo.state.first { it !is ConnectionState.Connecting && it !is ConnectionState.Handshaking }
                    if (current is ConnectionState.Connected) {
                        val displayName = usbDevices.list()
                            .firstOrNull { it.address == address }?.displayName
                        deviceRepo.remember(address, displayName, current.device)
                    }
                }
        }
    }

    private companion object {
        const val TAG = "UsbAutoConnect"
    }
}
