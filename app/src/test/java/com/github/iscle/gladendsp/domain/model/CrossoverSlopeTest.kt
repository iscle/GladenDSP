package com.github.iscle.gladendsp.domain.model

import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.HighPass
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.LowPass
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.Notch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrossoverSlopeTest {

    private val empty = List(4) { BiQuadFilter() }

    @Test fun `a slope takes the first free slots and keeps other filters`() {
        val notch = BiQuadFilter.of(Notch)
        val slots = listOf(notch) + empty.drop(1)
        val result = slots.withCrossover(HighPass, 80, CrossoverSlope.LinkwitzRiley24)!!
        assertEquals(notch, result[0])
        assertEquals(listOf(true, true, false), result.drop(1).map { it.enabled })
        assertEquals(listOf(80, 80), result.subList(1, 3).map { it.frequencyHz })
    }

    @Test fun `changing the slope replaces the old one`() {
        val steep = empty.withCrossover(LowPass, 80, CrossoverSlope.Butterworth24)!!
        val shallow = steep.withCrossover(LowPass, 100, CrossoverSlope.Butterworth6)!!
        assertEquals(1, shallow.count { it.enabled })
        assertEquals(CrossoverAlignment.Butterworth6, shallow.first { it.enabled }.alignment)
    }

    @Test fun `there is no room for a slope when the slots are taken`() {
        val full = empty.map { BiQuadFilter.of(Notch) }
        assertNull(full.withCrossover(HighPass, 80, CrossoverSlope.Butterworth6))
        assertNull(full.drop(1).plus(BiQuadFilter()).withCrossover(HighPass, 80, CrossoverSlope.LinkwitzRiley24))
    }

    @Test fun `a notch is described by its bandwidth`() {
        val notch = BiQuadFilter.of(Notch).copy(frequencyHz = 1_000).withBandwidth(50)
        assertEquals(20.0, notch.q, 0.0)
        assertEquals(50, notch.bandwidthHz)
        assertEquals("widest possible", 0.5, notch.withBandwidth(500).copy(frequencyHz = 100).withBandwidth(500).q, 0.0)
        assertEquals("narrowest possible", 120.0, notch.withBandwidth(1).q, 0.0)
    }
}
