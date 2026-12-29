package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.domain.dsp.coefficients
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * The fixed-point formats of `Gladen.Core.Helper.BiQuadCalculator`.
 *
 * The signal path runs on 28-bit coefficients in 5.23 format; the readable
 * parameters next to them use a 16-bit 6.10 format.
 */
internal object BiQuadEncoder {

    const val COEFFICIENT_BYTES = 20

    /** Five 4-byte coefficients. A section that is off passes the signal through: b0 = 1. */
    fun encodeCoefficients(filter: BiQuadFilter, sampleRateHz: Double): ByteArray {
        val out = ByteArray(COEFFICIENT_BYTES)
        if (!filter.enabled) {
            out[1] = 0x80.toByte()
            return out
        }
        filter.coefficients(sampleRateHz).forEachIndexed { i, value -> encode5p23(value).copyInto(out, i * 4) }
        return out
    }

    /**
     * Truncated magnitude and, for negative values, two's complement in 28 bits
     * (the top nibble stays zero).
     */
    fun encode5p23(value: Double): ByteArray {
        val magnitude = (abs(value).coerceAtMost(LIMIT_5P23) * 2.0.pow(23)).toInt()
        val raw = if (value < 0) (magnitude - 1).inv() and 0x0FFF_FFFF else magnitude
        return ByteArray(4) { (raw shr (24 - 8 * it)).toByte() }
    }

    /**
     * Sign-extended 6.10; negative values are inverted without the usual +1.
     *
     * The Windows app truncates here, which turns 0.2 dB into 0.199 dB. We round to
     * the nearest step so that the values read back as they were entered.
     */
    fun encode6p10(value: Double): ByteArray {
        val magnitude = (abs(value) * 1024.0).roundToInt()
        val raw = if (value < 0) magnitude.inv() else magnitude
        return byteArrayOf((raw shr 8).toByte(), raw.toByte())
    }

    /** Inverse of [encode6p10], rounded to the three decimals the Windows app shows. */
    fun decode6p10(high: Byte, low: Byte, signed: Boolean): Double {
        val raw = ((high.toInt() and 0xFF) shl 8) or (low.toInt() and 0xFF)
        val negative = signed && raw and 0x8000 != 0
        val magnitude = if (negative) raw.inv() and 0x7FFF else raw
        val value = (magnitude / 1024.0 * 1000.0).roundToLong() / 1000.0
        return if (negative) -value else value
    }

    private val LIMIT_5P23 = 16.0 - 2.0.pow(-23)
}
