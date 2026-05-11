package com.github.iscle.gladendsp.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Local mirror of one on-device preset slot.
 *
 * One row per (device, slot index 0..3). `presetJson` is the serialized
 * [com.github.iscle.gladendsp.domain.model.Preset] — kept as a blob so the
 * schema doesn't have to fan out into 200+ rows per slot.
 *
 * The (`dirty`, `lastEditedAt`, `lastSyncedAt`) triple drives offline-edit
 * replay: if `dirty` is true at reconnect time we push the local state back
 * onto the device; if both timestamps are stale we present a diff.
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
    indices = [Index("deviceBtAddress")],
)
data class PresetSlotEntity(
    val deviceBtAddress: String,
    val slotIndex: Int,
    val presetJson: String,
    val lastEditedAt: Long,
    val lastSyncedAt: Long,
    val dirty: Boolean,
)
