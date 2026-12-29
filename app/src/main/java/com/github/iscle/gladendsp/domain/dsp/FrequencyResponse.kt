package com.github.iscle.gladendsp.domain.dsp

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * Computes the curves of the response graphs, as
 * `Gladen.Six2Eight.ChartCalculation.ChartCalculator` does.
 *
 * @param frequenciesHz points to evaluate; build it once, it caches the trigonometry.
 */
class FrequencyResponse(private val sampleRateHz: Double, val frequenciesHz: DoubleArray) {

    private val angles = DoubleArray(frequenciesHz.size) { -2.0 * PI * frequenciesHz[it] / sampleRateHz }
    private val cos1 = DoubleArray(angles.size) { cos(angles[it]) }
    private val sin1 = DoubleArray(angles.size) { sin(angles[it]) }
    private val cos2 = DoubleArray(angles.size) { cos(2 * angles[it]) }
    private val sin2 = DoubleArray(angles.size) { sin(2 * angles[it]) }

    /** What [channel] plays, in dB: input equalizer, crossover, equalizer and level. */
    fun ofChannel(preset: Preset, model: DspModel, channel: Int): DoubleArray {
        val pair = ChannelLayout.pairOf(channel)
        val side = ChannelLayout.sideOf(channel)
        val inputEq = if (model.hasInputEq) preset.eq(ChannelLayout.INPUT_EQ_PAIR, 0) else emptyList()
        val sections = preset.filters(pair, side) + (preset.eq(pair, side) + inputEq).map { it.toBiQuad() }
        val level = model.levelDb(preset.levels.rawLevels[channel])
        return of(sections).also { curve -> for (i in curve.indices) curve[i] += level }
    }

    /** Combined response of the enabled [sections] in dB. */
    fun of(sections: List<BiQuadFilter>): DoubleArray {
        val sum = DoubleArray(frequenciesHz.size)
        for (section in sections) {
            if (!section.enabled || section.isTransparent) continue
            val (b0, b1, b2, a1, a2) = section.coefficients(sampleRateHz)
            for (i in sum.indices) {
                val num = (b0 + b1 * cos1[i] + b2 * cos2[i]).pow(2) + (b1 * sin1[i] + b2 * sin2[i]).pow(2)
                val den = (1.0 - a1 * cos1[i] - a2 * cos2[i]).pow(2) + (a1 * sin1[i] + a2 * sin2[i]).pow(2)
                sum[i] += 10.0 * log10((num / den).coerceAtLeast(SILENCE))
            }
        }
        return sum
    }

    private val BiQuadFilter.isTransparent: Boolean
        get() = gainDb == 0f && (type == BiQuadFilter.FilterType.EQ || isShelf)

    companion object {
        /** Keeps the bottom of a notch finite. */
        private const val SILENCE = 1e-20

        /** [count] frequencies from [from] to [to], evenly spaced on a logarithmic axis. */
        fun logAxis(count: Int, from: Double = 20.0, to: Double = 20_000.0): DoubleArray =
            DoubleArray(count) { from * (to / from).pow(it / (count - 1.0)) }
    }
}
