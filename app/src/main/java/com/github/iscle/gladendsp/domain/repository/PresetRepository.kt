package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlinx.coroutines.flow.Flow

/**
 * Slot-level view of the 4 device presets.
 *
 * A [SlotSnapshot] is the locally-cached version of one of the four on-device
 * preset slots. When [dirty] is true we have edits that haven't been replayed
 * to the device yet — the connection layer flushes those on the next reconnect.
 *
 * The repository deliberately doesn't model the *active* preset — that's the
 * [ConnectionRepository]'s responsibility, since it depends on the active
 * connection.
 */
interface PresetRepository {

    data class SlotSnapshot(
        val slot: PresetSlot,
        val preset: Preset,
        val dirty: Boolean,
        val lastEditedAt: Long,
        val lastSyncedAt: Long,
    )

    fun observeSlots(deviceAddress: String): Flow<List<SlotSnapshot>>

    suspend fun readSlot(deviceAddress: String, slot: PresetSlot): SlotSnapshot?
    suspend fun saveSlot(
        deviceAddress: String,
        slot: PresetSlot,
        preset: Preset,
        markDirty: Boolean = true
    )

    suspend fun copySlot(deviceAddress: String, from: PresetSlot, to: PresetSlot)
    suspend fun markSynced(deviceAddress: String, slot: PresetSlot)
    suspend fun deleteSlot(deviceAddress: String, slot: PresetSlot)
}
