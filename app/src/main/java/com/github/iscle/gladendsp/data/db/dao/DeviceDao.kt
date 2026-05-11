package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {

    @Query("SELECT * FROM device ORDER BY lastConnectedAt DESC")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM device WHERE btAddress = :address LIMIT 1")
    suspend fun findByAddress(address: String): DeviceEntity?

    @Upsert
    suspend fun upsert(device: DeviceEntity)

    @Delete
    suspend fun delete(device: DeviceEntity)

    @Query("UPDATE device SET alias = :alias WHERE btAddress = :address")
    suspend fun rename(address: String, alias: String?)

    @Query("UPDATE device SET lastConnectedAt = :timestamp WHERE btAddress = :address")
    suspend fun touchLastConnected(address: String, timestamp: Long)
}
