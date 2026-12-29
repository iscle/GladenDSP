package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Status byte of a frame, as in `StatusByteCalculation.cs`:
 *
 *   bit 0..1 (0x03) — preset number (0..3)
 *   bit 3    (0x08) — volume-adaption flag, only meaningful in a reply
 *   bit 4    (0x10) — the frame asks for data instead of writing it
 *
 * The Windows app defines two more bits, 0x20 for raw biquad data and 0x40 for
 * EEPROM writes, but never sends them.
 */
@JvmInline
value class StatusByte(val value: Byte) {

    constructor(preset: PresetSlot) : this(preset.wireValue.toByte())

    val asInt: Int get() = value.toInt() and 0xFF

    fun preset(): PresetSlot = PresetSlot.fromWire(asInt) ?: PresetSlot.Preset1

    fun isMixerVolume(): Boolean = (asInt and MIXER_VOLUME) != 0

    fun asReadRequest() = StatusByte((asInt or READ_DATA).toByte())

    companion object {
        private const val MIXER_VOLUME = 0x08
        private const val READ_DATA = 0x10

        val ZERO: StatusByte = StatusByte(0)
    }
}
