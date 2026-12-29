package com.github.iscle.gladendsp.testing

import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeConnectionRepository(state: ConnectionState = ConnectionState.Disconnected) : ConnectionRepository {
    override val state = MutableStateFlow(state)
    override val events = MutableSharedFlow<ConnectionEvent>()

    val connects = mutableListOf<Pair<String, String?>>()
    val unlocks = mutableListOf<String>()
    var pin: String? = null
    var remoteResets = 0
        private set
    var outcome = Result.success(Unit)

    override suspend fun connect(address: String, alias: String?) {
        connects += address to alias
        state.value = ConnectionState.Connecting(address)
    }

    override suspend fun disconnect() {
        state.value = ConnectionState.Disconnected
    }

    override suspend fun enterOfflineMode(model: DspModel) {
        state.value = ConnectionState.OfflineEditing(model)
    }

    override suspend fun unlock(pin: String): Boolean {
        unlocks += pin
        return pin == this.pin
    }

    override suspend fun setPin(pin: String?): Result<Unit> = outcome.onSuccess { this.pin = pin }

    override suspend fun resetRemoteLevels(): Result<Unit> = outcome.onSuccess { remoteResets++ }
}

val testDevice = DeviceInfo(DspModel.Mode6to8, firmwareVersion = 2.0, sampleRateHz = 48_000)
