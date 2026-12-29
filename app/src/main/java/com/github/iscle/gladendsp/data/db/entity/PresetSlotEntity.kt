package com.github.iscle.gladendsp.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey

/**
 * The phone's copy of one preset of a device.
 *
 * `presetJson` is the serialized [com.github.iscle.gladendsp.domain.model.Preset],
 * kept as a blob so the schema doesn't fan out into 200+ rows per slot. `dirty`
 * marks changes the device has not confirmed.
 */
@Entity(
    tableName = "preset_slot",
    primaryKeys = ["deviceBtAddress", "slotIndex"],
    foreignKeys = [
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["btAddress"],
            childColumns = ["deviceBtAddress"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PresetSlotEntity(
    val deviceBtAddress: String,
    val slotIndex: Int,
    val presetJson: String,
    val lastEditedAt: Long,
    val dirty: Boolean,
)
