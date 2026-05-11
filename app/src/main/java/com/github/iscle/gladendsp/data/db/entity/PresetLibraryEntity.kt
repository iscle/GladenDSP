package com.github.iscle.gladendsp.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A device-independent saved preset — used for import/export and as a source
 * for templates. Decoupled from any particular [DeviceEntity] so users can
 * share a preset across multiple devices of the same [modelKey].
 *
 * [source] differentiates user-created, file-imported, and built-in template
 * entries (e.g. "2-way active starter", "Sub + full range").
 */
@Entity(tableName = "preset_library")
data class PresetLibraryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val modelKey: String,
    val presetJson: String,
    val source: String,
    val createdAt: Long,
)
