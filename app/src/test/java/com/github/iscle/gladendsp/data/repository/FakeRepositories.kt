package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository.StoredPreset
import kotlinx.coroutines.flow.MutableStateFlow

class FakeDeviceRepository : DeviceRepository {
    val devices = MutableStateFlow<List<SavedDevice>>(emptyList())

    override fun observeSavedDevices() = devices

    override suspend fun remember(address: String, alias: String?, info: DeviceInfo) {
        devices.value = devices.value.filter { it.address != address } + SavedDevice(address, alias, info.model, 0)
    }

    override suspend fun rename(address: String, alias: String?) {
        devices.value = devices.value.map { if (it.address == address) it.copy(alias = alias) else it }
    }

    override suspend fun forget(address: String) {
        devices.value = devices.value.filter { it.address != address }
    }
}

class FakePresetRepository : PresetRepository {
    val stored = mutableMapOf<Pair<String, PresetSlot>, StoredPreset>()

    override suspend fun load(address: String) = stored.filterKeys { it.first == address }.values.toList()

    override suspend fun save(address: String, slot: PresetSlot, preset: Preset, unsent: Boolean) {
        stored[address to slot] = StoredPreset(slot, preset, editedAt = stored.size + 1L, unsent)
    }
}
