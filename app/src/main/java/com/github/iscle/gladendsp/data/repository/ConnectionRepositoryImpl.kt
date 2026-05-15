package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.protocol.DataExchanger
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.transport.BluetoothSppTransport
import com.github.iscle.gladendsp.data.transport.UsbSerialTransport
import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionRepositoryImpl @Inject constructor(
    private val bluetoothTransport: BluetoothSppTransport,
    private val usbTransport: UsbSerialTransport,
    @ApplicationScope private val appScope: CoroutineScope,
    private val deviceRepo: DeviceRepository,
) : ConnectionRepository {

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _activePreset = MutableStateFlow(PresetSlot.Preset1)
    override val activePreset: StateFlow<PresetSlot> = _activePreset.asStateFlow()

    private val _events = MutableSharedFlow<ConnectionEvent>(extraBufferCapacity = 4)
    override val events: SharedFlow<ConnectionEvent> = _events.asSharedFlow()

    private val connectionMutex = Mutex()

    init {
        // Surface transport-level "the remote went away" failures as a single
        // Lost event + a flip to Disconnected. We deliberately don't grab the
        // mutex here — the transport already nulled its own socket, and a
        // user-initiated disconnect path would have set state to Disconnected
        // before the read loop's finally ran.
        appScope.launch {
            merge(
                bluetoothTransport.unexpectedDisconnects,
                usbTransport.unexpectedDisconnects,
            ).collect { reason ->
                if (_state.value is ConnectionState.Connected ||
                    _state.value is ConnectionState.Handshaking ||
                    _state.value is ConnectionState.Connecting
                ) {
                    Timber.w("Transport went away: %s", reason)
                    deviceInfo = null
                    _state.value = ConnectionState.Disconnected
                    _events.tryEmit(ConnectionEvent.Lost(reason))
                }
            }
        }
    }

    /**
     * Routing knob — flips based on the address scheme passed to [connect].
     * The [DataExchanger] sees a merged incoming flow that's deliberately
     * tolerant of either side being silent; the active transport is the only
     * one whose `send` is invoked.
     */
    private enum class TransportKind { Bluetooth, Usb }
    @Volatile
    private var activeKind: TransportKind = TransportKind.Bluetooth

    private var deviceInfo: DeviceInfo? = null
    private val dataExchanger: DataExchanger = DataExchanger(
        incoming = merge(bluetoothTransport.incoming, usbTransport.incoming),
        sendFrame = ::sendActive,
        scope = appScope,
        firmwareVersion = { deviceInfo?.firmwareVersion ?: 1.0 },
        sampleRateHz = { deviceInfo?.sampleRateHz ?: 48_000 },
    )

    /** Lifted out so feature repos can drive operations through the same exchanger. */
    fun exchanger(): DataExchanger = dataExchanger

    private suspend fun sendActive(frame: Frame): Result<Unit> = when (activeKind) {
        TransportKind.Bluetooth -> bluetoothTransport.send(frame)
        TransportKind.Usb -> usbTransport.send(frame)
    }

    private fun pickTransportFor(address: String): TransportKind =
        if (address.startsWith(UsbSerialTransport.USB_ADDRESS_PREFIX)) {
            TransportKind.Usb
        } else {
            TransportKind.Bluetooth
        }

    private suspend fun openActive(address: String): Result<Unit> = when (activeKind) {
        TransportKind.Bluetooth -> bluetoothTransport.connect(address)
        TransportKind.Usb -> usbTransport.connect(address)
    }

    private suspend fun closeActive() {
        when (activeKind) {
            TransportKind.Bluetooth -> bluetoothTransport.disconnect()
            TransportKind.Usb -> usbTransport.disconnect()
        }
    }

    private fun unrecognizedRxFromActive(): Int = when (activeKind) {
        TransportKind.Bluetooth -> bluetoothTransport.unrecognizedRxSinceLastTx
        TransportKind.Usb -> usbTransport.unrecognizedRxSinceLastTx
    }

    override suspend fun connect(address: String): Unit = connectionMutex.withLock {
        if (_state.value is ConnectionState.Connected || _state.value is ConnectionState.Handshaking) {
            disconnectInternal()
        }
        activeKind = pickTransportFor(address)
        _state.value = ConnectionState.Connecting(address)
        Timber.i("Connecting via %s to %s", activeKind, address)
        val openResult = openActive(address)
        if (openResult.isFailure) {
            val cause = openResult.exceptionOrNull()
            Timber.e(cause, "transport.connect failed")
            val label = when (activeKind) {
                TransportKind.Bluetooth -> "Bluetooth"
                TransportKind.Usb -> "USB"
            }
            _state.value = ConnectionState.Error("Could not open $label: ${cause?.message}")
            return@withLock
        }

        _state.value = ConnectionState.Handshaking(address)
        val found = handshakeAnyModel()
        if (found != null) {
            deviceInfo = found
            _state.value = ConnectionState.Connected(address, found)
            Timber.i("Connected: %s firmware=%s", found.model.key, found.firmwareVersion)
            // Sync direction (download / keep / reset) is now an explicit user
            // choice on the SyncOnConnect screen — no implicit replay here.
        } else {
            val gotBytes = unrecognizedRxFromActive() > 0
            val message = if (gotBytes) {
                "Connected, but the device is sending bytes that don't match the " +
                    "Gladen protocol. The DSP may be powered off or talking on a " +
                    "different baud rate."
            } else {
                "No supported DSP responded on this device. The DSP may be powered off."
            }
            Timber.w(
                "Handshake exhausted — unrecognized RX bytes since last TX = %d",
                unrecognizedRxFromActive(),
            )
            closeActive()
            _state.value = ConnectionState.Error(message)
        }
    }

    override suspend fun disconnect() = connectionMutex.withLock { disconnectInternal() }

    override suspend fun enterOfflineMode(model: DspModel): Unit = connectionMutex.withLock {
        // Make sure we drop any real session before switching contexts.
        if (_state.value is ConnectionState.Connected ||
            _state.value is ConnectionState.Handshaking ||
            _state.value is ConnectionState.Connecting
        ) {
            closeActive()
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
        Timber.i("Entered offline editing for model %s", model.key)
    }

    private suspend fun disconnectInternal() {
        closeActive()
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
            Timber.d("handshake probe: %s (identTx='%s')", candidate.key, candidate.identTx)
            val result = runCatching { dataExchanger.identify(candidate) }
                .getOrElse { error ->
                    // Don't let a malformed-payload exception kill the whole probe loop.
                    Timber.w(error, "identify(%s) threw — skipping", candidate.key)
                    Result.failure(error)
                }
            if (result.isSuccess) {
                Timber.i("handshake matched %s", candidate.key)
                return result.getOrNull()
            }
        }
        Timber.w("handshake: no model responded")
        return null
    }

    private companion object
}
