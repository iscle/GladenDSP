package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot

/** Presets kept on the phone, one set of four per device or offline model. */
interface PresetRepository {

    /**
     * @property unsent the phone holds changes the device has not confirmed.
     */
    data class StoredPreset(
        val slot: PresetSlot,
        val preset: Preset,
        val editedAt: Long,
        val unsent: Boolean,
    )

    /** The slots stored for [address]; slots never saved are missing. */
    suspend fun load(address: String): List<StoredPreset>
    suspend fun save(address: String, slot: PresetSlot, preset: Preset, unsent: Boolean)
}
