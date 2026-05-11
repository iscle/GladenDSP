package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.db.dao.PresetDao
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PresetRepositoryImpl @Inject constructor(
    private val dao: PresetDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PresetRepository {

    private val json = Json { ignoreUnknownKeys = false; encodeDefaults = true }

    override fun observeSlots(deviceAddress: String): Flow<List<PresetRepository.SlotSnapshot>> =
        dao.observeSlotsFor(deviceAddress).map { rows ->
            // Backfill defaults for any slot indices not yet stored — gives the
            // UI a stable 4-slot view even on a fresh device.
            PresetSlot.entries.map { slot ->
                val row = rows.firstOrNull { it.slotIndex == slot.ordinal }
                row?.toDomain() ?: PresetRepository.SlotSnapshot(
                    slot = slot,
                    preset = Preset(),
                    dirty = false,
                    lastEditedAt = 0L,
                    lastSyncedAt = 0L,
                )
            }
        }

    override suspend fun readSlot(
        deviceAddress: String,
        slot: PresetSlot
    ): PresetRepository.SlotSnapshot? =
        withContext(io) { dao.getSlot(deviceAddress, slot.ordinal)?.toDomain() }

    override suspend fun saveSlot(
        deviceAddress: String,
        slot: PresetSlot,
        preset: Preset,
        markDirty: Boolean,
    ) = withContext(io) {
        val now = System.currentTimeMillis()
        val existing = dao.getSlot(deviceAddress, slot.ordinal)
        dao.upsertSlot(
            PresetSlotEntity(
                deviceBtAddress = deviceAddress,
                slotIndex = slot.ordinal,
                presetJson = json.encodeToString(preset),
                lastEditedAt = now,
                lastSyncedAt = existing?.lastSyncedAt ?: 0L,
                dirty = markDirty || existing?.dirty == true,
            ),
        )
    }

    override suspend fun copySlot(deviceAddress: String, from: PresetSlot, to: PresetSlot) =
        withContext(io) {
            if (from == to) return@withContext
            val source = dao.getSlot(deviceAddress, from.ordinal) ?: run {
                Timber.tag(TAG).w("copySlot: source slot %s empty", from)
                return@withContext
            }
            dao.upsertSlot(
                PresetSlotEntity(
                    deviceBtAddress = deviceAddress,
                    slotIndex = to.ordinal,
                    presetJson = source.presetJson,
                    lastEditedAt = System.currentTimeMillis(),
                    lastSyncedAt = 0L,
                    dirty = true,
                ),
            )
        }

    override suspend fun markSynced(deviceAddress: String, slot: PresetSlot) = withContext(io) {
        dao.markSynced(deviceAddress, slot.ordinal, System.currentTimeMillis())
    }

    override suspend fun deleteSlot(deviceAddress: String, slot: PresetSlot) = withContext(io) {
        dao.deleteSlot(deviceAddress, slot.ordinal)
    }

    private fun PresetSlotEntity.toDomain(): PresetRepository.SlotSnapshot {
        val preset = try {
            json.decodeFromString<Preset>(presetJson)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "failed to decode preset; using defaults")
            Preset()
        }
        val slot = PresetSlot.entries.first { it.ordinal == slotIndex }
        return PresetRepository.SlotSnapshot(
            slot = slot,
            preset = preset,
            dirty = dirty,
            lastEditedAt = lastEditedAt,
            lastSyncedAt = lastSyncedAt,
        )
    }

    private companion object {
        const val TAG = "PresetRepo"
    }
}
