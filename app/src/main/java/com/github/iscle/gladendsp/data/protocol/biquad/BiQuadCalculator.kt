package com.github.iscle.gladendsp.data.protocol.biquad

import com.github.iscle.gladendsp.data.protocol.biquad.BiQuadCalculator.Companion.resolveCalculatorType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Port of `Gladen.Core.Helper.BiQuadCalculator`.
 *
 * The DSP expects each filter section as five coefficients (B0, B1, B2, A1, A2)
 * packed into 20 bytes — each coefficient is a 28-bit two's-complement fixed-point
 * value (5 integer bits + 23 fractional bits) stored big-endian in 4 bytes, with
 * negative values encoded by setting bit 27 (the high bit of the top nibble) and
 * inverting the lower 27 bits.
 *
 * The math is the textbook RBJ cookbook biquad with the same edge-case handling
 * as the PC source: clamp Q ≥ 0.5 for peak/lowpass/highpass/bandpass/notch,
 * force Q=1 for the 6 dB single-pole shelves, nudge frequencies away from
 * `[11950, 12050)` (where the C# code did the same to dodge a numerical glitch).
 *
 * Note the calculator's [FilterType] is independent from
 * [com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType] — the user-
 * facing filter type plus the slew-rate selector are translated to one of these
 * values by [resolveCalculatorType].
 */
class BiQuadCalculator(val sampleRateHz: Double) {

    enum class FilterType {
        Peak,
        AllpassSingle,
        AllpassDouble,
        Bandpass,
        Lowpass,
        Lowpass6dB,
        Highpass,
        Highpass6dB,
        Lowshelf,
        Highshelf,
        Notch,
    }

    /**
     * Encode one filter section as the 20-byte payload the DSP expects.
     *
     * A disabled filter is encoded as all-zeroes with byte 1 set to 0x80 —
     * matches the PC source so the device sees an unchanged "no filter" section.
     */
    fun encodeBiQuad(
        type: FilterType,
        gainDb: Float,
        frequencyHz: Double,
        q: Double,
        enabled: Boolean,
    ): ByteArray {
        val out = ByteArray(20)
        if (!enabled) {
            out[1] = 0x80.toByte()
            return out
        }

        val freq = nudgeFrequency(frequencyHz)
        val coefficients = calculateCoefficients(type, gainDb, freq, q)
        for (i in coefficients.indices) {
            val bytes = encodeFixed5p23(quantize(coefficients[i]))
            for (b in 0 until 4) out[i * 4 + b] = bytes[b]
        }
        return out
    }

    /**
     * Raw coefficient calculation — exposed for chart math and unit tests.
     * Returns `[B0, B1, B2, A1, A2]` (the cookbook a0-normalized form).
     */
    fun calculateCoefficients(
        type: FilterType,
        gainDb: Float,
        freqHz: Double,
        qIn: Double,
    ): DoubleArray {
        var q = qIn
        if (q < 0.5) {
            when (type) {
                FilterType.Peak, FilterType.Bandpass, FilterType.Lowpass,
                FilterType.Highpass, FilterType.Notch -> q = 0.5

                else -> {}
            }
        }
        if ((type == FilterType.Highpass6dB || type == FilterType.Lowpass6dB) && q != 1.0) {
            q = 1.0
        }

        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * (freqHz / sampleRateHz)
        val sinOmega = sin(omega)
        val cosOmega = cos(omega)
        val alpha = sinOmega / (2.0 * q)
        val beta = sqrt(a) / q
        val em = exp(-omega)

        val raw = DoubleArray(6) // [b0, b1, b2, a0, a1, a2]
        when (type) {
            FilterType.Peak -> {
                raw[0] = 1.0 + alpha * a
                raw[1] = -2.0 * cosOmega
                raw[2] = 1.0 - alpha * a
                raw[3] = 1.0 + alpha / a
                raw[4] = 2.0 * cosOmega
                raw[5] = alpha / a - 1.0
            }

            FilterType.AllpassSingle -> {
                raw[0] = em
                raw[1] = -1.0
                raw[2] = 0.0
                raw[3] = 1.0
                raw[4] = em
                raw[5] = 0.0
            }

            FilterType.AllpassDouble -> {
                raw[0] = 1.0 - sinOmega
                raw[1] = -2.0 * cosOmega
                raw[2] = 1.0 + sinOmega
                raw[3] = 1.0 + sinOmega
                raw[4] = 2.0 * cosOmega
                raw[5] = sinOmega - 1.0
            }

            FilterType.Bandpass -> {
                raw[0] = alpha
                raw[1] = 0.0
                raw[2] = -alpha
                raw[3] = 1.0 + alpha
                raw[4] = 2.0 * cosOmega
                raw[5] = alpha - 1.0
            }

            FilterType.Lowpass -> {
                raw[0] = (1.0 - cosOmega) * 0.5
                raw[1] = 1.0 - cosOmega
                raw[2] = (1.0 - cosOmega) * 0.5
                raw[3] = 1.0 + alpha
                raw[4] = 2.0 * cosOmega
                raw[5] = alpha - 1.0
            }

            FilterType.Lowpass6dB -> {
                raw[0] = q * alpha
                raw[1] = q * alpha
                raw[2] = 0.0
                raw[3] = 1.0 + alpha
                raw[4] = 1.0 - alpha
                raw[5] = 0.0
            }

            FilterType.Highpass -> {
                raw[0] = (1.0 + cosOmega) * 0.5
                raw[1] = -(cosOmega + 1.0)
                raw[2] = (1.0 + cosOmega) * 0.5
                raw[3] = 1.0 + alpha
                raw[4] = 2.0 * cosOmega
                raw[5] = alpha - 1.0
            }

            FilterType.Highpass6dB -> {
                raw[0] = 1.0
                raw[1] = -1.0
                raw[2] = 0.0
                raw[3] = 1.0 + alpha
                raw[4] = 1.0 - alpha
                raw[5] = 0.0
            }

            FilterType.Lowshelf -> {
                raw[0] = a * (a + 1.0 - (a - 1.0) * cosOmega + beta * sinOmega)
                raw[1] = 2.0 * a * (a - 1.0 - (a + 1.0) * cosOmega)
                raw[2] = a * (a + 1.0 - (a - 1.0) * cosOmega - beta * sinOmega)
                raw[3] = a + 1.0 + (a - 1.0) * cosOmega + beta * sinOmega
                raw[4] = 2.0 * (a - 1.0 + (a + 1.0) * cosOmega)
                raw[5] = -(a + 1.0 + (a - 1.0) * cosOmega - beta * sinOmega)
            }

            FilterType.Highshelf -> {
                raw[0] = a * (a + 1.0 + (a - 1.0) * cosOmega + beta * sinOmega)
                raw[1] = -2.0 * a * (a - 1.0 + (a + 1.0) * cosOmega)
                raw[2] = a * (a + 1.0 + (a - 1.0) * cosOmega - beta * sinOmega)
                raw[3] = a + 1.0 - (a - 1.0) * cosOmega + beta * sinOmega
                raw[4] = -2.0 * (a - 1.0 - (a + 1.0) * cosOmega)
                raw[5] = -(a + 1.0 - (a - 1.0) * cosOmega - beta * sinOmega)
            }

            FilterType.Notch -> {
                raw[0] = 1.0
                raw[1] = -2.0 * cosOmega
                raw[2] = 1.0
                raw[3] = 1.0 + alpha
                raw[4] = 2.0 * cosOmega
                raw[5] = -1.0 * (1.0 - alpha)
            }
        }

        val a0 = raw[3]
        return doubleArrayOf(raw[0] / a0, raw[1] / a0, raw[2] / a0, raw[4] / a0, raw[5] / a0)
    }

    /** Clamp [value] to the representable range of the 5.23 fixed-point format. */
    fun quantize(value: Double): Double {
        val maxPositive = 2.0.pow((INTEGER_BITS - 1).toDouble()) -
                2.0.pow(-FRACTION_BITS.toDouble())
        val maxNegative = -2.0.pow((INTEGER_BITS - 1).toDouble())
        return if (value <= 0.0) maxOf(value, maxNegative) else minOf(value, maxPositive)
    }

    /**
     * Encode `value` as a 4-byte 5.23 fixed-point. Negative values are
     * stored as: convert magnitude to positive int, decrement by 1, then
     * invert lower 27 bits and set bit 27 (top nibble's high bit).
     */
    fun encodeFixed5p23(value: Double): ByteArray {
        val out = ByteArray(4)
        val negative = value < 0.0
        val magnitude = if (negative) -value else value
        var raw = (magnitude * 2.0.pow(FRACTION_BITS.toDouble())).toInt()
        if (negative) raw -= 1
        for (i in 0 until 4) out[i] = (raw shr (8 * (3 - i))).toByte()
        if (negative) {
            out[0] = (out[0].toInt().inv() and 0x07).toByte()
            out[0] = (out[0].toInt() or 0x08).toByte()
            out[1] = out[1].toInt().inv().toByte()
            out[2] = out[2].toInt().inv().toByte()
            out[3] = out[3].toInt().inv().toByte()
        }
        return out
    }

    /**
     * Encode the 9-byte "real values" representation the device uses to *describe*
     * a filter (separate from the 20-byte coefficient form). Mirrors
     * `CalculateRealValuesOfBiquads` in the PC source. Used for read-back display
     * and Windows-compat XML export.
     */
    fun encodeRealValues(
        filterTypeOrdinal: Int,
        enabled: Boolean,
        slewRateOrdinal: Int, // -1 → undefined → 254
        qSelectionOrdinal: Int,
        frequencyHz: Int,
        q: Double,
        gainDb: Float,
    ): ByteArray {
        val out = ByteArray(9)
        out[0] = ((filterTypeOrdinal and 0x7F) or (if (enabled) 0x80 else 0x00)).toByte()
        out[1] = if (slewRateOrdinal < 0) 0xFE.toByte() else slewRateOrdinal.toByte()
        out[2] = qSelectionOrdinal.toByte()
        out[3] = (frequencyHz shr 8).toByte()
        out[4] = frequencyHz.toByte()
        val qBytes = encodeFixed1p10(q)
        out[5] = qBytes[0]; out[6] = qBytes[1]
        val gainBytes = encodeFixed1p10(gainDb.toDouble())
        out[7] = gainBytes[0]; out[8] = gainBytes[1]
        return out
    }

    /**
     * Two-byte fixed-point with 10 fractional bits — `Dec2Hex4RealFiltervalue`.
     *
     * Diverges from the PC source on purpose: the C# version truncates with
     * `(int)(dVal * 2^10)`, which loses up to ~1 LSB on every value that doesn't
     * fall on a 1/1024 grid (e.g. 0.2 dB truncates to 0.1992 dB on the wire). We
     * round to nearest instead, so each value lands on its closest representable
     * grid point. The device reads back the same 16 bits either way, so this
     * doesn't break interop — it's strictly a closer encoding of the requested
     * value.
     */
    fun encodeFixed1p10(value: Double): ByteArray {
        val out = ByteArray(2)
        val negative = value < 0.0
        val magnitude = if (negative) -value else value
        val raw = (magnitude * 1024.0).roundToInt() // 2^10
        for (i in 0 until 2) out[i] = (raw shr (8 * (1 - i))).toByte()
        if (negative) {
            out[0] = (out[0].toInt().inv() and 0x7F).toByte()
            out[0] = (out[0].toInt() or 0x80).toByte()
            out[1] = out[1].toInt().inv().toByte()
        }
        return out
    }

    /** Inverse of [encodeFixed1p10]. */
    fun decodeFixed1p10(bytes: ByteArray, supportsNegative: Boolean): Float {
        require(bytes.size == 2)
        val negative = supportsNegative && (bytes[0].toInt() and 0x80) == 0x80
        val b0 = if (negative) (bytes[0].toInt().inv() and 0x7F) else (bytes[0].toInt() and 0xFF)
        val b1 = if (negative) bytes[1].toInt().inv() and 0xFF else bytes[1].toInt() and 0xFF
        val raw = (b0 shl 8) or b1
        val result = ((raw / 1024.0) * 1000.0).roundToLong().toFloat() / 1000f
        return if (negative) -result else result
    }

    private fun nudgeFrequency(freq: Double): Double = when {
        freq in 11_950.0..11_999.99 -> 11_950.0
        freq in 12_000.0..12_049.99 -> 12_050.0
        else -> freq
    }

    companion object {
        const val INTEGER_BITS = 5
        const val FRACTION_BITS = 23

        /**
         * Map the user-facing `(filterType, slewRate)` pair to the calculator's
         * filter type. Ports the resolution implicit in the PC app's
         * `ExtFilters.cs` / `frmFilters.cs`.
         */
        fun resolveCalculatorType(
            userType: com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType,
            slewRate: com.github.iscle.gladendsp.domain.model.BiQuadFilter.SlewRate,
        ): FilterType? = when (userType) {
            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.HighPass ->
                if (slewRate == com.github.iscle.gladendsp.domain.model.BiQuadFilter.SlewRate.SR6dB)
                    FilterType.Highpass6dB else FilterType.Highpass

            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.LowPass ->
                if (slewRate == com.github.iscle.gladendsp.domain.model.BiQuadFilter.SlewRate.SR6dB)
                    FilterType.Lowpass6dB else FilterType.Lowpass

            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.BandPass -> FilterType.Bandpass
            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.Notch -> FilterType.Notch
            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.HighShelf -> FilterType.Highshelf
            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.LowShelf -> FilterType.Lowshelf
            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.EQ -> FilterType.Peak
            com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.None -> null
        }
    }
}
