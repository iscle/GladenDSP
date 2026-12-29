package com.github.iscle.gladendsp.domain.dsp

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.SlewRate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The coefficients `[b0, b1, b2, a1, a2]` that make a DSP section behave like
 * this filter. Port of `Gladen.Core.Helper.BiQuadCalculator`.
 *
 * These are the RBJ cookbook formulas with the denominator signs flipped: the
 * processor computes `H(z) = (b0 + b1·z⁻¹ + b2·z⁻²) / (1 − a1·z⁻¹ − a2·z⁻²)`.
 */
fun BiQuadFilter.coefficients(sampleRateHz: Double): DoubleArray {
    val omega = 2.0 * PI * (settableFrequency(frequencyHz) / sampleRateHz)
    val sinW = sin(omega)
    val cosW = cos(omega)
    val firstOrder = isCrossover && slewRate == SlewRate.SR6dB
    val alpha = when {
        firstOrder -> sinW / 2.0
        isShelf -> 0.0
        else -> sinW / (2.0 * q.coerceAtLeast(MIN_Q))
    }
    val a = 10.0.pow(gainDb / 40.0)

    return when (type) {
        FilterType.LowPass -> if (firstOrder) {
            section(alpha, alpha, 0.0, 1.0 + alpha, 1.0 - alpha, 0.0)
        } else {
            section((1.0 - cosW) * 0.5, 1.0 - cosW, (1.0 - cosW) * 0.5, 1.0 + alpha, 2.0 * cosW, alpha - 1.0)
        }

        FilterType.HighPass -> if (firstOrder) {
            section(1.0, -1.0, 0.0, 1.0 + alpha, 1.0 - alpha, 0.0)
        } else {
            section((1.0 + cosW) * 0.5, -(cosW + 1.0), (1.0 + cosW) * 0.5, 1.0 + alpha, 2.0 * cosW, alpha - 1.0)
        }

        FilterType.BandPass -> section(alpha, 0.0, -alpha, 1.0 + alpha, 2.0 * cosW, alpha - 1.0)

        FilterType.Notch -> section(1.0, -2.0 * cosW, 1.0, 1.0 + alpha, 2.0 * cosW, alpha - 1.0)

        FilterType.EQ -> section(
            1.0 + alpha * a, -2.0 * cosW, 1.0 - alpha * a,
            1.0 + alpha / a, 2.0 * cosW, alpha / a - 1.0,
        )

        FilterType.LowShelf -> {
            val beta = sqrt(a) / q * sinW
            section(
                a * (a + 1.0 - (a - 1.0) * cosW + beta),
                2.0 * a * (a - 1.0 - (a + 1.0) * cosW),
                a * (a + 1.0 - (a - 1.0) * cosW - beta),
                a + 1.0 + (a - 1.0) * cosW + beta,
                2.0 * (a - 1.0 + (a + 1.0) * cosW),
                -(a + 1.0 + (a - 1.0) * cosW - beta),
            )
        }

        FilterType.HighShelf -> {
            val beta = sqrt(a) / q * sinW
            section(
                a * (a + 1.0 + (a - 1.0) * cosW + beta),
                -2.0 * a * (a - 1.0 + (a + 1.0) * cosW),
                a * (a + 1.0 + (a - 1.0) * cosW - beta),
                a + 1.0 - (a - 1.0) * cosW + beta,
                -2.0 * (a - 1.0 - (a + 1.0) * cosW),
                -(a + 1.0 - (a - 1.0) * cosW - beta),
            )
        }
    }
}

private fun section(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
    doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

/** The Windows app keeps filters 50 Hz away from 12 kHz, a quarter of the 48 kHz rate. */
private fun settableFrequency(hz: Int): Double = when (hz) {
    in 11_950..11_999 -> 11_950.0
    in 12_000..12_049 -> 12_050.0
    else -> hz.toDouble()
}

private const val MIN_Q = 0.5
