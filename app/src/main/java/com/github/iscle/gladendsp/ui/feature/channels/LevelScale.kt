package com.github.iscle.gladendsp.ui.feature.channels

import com.github.iscle.gladendsp.domain.model.LevelSettings

/**
 * Fader travel of an output level. Half of it covers the top 20 dB, where levels
 * are balanced; the inaudible bottom is squeezed together.
 */
object LevelScale {
    private class Stop(val raw: Int, val position: Float)

    private val stops = listOf(Stop(0, 1f), Stop(40, 0.5f), Stop(100, 0.2f), Stop(LevelSettings.RAW_RANGE.last, 0f))

    fun position(raw: Int): Float {
        val (above, below) = stops.zipWithNext().first { (_, below) -> raw <= below.raw }
        return above.position + (raw - above.raw) * (below.position - above.position) / (below.raw - above.raw)
    }

    fun raw(position: Float): Int {
        val at = position.coerceIn(0f, 1f)
        val (above, below) = stops.zipWithNext().first { (_, below) -> at >= below.position }
        return Math.round(above.raw + (at - above.position) * (below.raw - above.raw) / (below.position - above.position))
    }
}
