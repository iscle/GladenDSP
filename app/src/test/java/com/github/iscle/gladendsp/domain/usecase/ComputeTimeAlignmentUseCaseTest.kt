package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputeTimeAlignmentUseCaseTest {

    private val compute = ComputeTimeAlignmentUseCase()

    @Test fun `farthest channel is the reference at 0 units`() {
        val out = compute(intArrayOf(1000, 2000, 1500, 3000, 500, 800, 2500, 1200))
        // Channel 3 has the max distance — its delay is zero.
        assertEquals(0, out.unitsPerChannel[3])
        // Channel 0 needs 2000 mm of "extra path" to match channel 3.
        assertEquals(TimeDelaySettings.unitsFromMillimetres(2000.0), out.unitsPerChannel[0])
        // Channel 1: 1000 mm extra.
        assertEquals(TimeDelaySettings.unitsFromMillimetres(1000.0), out.unitsPerChannel[1])
        // Channel 4 is the closest at 500 mm → 2500 mm extra.
        assertEquals(TimeDelaySettings.unitsFromMillimetres(2500.0), out.unitsPerChannel[4])
    }

    @Test fun `zero distances stay zero (unmeasured channels untouched)`() {
        val out = compute(IntArray(8))
        for (v in out.unitsPerChannel) assertEquals(0, v)
    }

    @Test fun `equal distances produce equal zero delays`() {
        val out = compute(IntArray(8) { 1000 })
        for (v in out.unitsPerChannel) assertEquals(0, v)
    }

    @Test fun `unitsFromMillimetres rounds within 1 unit of ground truth`() {
        // 343 mm at speed of sound = 1 ms = 48 units (at 48 kHz).
        val units = TimeDelaySettings.unitsFromMillimetres(343.0)
        assertTrue("expected ≈ 48 units, got $units", units in 47..49)
    }

    @Test fun `cm to mm rounds correctly`() {
        assertEquals(0, compute.cmToMm(0.0))
        assertEquals(100, compute.cmToMm(10.0))
        assertEquals(105, compute.cmToMm(10.5))
        assertEquals(0, compute.cmToMm(-5.0))
    }

    @Test fun `inches to mm rounds to nearest`() {
        assertEquals(254, compute.inchesToMm(10.0))
        assertEquals(25, compute.inchesToMm(1.0))
    }
}
