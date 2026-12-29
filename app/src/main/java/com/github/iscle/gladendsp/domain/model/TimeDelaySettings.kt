package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Per-channel time alignment (`Gladen.Six2Eight.DataStructs.DataTimeDelay`).
 *
 * Stored in device units exactly like the Windows app: 1 is "no delay" and 751 the
 * longest. A unit is one sample at 48 kHz and lasts 1/48 ms whatever rate the
 * processor runs at. The Windows app counts it as 0.02 ms, so for the same tuning
 * it shows 4 % less than what the processor does.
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
        const val UNITS_PER_MS = 48
        const val CM_PER_MS = 34.3
        const val CM_PER_INCH = 2.54
        val UNIT_RANGE = MIN_UNITS..751

        fun unitsFromMs(ms: Double): Int =
            ((ms * UNITS_PER_MS).roundToInt() + MIN_UNITS).coerceIn(UNIT_RANGE)

        fun unitsToMs(units: Int): Double = (units - MIN_UNITS).coerceAtLeast(0) / UNITS_PER_MS.toDouble()
    }
}
