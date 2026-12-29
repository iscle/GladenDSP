package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {

    @Query("SELECT * FROM device ORDER BY lastConnectedAt DESC")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM device WHERE btAddress = :address")
    suspend fun findByAddress(address: String): DeviceEntity?

    @Upsert
    suspend fun upsert(device: DeviceEntity)

    @Query("DELETE FROM device WHERE btAddress = :address")
    suspend fun delete(address: String)

    @Query("UPDATE device SET alias = :alias WHERE btAddress = :address")
    suspend fun rename(address: String, alias: String?)
}
