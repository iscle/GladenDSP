package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import kotlinx.coroutines.flow.Flow

interface DeviceRepository {
    /** All remembered devices, ordered most-recent-first. */
    fun observeSavedDevices(): Flow<List<SavedDevice>>

    /** Records a successful connection. A name the user has already given wins over [alias]. */
    suspend fun remember(address: String, alias: String?, info: DeviceInfo)

    suspend fun rename(address: String, alias: String?)

    /** Forgets the device together with the presets stored for it. */
    suspend fun forget(address: String)
}
