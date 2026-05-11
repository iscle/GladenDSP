package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Snapshot of what we know about a connected (or previously-seen) DSP.
 *
 * - [firmwareVersion] is the float decoded from the identification reply
 *   (`major.minor` where minor is "low nibble / 10").
 * - [sampleRateHz] is one of 48000, 96000, 144000, 192000.
 * - [is8VVersion] reflects the 0x80 flag set by the device on the
 *   identification reply.
 * - [guid] is the 16-byte device-unique ID; null until queried.
 */
@Serializable
data class DeviceInfo(
    val model: DspModel,
    val firmwareVersion: Double,
    val sampleRateHz: Int,
    val is8VVersion: Boolean,
    val guid: String? = null,
)
