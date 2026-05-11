package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Helpers for the status byte (byte 3 of every frame).
 *
 * Layout — ported verbatim from `StatusByteCalculation.cs`:
 *
 *   bit 0..1 (0x03) — preset number (0..3)
 *   bit 3    (0x08) — mixer volume-adaption flag
 *   bit 4    (0x10) — "read data" request flag
 *   bit 5    (0x20) — "raw" biquad data flag
 *   bit 6    (0x40) — "write to EEPROM" flag
 *
 * Bits 2 and 7 are reserved / unused as far as the PC source touches them.
 */
@JvmInline
value class StatusByte(val value: Byte) {

    constructor(preset: PresetSlot) : this(preset.wireValue.toByte())

    val asInt: Int get() = value.toInt() and 0xFF

    fun preset(): PresetSlot = PresetSlot.fromWire(asInt) ?: PresetSlot.Preset1

    fun isMixerVolume(): Boolean = (asInt and MIXER_VOLUME) != 0
    fun isReadRequest(): Boolean = (asInt and READ_DATA) != 0
    fun isRawData(): Boolean = (asInt and RAW_DATA) != 0
    fun isEepromWrite(): Boolean = (asInt and EEPROM_WRITE) != 0

    fun withPreset(preset: PresetSlot): StatusByte =
        StatusByte(((asInt and PRESET_MASK.inv()) or (preset.wireValue and PRESET_MASK)).toByte())

    fun withMixerVolume(on: Boolean) = setBit(MIXER_VOLUME, on)
    fun withReadRequest(on: Boolean) = setBit(READ_DATA, on)
    fun withRawData(on: Boolean) = setBit(RAW_DATA, on)
    fun withEepromWrite(on: Boolean) = setBit(EEPROM_WRITE, on)

    private fun setBit(bit: Int, on: Boolean): StatusByte =
        StatusByte((if (on) asInt or bit else asInt and bit.inv()).toByte())

    companion object {
        const val PRESET_MASK = 0x03
        const val MIXER_VOLUME = 0x08
        const val READ_DATA = 0x10
        const val RAW_DATA = 0x20
        const val EEPROM_WRITE = 0x40

        val ZERO: StatusByte = StatusByte(0)
    }
}
