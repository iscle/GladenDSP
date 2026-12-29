package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.db.dao.PresetDao
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity
import com.github.iscle.gladendsp.di.DefaultDispatcher
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository.StoredPreset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PresetRepositoryImpl @Inject constructor(
    private val dao: PresetDao,
    @param:DefaultDispatcher private val cpu: CoroutineDispatcher,
) : PresetRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun load(address: String): List<StoredPreset> = withContext(cpu) {
        dao.findByDevice(address).mapNotNull { it.toDomain() }
    }

    override suspend fun save(address: String, slot: PresetSlot, preset: Preset, unsent: Boolean) = withContext(cpu) {
        dao.upsert(
            PresetSlotEntity(
                deviceBtAddress = address,
                slotIndex = slot.ordinal,
                presetJson = json.encodeToString(preset),
                lastEditedAt = System.currentTimeMillis(),
                dirty = unsent,
            ),
        )
    }

    private fun PresetSlotEntity.toDomain(): StoredPreset? = try {
        StoredPreset(
            slot = PresetSlot.entries[slotIndex],
            preset = json.decodeFromString<Preset>(presetJson).normalized(),
            editedAt = lastEditedAt,
            unsent = dirty,
        )
    } catch (e: IllegalArgumentException) {
        Timber.w(e, "Ignoring unreadable preset %d of %s", slotIndex, deviceBtAddress)
        null
    }
}
