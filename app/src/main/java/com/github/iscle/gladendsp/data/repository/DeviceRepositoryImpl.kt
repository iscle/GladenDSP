package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.db.dao.DeviceDao
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceRepositoryImpl @Inject constructor(
    private val dao: DeviceDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : DeviceRepository {

    override fun observeSavedDevices(): Flow<List<SavedDevice>> =
        dao.observeAll().map { list ->
            list.filterNot { it.btAddress.startsWith(OFFLINE_PREFIX) }
                .mapNotNull { it.toDomain() }
        }

    override suspend fun remember(address: String, alias: String?, info: DeviceInfo) =
        withContext(io) {
            dao.upsert(
                DeviceEntity(
                    btAddress = address,
                    alias = alias,
                    modelKey = info.model.key,
                    lastConnectedAt = System.currentTimeMillis(),
                    firmwareVersion = info.firmwareVersion,
                    sampleRateHz = info.sampleRateHz,
                    is8VVersion = info.is8VVersion,
                    guid = info.guid,
                ),
            )
        }

    override suspend fun rename(address: String, alias: String?) = withContext(io) {
        dao.rename(address, alias)
    }

    override suspend fun forget(address: String) = withContext(io) {
        dao.findByAddress(address)?.let { dao.delete(it) }
        Unit
    }

    override suspend fun touchLastConnected(address: String, timestamp: Long) = withContext(io) {
        dao.touchLastConnected(address, timestamp)
    }

    override suspend fun find(address: String): SavedDevice? = withContext(io) {
        dao.findByAddress(address)?.toDomain()
    }

    private companion object {
        const val OFFLINE_PREFIX = "offline:"
    }

    private fun DeviceEntity.toDomain(): SavedDevice? {
        val model = DspModel.byKey(modelKey) ?: return null
        return SavedDevice(
            btAddress = btAddress,
            alias = alias,
            model = model,
            lastConnectedAt = lastConnectedAt,
            firmwareVersion = firmwareVersion,
            sampleRateHz = sampleRateHz,
            is8VVersion = is8VVersion,
            guid = guid,
        )
    }
}
