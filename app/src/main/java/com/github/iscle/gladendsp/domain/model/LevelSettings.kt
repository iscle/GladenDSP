package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Per-channel gain and mute. Ports `Gladen.Six2Eight.DataStructs.DataLevel`.
 *
 * Wire format encodes mute as 0xFF in the level byte; gain is a raw 0..255
 * scalar (or 0..80 depending on firmware) that maps to about -∞..+12 dB.
 * The display dB curve and the wire encoding live in the protocol layer.
 */
@Serializable
data class LevelSettings(
    val rawLevels: IntArray = IntArray(CHANNEL_COUNT) { DEFAULT_RAW },
    val mutes: BooleanArray = BooleanArray(CHANNEL_COUNT),
) {
    init {
        require(rawLevels.size == CHANNEL_COUNT) { "Expected $CHANNEL_COUNT levels" }
        require(mutes.size == CHANNEL_COUNT) { "Expected $CHANNEL_COUNT mute flags" }
    }

    fun withLevel(channel: Int, raw: Int): LevelSettings =
        copy(rawLevels = rawLevels.copyOf().also { it[channel] = raw.coerceIn(0, 255) })

    fun withMute(channel: Int, muted: Boolean): LevelSettings =
        copy(mutes = mutes.copyOf().also { it[channel] = muted })

    override fun equals(other: Any?): Boolean =
        other is LevelSettings &&
                rawLevels.contentEquals(other.rawLevels) &&
                mutes.contentEquals(other.mutes)

    override fun hashCode(): Int = 31 * rawLevels.contentHashCode() + mutes.contentHashCode()

    companion object {
        const val CHANNEL_COUNT = 8
        const val DEFAULT_RAW = 40 // 0x28 — the "0 dB" reference used by the PC app
    }
}
