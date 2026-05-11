package com.github.iscle.gladendsp.data.protocol

/**
 * Wire-format sample-rate enum, ported verbatim from
 * `Gladen.Six2Eight.Communication.SerialCom.SampleFrequence`:
 *
 * ```
 * Undefined = 0,
 * SF48      = 1,
 * SF96      = 2,
 * SF144     = 3,
 * SF192     = 4,
 * ```
 *
 * Two things to know:
 *
 *  - The **identification reply** carries this enum value in the low 7 bits
 *    of byte 9 (bit 7 is the 8V flag). So byte 9 = 0x01 means SF48, not "48
 *    kHz at offset 0" as we initially assumed.
 *
 *  - Several wire encodings (notably the time-delay payload) multiply the
 *    stored channel value by **the enum ordinal**, not by the actual sample
 *    rate in Hz. At 48 kHz the multiplier is 1; at 96 kHz it's 2; etc. This
 *    keeps the stored values constant across sample rates while letting the
 *    device interpret them as samples at its current rate.
 */
enum class SampleRate(val ordinal8Bit: Int, val hz: Int) {
    SF48(1, 48_000),
    SF96(2, 96_000),
    SF144(3, 144_000),
    SF192(4, 192_000);

    companion object {
        /**
         * Decode the byte from an identification reply (after masking off
         * the 8V flag bit). The PC source treats `Undefined` (0) as a
         * synonym for SF48 and falls back to 48 kHz, so we do the same.
         */
        fun fromWireByte(byteValue: Int): SampleRate = when (byteValue and 0x7F) {
            2 -> SF96
            3 -> SF144
            4 -> SF192
            else -> SF48 // 0 (Undefined) and 1 (SF48) both map to 48 kHz
        }

        fun fromHz(hz: Int): SampleRate = entries.firstOrNull { it.hz == hz } ?: SF48
    }
}
