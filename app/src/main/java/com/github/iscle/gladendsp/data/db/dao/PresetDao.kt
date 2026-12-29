package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity

@Dao
interface PresetDao {

    @Query("SELECT * FROM preset_slot WHERE deviceBtAddress = :address ORDER BY slotIndex")
    suspend fun findByDevice(address: String): List<PresetSlotEntity>

    @Upsert
    suspend fun upsert(slot: PresetSlotEntity)
}
