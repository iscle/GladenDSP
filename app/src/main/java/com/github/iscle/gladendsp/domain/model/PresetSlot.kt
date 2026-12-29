package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * One of the four memory presets stored on the device.
 *
 * Ports `Gladen.Six2Eight.PresetDefinition` — the on-wire ordinal is
 * exactly the low two bits of the status byte (0..3).
 */
@Serializable
enum class PresetSlot(val wireValue: Int) {
    Preset1(0),
    Preset2(1),
    Preset3(2),
    Preset4(3);

    /** Position as shown to the user, 1..4. */
    val number: Int get() = ordinal + 1

    companion object {
        fun fromWire(value: Int): PresetSlot? =
            entries.firstOrNull { it.wireValue == (value and 0x3) }
    }
}
