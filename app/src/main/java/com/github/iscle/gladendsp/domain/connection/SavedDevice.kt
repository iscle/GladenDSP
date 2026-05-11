package com.github.iscle.gladendsp.domain.connection

import com.github.iscle.gladendsp.domain.model.DspModel

/**
 * A remembered Bluetooth target with the metadata we care about for offline
 * editing. Mirrors the Room [com.github.iscle.gladendsp.data.db.entity.DeviceEntity]
 * but lives in the domain layer so feature code stays Room-free.
 */
data class SavedDevice(
    val btAddress: String,
    val alias: String?,
    val model: DspModel,
    val lastConnectedAt: Long,
    val firmwareVersion: Double,
    val sampleRateHz: Int,
    val is8VVersion: Boolean,
    val guid: String?,
)
