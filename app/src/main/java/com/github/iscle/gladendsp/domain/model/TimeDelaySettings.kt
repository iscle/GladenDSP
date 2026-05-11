package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Per-channel time alignment. Ports `Gladen.Six2Eight.DataStructs.DataTimeDelay`.
 *
 * Values are stored in **DSP delay units** — approximately samples at 48 kHz
 * (1 unit ≈ 20.83 µs). On the wire they're multiplied by the device's
 * sample-rate enum ordinal (1/2/3/4 for 48/96/144/192 kHz) — see
 * [com.github.iscle.gladendsp.data.protocol.codec.TimeDelayCodec] for the
 * exact transformation.
 */
@Serializable
data class TimeDelaySettings(
    val unitsPerChannel: IntArray = IntArray(CHANNEL_COUNT),
) {
    init {
        require(unitsPerChannel.size == CHANNEL_COUNT) { "Expected $CHANNEL_COUNT channels" }
    }

    fun withChannel(channel: Int, units: Int): TimeDelaySettings =
        copy(unitsPerChannel = unitsPerChannel.copyOf().also { it[channel] = units })

    override fun equals(other: Any?): Boolean =
        other is TimeDelaySettings && unitsPerChannel.contentEquals(other.unitsPerChannel)

    override fun hashCode(): Int = unitsPerChannel.contentHashCode()

    companion object {
        const val CHANNEL_COUNT = 8

        /** Approximate microseconds per stored unit. 1/48 ms ≈ 20.833 µs. */
        const val MICROSECONDS_PER_UNIT: Double = 1000.0 / 48.0

        /** Conversion helpers for UI. */
        fun unitsFromMs(ms: Double): Int = (ms * 48.0).toInt().coerceAtLeast(0)
        fun unitsToMs(units: Int): Double = units / 48.0

        /** Distance via speed of sound (343 m/s). */
        fun unitsFromMillimetres(mm: Double): Int = unitsFromMs(mm / 343.0)
        fun unitsToMillimetres(units: Int): Double = unitsToMs(units) * 343.0
    }
}
