package com.github.iscle.gladendsp.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A remembered Bluetooth target — populated when we successfully handshake
 * with a DSP. We keep enough fields to do offline edits and reconnect
 * automatically.
 *
 * `btAddress` is the canonical MAC address (e.g. `AA:BB:CC:DD:EE:FF`).
 * `alias` is the user-chosen friendly name; nullable so we can show the
 * raw BT name as a fallback when the user hasn't set one.
 */
@Entity(tableName = "device")
data class DeviceEntity(
    @PrimaryKey val btAddress: String,
    val alias: String?,
    val modelKey: String,
    val lastConnectedAt: Long,
    val firmwareVersion: Double,
    val sampleRateHz: Int,
    val is8VVersion: Boolean,
    val guid: String?,
)
