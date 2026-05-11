package com.github.iscle.gladendsp.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One audit-trail entry — used by the offline-sync replay path so we don't
 * blast the entire preset onto the device when only one band changed.
 *
 * `kind` is a short string tag (e.g. `"levels"`, `"filter:24"`, `"eq:67"`).
 * `payloadJson` is a JSON snippet that the replay layer knows how to convert
 * into a wire write.
 */
@Entity(
    tableName = "event_log",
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
data class EventLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceBtAddress: String,
    val slotIndex: Int,
    val kind: String,
    val payloadJson: String,
    val at: Long,
)
