package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.github.iscle.gladendsp.data.db.entity.EventLogEntity

@Dao
interface EventLogDao {

    @Insert
    suspend fun insert(event: EventLogEntity): Long

    @Query("SELECT * FROM event_log WHERE deviceBtAddress = :address ORDER BY at ASC")
    suspend fun pendingFor(address: String): List<EventLogEntity>

    @Query("DELETE FROM event_log WHERE deviceBtAddress = :address")
    suspend fun clearAllFor(address: String)

    @Delete
    suspend fun delete(event: EventLogEntity)
}
