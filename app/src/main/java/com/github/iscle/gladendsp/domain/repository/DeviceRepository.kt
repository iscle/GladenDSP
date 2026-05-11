package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import kotlinx.coroutines.flow.Flow

interface DeviceRepository {
    /** All remembered devices, ordered most-recent-first. */
    fun observeSavedDevices(): Flow<List<SavedDevice>>

    suspend fun remember(address: String, alias: String?, info: DeviceInfo)
    suspend fun rename(address: String, alias: String?)
    suspend fun forget(address: String)
    suspend fun touchLastConnected(address: String, timestamp: Long = System.currentTimeMillis())
    suspend fun find(address: String): SavedDevice?
}
