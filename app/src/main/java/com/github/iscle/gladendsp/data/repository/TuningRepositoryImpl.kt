package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.protocol.PresetTransfer
import com.github.iscle.gladendsp.data.protocol.planWrites
import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.offlineAddress
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.domain.repository.PhoneCopies
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.domain.repository.SyncStatus
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.repository.TuningSession
import com.github.iscle.gladendsp.domain.repository.TuningSource
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Keeps three copies of the tuning in step: what the user sees ([session]), what
 * the device has confirmed ([onDevice]) and what is stored on the phone.
 *
 * Edits only touch the session. A worker then writes the difference between the
 * session and [onDevice], one request at a time, and compares again after each
 * one. Values a slider passed through while a request was under way are skipped.
 */
@Singleton
class TuningRepositoryImpl @Inject constructor(
    private val connection: ConnectionRepositoryImpl,
    private val storage: PresetRepository,
    @ApplicationScope scope: CoroutineScope,
) : TuningRepository {

    private val _session = MutableStateFlow<TuningSession?>(null)
    override val session: StateFlow<TuningSession?> = _session.asStateFlow()

    private val transfer = PresetTransfer(connection.exchanger)

    /** Guards the device conversation and [onDevice]. */
    private val deviceLock = Mutex()
    @Volatile
    private var onDevice: List<Preset> = emptyList()

    private val storageLock = Mutex()
    private var stored: List<Stored> = emptyList()

    /** Where the open session is stored; also tells sessions apart. */
    @Volatile
    private var address: String? = null

    private val pushRequests = Channel<Unit>(Channel.CONFLATED)
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            connection.state.collect { state ->
                when (state) {
                    is ConnectionState.OfflineEditing -> openOffline(state.model)
                    is ConnectionState.Connected -> if (address != state.address) closeSession()
                    else -> closeSession()
                }
            }
        }
        scope.launch {
            for (request in pushRequests) deviceLock.withLock { push() }
        }
        scope.launch {
            for (request in saveRequests) {
                delay(SAVE_DELAY_MS)
                save()
            }
        }
    }

    // region Editing

    override fun edit(transform: (Preset) -> Preset) = change { session ->
        val slot = session.activeSlot.ordinal
        session.copy(presets = session.presets.mapIndexed { i, preset -> if (i == slot) transform(preset) else preset })
    }

    override fun setVolumeAdaption(enabled: Boolean) = change { session ->
        session.copy(presets = session.presets.withVolumeAdaption(enabled))
    }

    override suspend fun replaceSlot(slot: PresetSlot, preset: Preset): Result<Unit> {
        change { session ->
            val presets = session.presets.toMutableList().also { it[slot.ordinal] = preset.normalized() }
            session.copy(presets = presets.withVolumeAdaption(preset.mixer.volumeAdaption))
        }
        return deviceLock.withLock { push() }
    }

    private fun change(transform: (TuningSession) -> TuningSession) {
        _session.update { it?.let(transform) }
        pushRequests.trySend(Unit)
        saveRequests.trySend(Unit)
    }

    override fun retry() {
        pushRequests.trySend(Unit)
    }

    override suspend fun selectSlot(slot: PresetSlot): Result<Unit> = deviceLock.withLock {
        val session = _session.value ?: return@withLock noSession()
        if (session.isOnDevice) {
            push().onFailure { return@withLock Result.failure(it) }
            connection.exchanger.changePreset(slot).onFailure { return@withLock Result.failure(it) }
        }
        _session.update { it?.copy(activeSlot = slot) }
        Result.success(Unit)
    }

    /** Sends every difference to the device. Requires [deviceLock]. */
    private suspend fun push(): Result<Unit> {
        val session = _session.value ?: return noSession()
        if (!session.isOnDevice || onDevice == session.presets) return Result.success(Unit)
        setSync(SyncStatus.Sending)
        return try {
            pushActive()
            pushOthers()
            setSync(SyncStatus.InSync)
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.w(e, "Could not send the changes")
            setSync(SyncStatus.Failed(e.problem))
            connection.verifyAlive()
            Result.failure(e)
        } finally {
            saveRequests.trySend(Unit)
        }
    }

    private suspend fun pushActive() {
        while (true) {
            val session = _session.value ?: return
            val slot = session.activeSlot
            val plan = planWrites(onDevice[slot.ordinal], session.preset)
            when {
                plan.isEmpty() -> return
                plan.size > MAX_AUDIBLE_WRITES -> rewrite(slot, session.preset, playing = slot)
                // Levels come last in a plan, but a mute must not wait for the rest.
                else -> plan.last().let { write ->
                    write.send(connection.exchanger, slot).getOrThrow()
                    confirm(slot, write::applyTo)
                }
            }
        }
    }

    /** Presets that are not playing differ after an import, a copy or an earlier failure. */
    private suspend fun pushOthers() {
        PresetSlot.entries.forEach { slot ->
            val session = _session.value ?: return
            val wanted = session.presets[slot.ordinal]
            if (slot != session.activeSlot && onDevice[slot.ordinal] != wanted) {
                rewrite(slot, wanted, playing = session.activeSlot)
            }
        }
    }

    private suspend fun rewrite(slot: PresetSlot, wanted: Preset, playing: PresetSlot) = unmutingAfterwards(playing) {
        transfer.write(slot, from = onDevice[slot.ordinal], to = wanted) { confirm(slot, it::applyTo) }
    }

    private fun confirm(slot: PresetSlot, change: (Preset) -> Preset) {
        val written = onDevice[slot.ordinal]
        val changed = change(written)
        onDevice = onDevice.mapIndexed { i, preset -> if (i == slot.ordinal) changed else preset }
        if (changed.mixer.volumeAdaption != written.mixer.volumeAdaption) {
            onDevice = onDevice.withVolumeAdaption(changed.mixer.volumeAdaption)
        }
    }

    private fun setSync(status: SyncStatus) = _session.update { it?.copy(sync = status) }

    // endregion

    // region Opening and closing

    override suspend fun phoneCopies(): PhoneCopies {
        val state = connection.state.value as? ConnectionState.Connected ?: return PhoneCopies()
        val own = storage.load(state.address)
        return PhoneCopies(
            thisDeviceEditedAt = own.maxOfOrNull { it.editedAt },
            thisDeviceUnsent = own.any { it.unsent },
            offlineEditedAt = storage.load(state.device.model.offlineAddress).maxOfOrNull { it.editedAt },
        )
    }

    override suspend fun loadFromDevice(onProgress: (Float) -> Unit): Result<Unit> =
        withDevice { state ->
            val progress = Progress(PresetSlot.entries.size * PresetTransfer.READ_STEPS, onProgress)
            val presets = unmutingAfterwards(state.device.activePreset) {
                PresetSlot.entries.map { transfer.read(it, state.device.volumeAdaption, progress::step) }
            }
            open(state, presets)
        }

    override suspend fun sendToDevice(source: TuningSource, onProgress: (Float) -> Unit): Result<Unit> =
        withDevice { state ->
            save()
            val model = state.device.model
            val storedPresets = when (source) {
                TuningSource.ThisDevice -> storage.load(state.address)
                TuningSource.Offline -> storage.load(model.offlineAddress)
                TuningSource.Defaults -> emptyList()
            }
            val presets = storedPresets.toPresets(model)
            // From here on nothing the app knows about the device holds until the end.
            closeSession()
            val progress = Progress(PresetSlot.entries.size * (PresetTransfer.WRITE_STEPS + 1), onProgress)
            unmutingAfterwards(state.device.activePreset) {
                PresetSlot.entries.forEach { slot ->
                    transfer.write(slot, from = null, to = presets[slot.ordinal]) { progress.step() }
                    connection.exchanger.writePin(slot, connection.pin).getOrThrow()
                    progress.step()
                }
            }
            open(state, presets)
        }

    private suspend fun withDevice(block: suspend (ConnectionState.Connected) -> Unit): Result<Unit> =
        deviceLock.withLock {
            val state = connection.state.value as? ConnectionState.Connected ?: return@withLock noSession()
            try {
                block(state)
                Result.success(Unit)
            } catch (e: IOException) {
                Timber.w(e, "Transfer failed")
                connection.verifyAlive()
                Result.failure(e)
            } catch (e: UninitializedDeviceException) {
                Result.failure(e)
            }
        }

    /** Runs a muted transfer and returns to [playing], even after a failure or cancellation. */
    private suspend fun <T> unmutingAfterwards(playing: PresetSlot, transfer: suspend () -> T): T {
        val result = try {
            transfer()
        } catch (e: Exception) {
            withContext(NonCancellable) { connection.exchanger.changePreset(playing) }
            throw e
        }
        connection.exchanger.changePreset(playing).getOrThrow()
        return result
    }

    private suspend fun open(state: ConnectionState.Connected, presets: List<Preset>) {
        save()
        onDevice = presets
        stored = emptyList()
        address = state.address
        _session.value = TuningSession(
            model = state.device.model,
            sampleRateHz = state.device.sampleRateHz,
            isOnDevice = true,
            activeSlot = state.device.activePreset,
            presets = presets,
        )
        save()
        // The link may have dropped after the last answer.
        if (connection.state.value !is ConnectionState.Connected) closeSession()
    }

    private suspend fun openOffline(model: DspModel) {
        closeSession()
        val presets = storage.load(model.offlineAddress).toPresets(model)
        address = model.offlineAddress
        stored = presets.map { Stored(it, unsent = false) }
        _session.value = TuningSession(
            model = model,
            sampleRateHz = OFFLINE_SAMPLE_RATE_HZ,
            isOnDevice = false,
            activeSlot = PresetSlot.Preset1,
            presets = presets,
        )
    }

    private suspend fun closeSession() {
        save()
        address = null
        stored = emptyList()
        _session.value = null
    }

    private fun List<PresetRepository.StoredPreset>.toPresets(model: DspModel): List<Preset> {
        val presets = PresetSlot.entries.map { slot ->
            firstOrNull { it.slot == slot }?.preset ?: Preset.defaultsFor(model)
        }
        return presets.withVolumeAdaption(presets.first().mixer.volumeAdaption)
    }

    // endregion

    /** Writes the presets that changed since the last call to the phone's storage. */
    private suspend fun save() = storageLock.withLock {
        val session = _session.value ?: return@withLock
        val address = address ?: return@withLock
        val confirmed = onDevice
        val current = session.presets.mapIndexed { i, preset ->
            Stored(preset, unsent = session.isOnDevice && confirmed[i] != preset)
        }
        current.forEachIndexed { i, it ->
            if (stored.getOrNull(i) != it) storage.save(address, PresetSlot.entries[i], it.preset, it.unsent)
        }
        stored = current
    }

    private data class Stored(val preset: Preset, val unsent: Boolean)

    private class Progress(private val total: Int, private val report: (Float) -> Unit) {
        private var done = 0
        fun step() = report(++done / total.toFloat())
    }

    private fun List<Preset>.withVolumeAdaption(enabled: Boolean): List<Preset> =
        map { if (it.mixer.volumeAdaption == enabled) it else it.copy(mixer = it.mixer.copy(volumeAdaption = enabled)) }

    private fun noSession(): Result<Unit> = Result.failure(ProblemException(Problem.NotConnected))

    private companion object {
        const val SAVE_DELAY_MS = 500L
        const val OFFLINE_SAMPLE_RATE_HZ = 48_000

        /** Bigger changes than this are written with the outputs muted. */
        const val MAX_AUDIBLE_WRITES = 6
    }
}
