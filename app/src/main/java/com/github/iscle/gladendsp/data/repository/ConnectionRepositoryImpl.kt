package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.protocol.DataExchanger
import com.github.iscle.gladendsp.data.transport.BluetoothSppTransport
import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionRepositoryImpl @Inject constructor(
    private val transport: BluetoothSppTransport,
    @ApplicationScope private val appScope: CoroutineScope,
    private val syncDirtyPresets: Lazy<com.github.iscle.gladendsp.domain.usecase.SyncDirtyPresetsUseCase>,
    private val deviceRepo: DeviceRepository,
) : ConnectionRepository {

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _activePreset = MutableStateFlow(PresetSlot.Preset1)
    override val activePreset: StateFlow<PresetSlot> = _activePreset.asStateFlow()

    private val connectionMutex = Mutex()

    private var deviceInfo: DeviceInfo? = null
    private val dataExchanger: DataExchanger = DataExchanger(
        incoming = transport.incoming,
        sendFrame = transport::send,
        scope = appScope,
        firmwareVersion = { deviceInfo?.firmwareVersion ?: 1.0 },
        sampleRateHz = { deviceInfo?.sampleRateHz ?: 48_000 },
    )

    /** Lifted out so feature repos can drive operations through the same exchanger. */
    fun exchanger(): DataExchanger = dataExchanger

    override suspend fun connect(address: String): Unit = connectionMutex.withLock {
        if (_state.value is ConnectionState.Connected || _state.value is ConnectionState.Handshaking) {
            disconnectInternal()
        }
        _state.value = ConnectionState.Connecting(address)
        val openResult = transport.connect(address)
        if (openResult.isFailure) {
            val cause = openResult.exceptionOrNull()
            Timber.tag(TAG).e(cause, "transport.connect failed")
            _state.value = ConnectionState.Error("Could not open Bluetooth: ${cause?.message}")
            return@withLock
        }

        _state.value = ConnectionState.Handshaking(address)
        val found = handshakeAnyModel()
        if (found != null) {
            deviceInfo = found
            _state.value = ConnectionState.Connected(address, found)
            Timber.tag(TAG).i("Connected: %s firmware=%s", found.model.key, found.firmwareVersion)

            appScope.launch {
                runCatching { syncDirtyPresets.get().invoke(address) }
                    .onFailure { Timber.tag(TAG).w(it, "sync replay failed") }
            }
        } else {
            transport.disconnect()
            _state.value = ConnectionState.Error("No supported DSP responded on this device")
        }
    }

    override suspend fun disconnect() = connectionMutex.withLock { disconnectInternal() }

    override suspend fun enterOfflineMode(model: DspModel): Unit = connectionMutex.withLock {
        // Make sure we drop any real BT session before switching contexts.
        if (_state.value is ConnectionState.Connected ||
            _state.value is ConnectionState.Handshaking ||
            _state.value is ConnectionState.Connecting
        ) {
            transport.disconnect()
            deviceInfo = null
        }
        val offlineState = ConnectionState.OfflineEditing(model)
        // Preset rows reference DeviceEntity via FK, so the synthetic offline
        // address needs a backing row before any save can succeed.
        offlineState.editorAddress?.let { address ->
            deviceRepo.remember(
                address = address,
                alias = null,
                info = DeviceInfo(
                    model = model,
                    firmwareVersion = 0.0,
                    sampleRateHz = 48_000,
                    is8VVersion = model.capabilities.is8V,
                    guid = null,
                ),
            )
        }
        _state.value = offlineState
        Timber.tag(TAG).i("Entered offline editing for model %s", model.key)
    }

    private suspend fun disconnectInternal() {
        transport.disconnect()
        deviceInfo = null
        _state.value = ConnectionState.Disconnected
    }

    override suspend fun setActivePreset(preset: PresetSlot): Result<PresetSlot> {
        // Offline / disconnected sessions still let users switch the active preset
        // locally — only commit to the device if we have a real BT session.
        if (_state.value !is ConnectionState.Connected) {
            _activePreset.value = preset
            return Result.success(preset)
        }
        val result = dataExchanger.changePreset(preset)
        result.onSuccess { _activePreset.value = it }
        return result
    }

    private suspend fun handshakeAnyModel(): DeviceInfo? {
        for (candidate in DspModel.ALL) {
            val result = dataExchanger.identify(candidate)
            if (result.isSuccess) return result.getOrNull()
        }
        return null
    }

    private companion object {
        const val TAG = "ConnectionRepo"
    }
}
