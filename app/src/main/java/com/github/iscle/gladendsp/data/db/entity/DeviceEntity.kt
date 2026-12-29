package com.github.iscle.gladendsp.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A processor the phone knows, or an offline setup standing in for one.
 *
 * @property btAddress Bluetooth MAC, `usb:<vid>:<pid>` or `offline:<model>`.
 * @property alias name shown to the user.
 */
@Entity(tableName = "device")
data class DeviceEntity(
    @PrimaryKey val btAddress: String,
    val alias: String?,
    val modelKey: String,
    val lastConnectedAt: Long,
    val firmwareVersion: Double,
    val sampleRateHz: Int,
)
