package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Per-channel gain and mute (`Gladen.Six2Eight.DataStructs.DataLevel`).
 *
 * Levels are **attenuations** in 0.5 dB steps: 0 is wide open, 254 is −127 dB.
 * [DspModel.levelDb] converts them to the figure shown to the user. 255 is not a
 * level: the device reads it as "muted".
 */
@Serializable
data class LevelSettings(
    val rawLevels: IntArray = IntArray(CHANNEL_COUNT),
    val mutes: BooleanArray = BooleanArray(CHANNEL_COUNT),
) {
    init {
        require(rawLevels.size == CHANNEL_COUNT) { "Expected $CHANNEL_COUNT levels" }
        require(mutes.size == CHANNEL_COUNT) { "Expected $CHANNEL_COUNT mute flags" }
    }

    fun withLevel(channel: Int, raw: Int): LevelSettings =
        copy(rawLevels = rawLevels.copyOf().also { it[channel] = raw.coerceIn(RAW_RANGE) })

    fun withMute(channel: Int, muted: Boolean): LevelSettings =
        copy(mutes = mutes.copyOf().also { it[channel] = muted })

    fun allMuted(): LevelSettings = copy(mutes = BooleanArray(CHANNEL_COUNT) { true })

    override fun equals(other: Any?): Boolean =
        other is LevelSettings &&
                rawLevels.contentEquals(other.rawLevels) &&
                mutes.contentEquals(other.mutes)

    override fun hashCode(): Int = 31 * rawLevels.contentHashCode() + mutes.contentHashCode()

    companion object {
        const val CHANNEL_COUNT = ChannelLayout.OUTPUT_COUNT
        val RAW_RANGE = 0..254
    }
}
