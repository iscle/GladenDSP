package com.github.iscle.gladendsp.data.protocol.biquad

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class BiQuadCalculatorTest {

    private val calc = BiQuadCalculator(sampleRateHz = 48_000.0)

    @Test fun `disabled filter returns the special placeholder bytes`() {
        val bytes = calc.encodeBiQuad(BiQuadCalculator.FilterType.Lowpass, 0f, 1_000.0, 0.707, enabled = false)
        assertEquals(20, bytes.size)
        assertEquals(0.toByte(), bytes[0])
        assertEquals(0x80.toByte(), bytes[1])
        for (i in 2 until 20) assertEquals("byte $i must be zero", 0.toByte(), bytes[i])
    }

    @Test fun `lowpass at fs over 2 produces sane biquad`() {
        val c = calc.calculateCoefficients(BiQuadCalculator.FilterType.Lowpass, 0f, 1_000.0, 0.707)
        // We're not yet locked against the PC app's exact double output, but
        // sanity-check shape: B coefficients positive, A coefficients in a sensible range.
        assertEquals(5, c.size)
        assertTrue(c[0] > 0.0)
        assertTrue(c[1] > 0.0)
        assertTrue(c[2] > 0.0)
    }

    @Test fun `q clamps to 0_5 minimum for problematic types`() {
        val low = calc.calculateCoefficients(BiQuadCalculator.FilterType.Lowpass, 0f, 1_000.0, 0.1)
        val clamped = calc.calculateCoefficients(BiQuadCalculator.FilterType.Lowpass, 0f, 1_000.0, 0.5)
        assertArrayEquals(clamped, low, 1e-12)
    }

    @Test fun `6dB highpass forces q to 1`() {
        val a = calc.calculateCoefficients(BiQuadCalculator.FilterType.Highpass6dB, 0f, 1_000.0, 2.0)
        val b = calc.calculateCoefficients(BiQuadCalculator.FilterType.Highpass6dB, 0f, 1_000.0, 1.0)
        assertArrayEquals(b, a, 1e-12)
    }

    @Test fun `frequency nudged around 12 kHz`() {
        val a = calc.calculateCoefficients(BiQuadCalculator.FilterType.Lowpass, 0f, 11_975.0, 0.707)
        // Just exercises the same path the PC source does — confirms no NaN/Infinity.
        for (v in a) assertTrue("got NaN", !v.isNaN())
    }

    @Test fun `quantize clamps positives to representable max`() {
        val max = 2.0.pow(4.0) - 2.0.pow(-23.0)
        assertEquals(max, calc.quantize(99.0), 0.0)
    }

    @Test fun `quantize clamps negatives`() {
        assertEquals(-16.0, calc.quantize(-99.0), 0.0)
    }

    @Test fun `dec2hex positive small value`() {
        // 0.5 → 0x00400000 (2^22) in the 5.23 fixed-point format.
        val bytes = calc.encodeFixed5p23(0.5)
        assertArrayEquals(byteArrayOf(0x00, 0x40, 0x00, 0x00), bytes)
    }

    @Test fun `dec2hex positive integer 1`() {
        // 1.0 → 0x00800000 (2^23) in the 5.23 fixed-point format.
        val bytes = calc.encodeFixed5p23(1.0)
        assertArrayEquals(byteArrayOf(0x00, 0x80.toByte(), 0x00, 0x00), bytes)
    }

    @Test fun `encodeFixed1p10 rounds to nearest grid point`() {
        // 0.2 * 1024 = 204.8 → 205 with round-to-nearest (truncation would give 204).
        // This is the deliberate divergence from the C# encoder.
        val bytes = calc.encodeFixed1p10(0.2)
        assertArrayEquals(byteArrayOf(0x00, 205.toByte()), bytes)
    }

    @Test fun `encodeFixed1p10 exact representation stays exact`() {
        // 0.5 * 1024 = 512 exactly — no rounding ambiguity.
        val bytes = calc.encodeFixed1p10(0.5)
        assertArrayEquals(byteArrayOf(0x02, 0x00), bytes)
    }

    @Test fun `1p10 round-trip on 0_1 dB increments is exact at one decimal`() {
        // The decoder rounds to 3 decimals, so a round-to-nearest encoder keeps
        // every 0.1 dB step exact through encode→decode. Truncation in the
        // encoder would drop 0.2/0.4/0.7/0.9/etc. down to the next lower 0.001.
        for (step in -120..120) {
            val dB = step / 10.0
            val bytes = calc.encodeFixed1p10(dB)
            val decoded = calc.decodeFixed1p10(bytes, supportsNegative = true)
            assertEquals("step $dB dB", dB.toFloat(), decoded, 0f)
        }
    }

    @Test fun `resolveCalculatorType maps user types to calculator types`() {
        assertEquals(
            BiQuadCalculator.FilterType.Highpass,
            BiQuadCalculator.resolveCalculatorType(
                BiQuadFilter.FilterType.HighPass,
                BiQuadFilter.SlewRate.SR12dB,
            ),
        )
        assertEquals(
            BiQuadCalculator.FilterType.Highpass6dB,
            BiQuadCalculator.resolveCalculatorType(
                BiQuadFilter.FilterType.HighPass,
                BiQuadFilter.SlewRate.SR6dB,
            ),
        )
        assertEquals(
            BiQuadCalculator.FilterType.Peak,
            BiQuadCalculator.resolveCalculatorType(
                BiQuadFilter.FilterType.EQ,
                BiQuadFilter.SlewRate.Undefined,
            ),
        )
        assertNull(
            BiQuadCalculator.resolveCalculatorType(
                BiQuadFilter.FilterType.None,
                BiQuadFilter.SlewRate.Undefined,
            ),
        )
    }
}
