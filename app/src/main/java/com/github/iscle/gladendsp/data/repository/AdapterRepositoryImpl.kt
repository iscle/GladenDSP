package com.github.iscle.gladendsp.data.repository

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import com.github.iscle.gladendsp.data.bluetooth.BluetoothPermissions
import com.github.iscle.gladendsp.data.bluetooth.BluetoothScanner
import com.github.iscle.gladendsp.data.transport.UsbSerialDevices
import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.domain.repository.AdapterRepository
import com.github.iscle.gladendsp.domain.repository.BluetoothStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdapterRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val permissions: BluetoothPermissions,
    private val scanner: BluetoothScanner,
    usb: UsbSerialDevices,
) : AdapterRepository {

    /** Neither permissions nor the pairing list can be observed, so callers ask for a new look. */
    private val refreshes = MutableStateFlow(0)

    override val bluetoothPermissions: List<String> = permissions.required.toList()

    override val isScanning: Flow<Boolean> = scanner.isScanning

    override val bluetooth: Flow<BluetoothStatus> = refreshes.map { status() }

    override val adapters: Flow<List<Adapter>> =
        combine(usb.devices, scanner.devices, refreshes) { attached, nearby, _ ->
            val paired = paired()
            attached.map { Adapter(it.address, it.name, Adapter.Kind.Usb) } +
                paired +
                nearby.filter { found -> paired.none { it.address == found.address } }
                    .map { Adapter(it.address, it.name, Adapter.Kind.Nearby) }
        }

    override fun refresh() = refreshes.update { it + 1 }

    override fun startScan(): Result<Unit> = scanner.start()

    override fun stopScan() = scanner.stop()

    private fun bluetoothAdapter() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private fun status(): BluetoothStatus {
        val adapter = bluetoothAdapter()
        return when {
            adapter == null -> BluetoothStatus.Unavailable
            !permissions.hasAll() -> BluetoothStatus.PermissionNeeded
            !adapter.isEnabled -> BluetoothStatus.Off
            else -> BluetoothStatus.Ready
        }
    }

    @SuppressLint("MissingPermission")
    private fun paired(): List<Adapter> {
        if (!permissions.hasConnect()) return emptyList()
        val adapter = bluetoothAdapter()?.takeIf { it.isEnabled } ?: return emptyList()
        return adapter.bondedDevices.map { Adapter(it.address, it.name, Adapter.Kind.Paired) }.sortedBy { it.name }
    }
}
