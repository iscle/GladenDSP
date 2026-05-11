package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Convert per-channel speaker distances (in millimetres) to a [TimeDelaySettings]
 * that lines them up at the listening position.
 *
 * Algorithm:
 *  1. Find the farthest channel — its delay is **0**.
 *  2. Every other channel's delay = the time-of-flight difference
 *     `(maxDistance − thisDistance) / speedOfSound`, expressed in DSP units.
 *  3. Channels with no measurement (mm ≤ 0) are left at 0.
 */
class ComputeTimeAlignmentUseCase @Inject constructor() {

    operator fun invoke(distancesMm: IntArray): TimeDelaySettings {
        require(distancesMm.size == TimeDelaySettings.CHANNEL_COUNT) {
            "Expected ${TimeDelaySettings.CHANNEL_COUNT} distances, got ${distancesMm.size}"
        }
        val maxDistance = distancesMm.fold(0) { acc, mm -> max(acc, mm) }
        val out = IntArray(TimeDelaySettings.CHANNEL_COUNT)
        for (ch in distancesMm.indices) {
            val mm = distancesMm[ch]
            out[ch] = if (mm <= 0) 0
            else TimeDelaySettings.unitsFromMillimetres((maxDistance - mm).toDouble())
        }
        return TimeDelaySettings(out)
    }

    /** Convert cm → mm (rounded to nearest mm). */
    fun cmToMm(cm: Double): Int = (cm * 10.0).roundToInt().coerceAtLeast(0)

    /** Convert inches → mm (rounded to nearest mm). 25.4 mm per inch. */
    fun inchesToMm(inches: Double): Int = (inches * 25.4).roundToInt().coerceAtLeast(0)
}
