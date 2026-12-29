package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.db.dao.DeviceDao
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.connection.offlineAddress
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceRepositoryImpl @Inject constructor(private val dao: DeviceDao) : DeviceRepository {

    /** Offline setups also have a row, because presets reference one, but are not devices. */
    private val offlineAddresses = DspModel.entries.map { it.offlineAddress }

    override fun observeSavedDevices(): Flow<List<SavedDevice>> = dao.observeAll().map { rows ->
        rows.filter { it.btAddress !in offlineAddresses }.mapNotNull { it.toDomain() }
    }

    override suspend fun remember(address: String, alias: String?, info: DeviceInfo) = dao.upsert(
        DeviceEntity(
            btAddress = address,
            alias = dao.findByAddress(address)?.alias ?: alias,
            modelKey = info.model.key,
            lastConnectedAt = System.currentTimeMillis(),
            firmwareVersion = info.firmwareVersion,
            sampleRateHz = info.sampleRateHz,
        ),
    )

    override suspend fun rename(address: String, alias: String?) = dao.rename(address, alias)

    override suspend fun forget(address: String) = dao.delete(address)

    private fun DeviceEntity.toDomain(): SavedDevice? {
        val model = DspModel.byKey(modelKey) ?: return null
        return SavedDevice(btAddress, alias, model, lastConnectedAt)
    }
}
