package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.protocol.DataExchanger
import com.github.iscle.gladendsp.data.transport.SerialTransport
import com.github.iscle.gladendsp.data.transport.UsbSerialTransport
import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.di.Bluetooth
import com.github.iscle.gladendsp.di.Usb
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.offlineAddress
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@Singleton
class ConnectionRepositoryImpl @Inject constructor(
    @param:Bluetooth private val bluetooth: SerialTransport,
    @param:Usb private val usb: SerialTransport,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val devices: DeviceRepository,
    time: TimeSource,
) : ConnectionRepository {

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ConnectionEvent>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<ConnectionEvent> = _events.asSharedFlow()

    @Volatile
    private var transport = bluetooth

    @Volatile
    private var device: DeviceInfo? = null

    /** The PIN stored on the device, null when it is unprotected. */
    @Volatile
    var pin: String? = null
        private set

    val exchanger = DataExchanger(
        incoming = merge(bluetooth.incoming, usb.incoming),
        send = { transport.send(it) },
        scope = scope,
        firmwareVersion = { device?.firmwareVersion ?: 0.0 },
        sampleRateHz = { device?.sampleRateHz ?: 48_000 },
        time = time,
    )

    private val lifecycle = Mutex()
    private var opening: Job? = null

    init {
        scope.launch {
            merge(bluetooth.unexpectedDisconnects, usb.unexpectedDisconnects).collect(::onLost)
        }
        scope.launch {
            state.map { it is ConnectionState.Connected || it is ConnectionState.Locked }
                .distinctUntilChanged()
                .collectLatest { if (it) keepAlive() }
        }
    }

    override suspend fun connect(address: String, alias: String?) {
        val job = lifecycle.withLock {
            close()
            transport = if (address.startsWith(UsbSerialTransport.USB_ADDRESS_PREFIX)) usb else bluetooth
            _state.value = ConnectionState.Connecting(address)
            scope.launch { open(address, alias) }.also { opening = it }
        }
        job.join()
    }

    private suspend fun open(address: String, alias: String?) {
        transport.connect(address).onFailure {
            _state.value = ConnectionState.Error("Could not connect: ${it.message}.")
            return
        }
        _state.value = ConnectionState.Handshaking(address)
        val found = identify(address).getOrElse {
            transport.disconnect()
            _state.value = ConnectionState.Error(it.message.orEmpty())
            return
        }
        device = found
        exchanger.readPin(found.activePreset)
            .onSuccess { pin = it }
            .onFailure {
                transport.disconnect()
                _state.value = ConnectionState.Error("The DSP stopped answering. Try again.")
                return
            }
        devices.remember(address, alias, found)
        Timber.i("Connected: %s", found)
        _state.value =
            if (pin == null) ConnectionState.Connected(address, found) else ConnectionState.Locked(address, found)
    }

    /**
     * There is no "who are you" request: the host names a model and the matching
     * device confirms. The model seen last time goes first, and everyone gets a
     * second chance because the first bytes after opening a link can get lost.
     */
    private suspend fun identify(address: String): Result<DeviceInfo> {
        val lastSeen = devices.observeSavedDevices().first().firstOrNull { it.address == address }?.model
        val candidates = (listOfNotNull(lastSeen) + DspModel.entries).distinctBy { it.identTx }
        var heardSomething = false
        repeat(HANDSHAKE_ROUNDS) {
            candidates.forEach { model ->
                exchanger.identify(model, attempts = 1).onSuccess { return Result.success(it) }
                heardSomething = heardSomething || exchanger.receivedNoise
            }
        }
        return Result.failure(IOException(if (heardSomething) UNKNOWN_LANGUAGE else NO_ANSWER))
    }

    override suspend fun disconnect() = lifecycle.withLock { close() }

    override suspend fun enterOfflineMode(model: DspModel) = lifecycle.withLock {
        close()
        devices.remember(
            address = model.offlineAddress,
            alias = null,
            info = DeviceInfo(model, firmwareVersion = 0.0, sampleRateHz = 48_000),
        )
        _state.value = ConnectionState.OfflineEditing(model)
    }

    private suspend fun close() {
        opening?.cancel()
        transport.disconnect()
        opening?.join()
        opening = null
        device = null
        pin = null
        _state.value = ConnectionState.Disconnected
    }

    override suspend fun unlock(pin: String): Boolean = lifecycle.withLock {
        val locked = _state.value as? ConnectionState.Locked
        if (locked == null || pin != this.pin) return@withLock false
        _state.value = ConnectionState.Connected(locked.address, locked.device, hasPin = true)
        true
    }

    override suspend fun setPin(pin: String?): Result<Unit> = lifecycle.withLock {
        val connected = _state.value as? ConnectionState.Connected
            ?: return@withLock Result.failure(IOException("The DSP is not connected"))
        onEveryPreset { exchanger.writePin(it, pin) }.onSuccess {
            this.pin = pin
            _state.value = connected.copy(hasPin = pin != null)
        }
    }

    override suspend fun resetRemoteLevels(): Result<Unit> = onEveryPreset(exchanger::writeFactoryDefaults)

    private suspend fun onEveryPreset(write: suspend (PresetSlot) -> Result<Unit>): Result<Unit> {
        PresetSlot.entries.forEach { slot -> write(slot).onFailure { return Result.failure(it) } }
        return Result.success(Unit)
    }

    /**
     * Checks that the device is still there and ends the session if it is not.
     * A serial bridge keeps its own link up when the DSP behind it loses power,
     * so silence is the only sign.
     */
    suspend fun verifyAlive() {
        val model = device?.model ?: return
        if (exchanger.identify(model).isFailure) onLost("the DSP stopped answering")
    }

    private suspend fun keepAlive() {
        while (true) {
            delay(KEEP_ALIVE_CHECK)
            if (exchanger.silence() > IDLE_BEFORE_CHECK) verifyAlive()
        }
    }

    private fun onLost(reason: String) {
        // Its own coroutine, because closing the link may cancel the caller.
        scope.launch {
            lifecycle.withLock {
                if (_state.value is ConnectionState.Disconnected || _state.value is ConnectionState.Error) return@withLock
                Timber.w("Connection lost: %s", reason)
                close()
                _events.emit(ConnectionEvent.Lost(reason))
            }
        }
    }

    private companion object {
        const val HANDSHAKE_ROUNDS = 2
        val KEEP_ALIVE_CHECK = 5.seconds
        val IDLE_BEFORE_CHECK = 20.seconds
        const val NO_ANSWER =
            "The adapter is connected, but no DSP answered. Check that the processor is switched on."
        const val UNKNOWN_LANGUAGE =
            "Something answered, but not like a Gladen or Mosconi DSP. Check that this is the right adapter."
    }
}
