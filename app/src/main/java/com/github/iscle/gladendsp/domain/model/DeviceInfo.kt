package com.github.iscle.gladendsp.domain.model

/**
 * What a connected DSP reports about itself.
 *
 * @property activePreset the preset that was playing when the device answered.
 * @property volumeAdaption the device-wide "trigger volume on input 1+2" flag.
 *   The identification reply is the only place it can be read from.
 */
data class DeviceInfo(
    val model: DspModel,
    val firmwareVersion: Double,
    val sampleRateHz: Int,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val volumeAdaption: Boolean = false,
)
