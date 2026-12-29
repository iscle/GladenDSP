package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import kotlinx.coroutines.flow.StateFlow

/**
 * The presets being tuned right now, and the only way to change them.
 *
 * Edits apply immediately to [session]. When a device is connected they are sent
 * to it in the background: only what differs from the device's own state goes
 * over the wire, so dragging a slider costs as many writes as the link can take.
 */
interface TuningRepository {

    /** Null until a device has been synchronized or an offline session opened. */
    val session: StateFlow<TuningSession?>

    /** Changes the active preset. */
    fun edit(transform: (Preset) -> Preset)

    /** Switches the preset that plays and is edited. */
    suspend fun selectSlot(slot: PresetSlot): Result<Unit>

    /** Overwrites one of the four presets, whether or not it is the active one. */
    suspend fun replaceSlot(slot: PresetSlot, preset: Preset): Result<Unit>

    /** The device keeps a single volume-adaption flag, so this touches all four presets. */
    fun setVolumeAdaption(enabled: Boolean)

    /** Tries again after [SyncStatus.Failed]. */
    fun retry()

    /** What the connected device could be filled with, for the user to choose from. */
    suspend fun phoneCopies(): PhoneCopies

    /** Opens the session with the presets stored on the connected device. */
    suspend fun loadFromDevice(onProgress: (Float) -> Unit): Result<Unit>

    /** Overwrites the connected device with [source] and opens the session. */
    suspend fun sendToDevice(source: TuningSource, onProgress: (Float) -> Unit): Result<Unit>
}

/** @property presets indexed by [PresetSlot.ordinal]. */
data class TuningSession(
    val model: DspModel,
    val sampleRateHz: Int,
    val isOnDevice: Boolean,
    val activeSlot: PresetSlot,
    val presets: List<Preset>,
    val sync: SyncStatus = SyncStatus.InSync,
) {
    val preset: Preset get() = presets[activeSlot.ordinal]
}

sealed interface SyncStatus {
    data object InSync : SyncStatus
    data object Sending : SyncStatus
    data class Failed(val reason: Problem) : SyncStatus
}

enum class TuningSource {
    /** What the phone last knew about this very device. */
    ThisDevice,

    /** The offline setup prepared for this model. */
    Offline,

    /** Factory-fresh presets. */
    Defaults,
}

/** Edit time of each stored setup, null when there is none. */
data class PhoneCopies(
    val thisDeviceEditedAt: Long? = null,
    val thisDeviceUnsent: Boolean = false,
    val offlineEditedAt: Long? = null,
)

/** The device holds blank memory instead of presets and has to be written first. */
class UninitializedDeviceException : Exception("The DSP has no valid presets yet")
