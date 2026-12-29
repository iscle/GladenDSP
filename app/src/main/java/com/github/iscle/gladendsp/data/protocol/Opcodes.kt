package com.github.iscle.gladendsp.data.protocol

/**
 * Wire opcodes for the Gladen / Mosconi DSP serial protocol.
 *
 * Source of truth: `Gladen6to8/Communication/SerialCom.cs`. Both TX (host → DSP)
 * and RX (DSP → host) codes are recorded here. Most RX codes equal `TX + 0x80`
 * (e.g. 0x64 → 0xE4); the exception is 0x80↔0x81 (identification).
 */
object Opcodes {

    // Identification / handshake.
    const val IDENTIFICATION_TX: Byte = 0x80.toByte()
    const val IDENTIFICATION_RX: Byte = 0x81.toByte()

    // Time delay (16 bytes payload, 8 × big-endian u16 samples).
    const val TIME_DELAY_TX: Byte = 0x64.toByte()
    const val TIME_DELAY_RX: Byte = 0xE4.toByte()

    // Filter / EQ section: fixed-point coefficients plus the parameters behind them.
    const val FILTER_TX: Byte = 0x62.toByte()
    const val FILTER_RX: Byte = 0xE2.toByte()

    // Gain levels + mute flags (16 bytes: 8 levels then 8 raw values).
    const val GAIN_LEVEL_TX: Byte = 0x67.toByte()
    const val GAIN_LEVEL_RX: Byte = 0xE7.toByte()

    // Phase shift (1 byte bitmask).
    const val PHASE_SHIFT_TX: Byte = 0x70.toByte()
    const val PHASE_SHIFT_RX: Byte = 0xF0.toByte()

    // Preset change (preset id encoded in status byte).
    const val PRESET_CHANGE_TX: Byte = 0x50.toByte()
    const val PRESET_CHANGE_RX: Byte = 0xD0.toByte()

    // Mixer matrix per source (port 1..4) or PIN (port 5).
    const val MIXER_TX: Byte = 0x6D.toByte()
    const val MIXER_RX: Byte = 0xED.toByte()

    // Mixer thresholds + per-channel enables.
    const val MIXER_THRESHOLD_TX: Byte = 0x4F.toByte()
    const val MIXER_THRESHOLD_RX: Byte = 0xCF.toByte()

    // Mixer volume adaption on/off.
    const val VOLUME_ADAPTION_TX: Byte = 0x41.toByte()
    const val VOLUME_ADAPTION_RX: Byte = 0xC1.toByte()

    // Reset of the remote control adjustments (2.5 s response timeout — EEPROM write).
    const val FACTORY_DEFAULTS_TX: Byte = 0x44.toByte()
    const val FACTORY_DEFAULTS_RX: Byte = 0xC4.toByte()
}
