package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.github.iscle.gladendsp.data.db.entity.PresetLibraryEntity
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {

    @Query("SELECT * FROM preset_slot WHERE deviceBtAddress = :address ORDER BY slotIndex")
    fun observeSlotsFor(address: String): Flow<List<PresetSlotEntity>>

    @Query("SELECT * FROM preset_slot WHERE deviceBtAddress = :address AND slotIndex = :slot LIMIT 1")
    suspend fun getSlot(address: String, slot: Int): PresetSlotEntity?

    @Query("SELECT * FROM preset_slot WHERE deviceBtAddress = :address AND dirty = 1")
    suspend fun getDirtySlots(address: String): List<PresetSlotEntity>

    @Upsert
    suspend fun upsertSlot(slot: PresetSlotEntity)

    @Query("UPDATE preset_slot SET dirty = 0, lastSyncedAt = :timestamp WHERE deviceBtAddress = :address AND slotIndex = :slot")
    suspend fun markSynced(address: String, slot: Int, timestamp: Long)

    @Query("DELETE FROM preset_slot WHERE deviceBtAddress = :address AND slotIndex = :slot")
    suspend fun deleteSlot(address: String, slot: Int)

    // --- Preset library ---

    @Query("SELECT * FROM preset_library WHERE modelKey = :modelKey OR :modelKey IS NULL ORDER BY createdAt DESC")
    fun observeLibrary(modelKey: String? = null): Flow<List<PresetLibraryEntity>>

    @Upsert
    suspend fun upsertLibraryEntry(entry: PresetLibraryEntity): Long

    @Delete
    suspend fun deleteLibraryEntry(entry: PresetLibraryEntity)
}
