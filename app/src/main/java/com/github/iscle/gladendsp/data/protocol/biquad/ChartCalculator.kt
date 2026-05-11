package com.github.iscle.gladendsp.data.protocol.biquad

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.Preset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin

/**
 * Port of `Gladen.Six2Eight.ChartCalculation.ChartCalculator` — produces the
 * frequency-response curve shown in the PC app's chart screen.
 *
 * The PC source's 110-point frequency axis is preserved verbatim:
 *
 * ```
 *   indices 0..17    →  10, 15, …, 95 Hz                 (step 5)
 *   indices 18..53   →  100, 125, …, 975 Hz              (step 25)
 *   indices 54..89   →  1000, 1250, …, 9750 Hz           (step 250)
 *   indices 90..109  →  10000, 10500, …, 19500 Hz        (step 500)
 * ```
 *
 * Magnitude math (also matching the PC source's exact formula):
 *
 *  - The device's biquad form is `H(z) = B(z) / (1 - a1·z⁻¹ - a2·z⁻²)` — note
 *    the **minus signs** on the denominator, the opposite sign convention from
 *    the RBJ cookbook. [BiQuadCalculator.calculateCoefficients] already returns
 *    coefficients in this convention.
 *  - For each enabled filter we add `20·log10(|H(e^jω)|)` to the channel's
 *    cumulative magnitude (working in the log domain so cascaded filters sum).
 *  - The channel's gain (mute aside) is subtracted as `rawLevel / 2` dB —
 *    matches the C# `gainLevel.GetValue(channel) / 2`.
 *  - For the 6to8V8 variant we add a constant +6 dB to every point.
 */
class ChartCalculator(val sampleRateHz: Double) {

    /** The 110 frequency points the chart plots, in Hz. */
    val frequencyAxisHz: DoubleArray = buildFrequencyAxis()

    /**
     * Compute the channel's dB response across [frequencyAxisHz] for the given
     * [preset]. The result has the same length as [frequencyAxisHz].
     *
     * Channel `n` (0-indexed) reads from:
     *   - the crossover filters at `preset.filters.pairs[n/2].channelA/B`,
     *   - its EQ bands at `preset.eqs.pairs[n/2].channelA/B`,
     *   - the input-EQ bands at `preset.eqs.pairs[4].channelA` (applies to all),
     *   - its gain at `preset.levels.rawLevels[n]`.
     */
    fun responseForChannel(
        preset: Preset,
        channel: Int,
        is6to8V8: Boolean = false,
    ): DoubleArray {
        require(channel in 0 until 8) { "channel $channel out of range" }
        val pair = channel / 2
        val pairSelection = channel % 2

        val crossovers = preset.filters.pairs.getOrNull(pair)?.let {
            if (pairSelection == 0) it.channelA else it.channelB
        }.orEmpty()
        val eqBands = preset.eqs.pairs.getOrNull(pair)?.let {
            if (pairSelection == 0) it.channelA else it.channelB
        }.orEmpty()
        val inputEqBands = preset.eqs.pairs.getOrNull(INPUT_EQ_PAIR)?.channelA.orEmpty()

        val gainDbBias = -preset.levels.rawLevels[channel] / 2.0
        val constantBias = if (is6to8V8) 6.0 else 0.0

        val out = DoubleArray(frequencyAxisHz.size)
        for (i in frequencyAxisHz.indices) {
            val f = frequencyAxisHz[i]
            var db = 0.0
            for (filter in crossovers) {
                if (filter.enabled) db += magnitudeDb(filter, f)
            }
            for (band in eqBands) {
                if (band.enabled) db += eqMagnitudeDb(band, f)
            }
            for (band in inputEqBands) {
                if (band.enabled) db += eqMagnitudeDb(band, f)
            }
            out[i] = db + gainDbBias + constantBias
        }
        return out
    }

    /**
     * Magnitude in dB at [frequencyHz] for one [BiQuadFilter].
     *
     * Coefficients are computed using the filter's **center / cutoff frequency**
     * (`filter.frequencyHz`) — that fixes the filter shape — and the resulting
     * transfer function is then evaluated at [frequencyHz] for the chart sweep.
     */
    fun magnitudeDb(filter: BiQuadFilter, frequencyHz: Double): Double {
        val calc = BiQuadCalculator(sampleRateHz)
        val type =
            BiQuadCalculator.resolveCalculatorType(filter.type, filter.slewRate) ?: return 0.0
        val coefficients = calc.calculateCoefficients(
            type,
            filter.gainDb,
            filter.frequencyHz.toDouble().coerceAtLeast(1.0),
            filter.q,
        )
        return responseDbAt(coefficients, frequencyHz)
    }

    /** Magnitude in dB at [frequencyHz] for one [EqBand] (always a Peak). */
    fun eqMagnitudeDb(band: EqBand, frequencyHz: Double): Double {
        val calc = BiQuadCalculator(sampleRateHz)
        val coefficients = calc.calculateCoefficients(
            BiQuadCalculator.FilterType.Peak,
            band.gainDb,
            band.frequencyHz.toDouble().coerceAtLeast(1.0),
            band.q,
        )
        return responseDbAt(coefficients, frequencyHz)
    }

    /**
     * Evaluate `|H(e^jω)|` in dB for the given five coefficients
     * `[b0, b1, b2, a1, a2]` at the given frequency.
     *
     * Implements the same complex-number math as the C# source. We work with
     * `ω = -2πf/fs` (negative to match the PC source) and form
     * the complex numerator and denominator, then divide.
     */
    private fun responseDbAt(coefficients: DoubleArray, frequencyHz: Double): Double {
        val b0 = coefficients[0]
        val b1 = coefficients[1]
        val b2 = coefficients[2]
        val a1 = coefficients[3]
        val a2 = coefficients[4]

        val omega = -2.0 * PI * (frequencyHz / sampleRateHz)
        val twoOmega = 2.0 * omega
        val cosW = cos(omega)
        val sinW = sin(omega)
        val cos2W = cos(twoOmega)
        val sin2W = sin(twoOmega)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = b1 * sinW + b2 * sin2W
        val denRe = 1.0 - a1 * cosW - a2 * cos2W
        val denIm = -a1 * sinW - a2 * sin2W

        val denMagSq = denRe * denRe + denIm * denIm
        if (denMagSq == 0.0) return 0.0
        val hRe = (numRe * denRe + numIm * denIm) / denMagSq
        val hIm = (numIm * denRe - numRe * denIm) / denMagSq
        val magnitude = kotlin.math.sqrt(hRe * hRe + hIm * hIm)
        return if (magnitude == 0.0) 0.0 else 20.0 * log10(magnitude)
    }

    companion object {
        /** Number of frequency points on the chart (matches the PC app). */
        const val POINT_COUNT = 110

        /** Index of the input-EQ entry within [Preset.EqBank.pairs]. */
        private const val INPUT_EQ_PAIR = 4

        private fun buildFrequencyAxis(): DoubleArray = DoubleArray(POINT_COUNT) { i ->
            when {
                i < 18 -> (i * 5 + 10).toDouble()
                i < 54 -> ((i - 18) * 25 + 100).toDouble()
                i < 90 -> ((i - 54) * 250 + 1000).toDouble()
                else -> ((i - 90) * 500 + 10_000).toDouble()
            }
        }

        /** Natural log of 10, exposed for unit tests that compute expected dB manually. */
        val LN_10: Double = ln(10.0)
    }
}
