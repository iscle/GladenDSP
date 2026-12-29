package com.github.iscle.gladendsp.testing

import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.domain.repository.AdapterRepository
import com.github.iscle.gladendsp.domain.repository.BluetoothStatus
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAdapterRepository : AdapterRepository {
    override val adapters = MutableStateFlow(emptyList<Adapter>())
    override val bluetooth = MutableStateFlow(BluetoothStatus.Ready)
    override val isScanning = MutableStateFlow(false)
    override val bluetoothPermissions = listOf("a.permission")
    var scanResult: Result<Unit> = Result.success(Unit)
    var refreshes = 0
        private set

    override fun refresh() {
        refreshes++
    }

    override fun startScan(): Result<Unit> = scanResult.onSuccess { isScanning.value = true }

    override fun stopScan() {
        isScanning.value = false
    }
}
