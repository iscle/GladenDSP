package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Per-channel time alignment (`Gladen.Six2Eight.DataStructs.DataTimeDelay`).
 *
 * Stored in device units exactly like the Windows app: 1 is "no delay" and every
 * further unit adds 0.02 ms, up to 15 ms. A unit is one sample at 48 kHz, so the
 * true step is 1/48 ms; we keep the desktop's rounded figure so that both apps
 * show the same number for the same tuning.
 */
@Serializable
data class TimeDelaySettings(
    val unitsPerChannel: IntArray = IntArray(CHANNEL_COUNT) { MIN_UNITS },
) {
    init {
        require(unitsPerChannel.size == CHANNEL_COUNT) { "Expected $CHANNEL_COUNT channels" }
    }

    fun ms(channel: Int): Double = unitsToMs(unitsPerChannel[channel])

    fun withChannel(channel: Int, units: Int): TimeDelaySettings =
        copy(unitsPerChannel = unitsPerChannel.copyOf().also { it[channel] = units.coerceIn(UNIT_RANGE) })

    override fun equals(other: Any?): Boolean =
        other is TimeDelaySettings && unitsPerChannel.contentEquals(other.unitsPerChannel)

    override fun hashCode(): Int = unitsPerChannel.contentHashCode()

    companion object {
        const val CHANNEL_COUNT = ChannelLayout.OUTPUT_COUNT
        const val MIN_UNITS = 1
        const val MS_PER_UNIT = 0.02
        const val MAX_MS = 15.0
        const val CM_PER_MS = 34.3
        const val CM_PER_INCH = 2.54
        val UNIT_RANGE = MIN_UNITS..MIN_UNITS + (MAX_MS / MS_PER_UNIT).roundToInt()

        fun unitsFromMs(ms: Double): Int =
            ((ms / MS_PER_UNIT).roundToInt() + MIN_UNITS).coerceIn(UNIT_RANGE)

        fun unitsToMs(units: Int): Double = (units - MIN_UNITS).coerceAtLeast(0) * MS_PER_UNIT
    }
}
