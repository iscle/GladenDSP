package com.github.iscle.gladendsp.data.protocol.codec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilterComponentIndexTest {

    @Test fun `crossover filter indexes for pair 0`() {
        // 5 per channel; pair 0 occupies 1..10.
        assertEquals(1, FilterComponentIndex.forFilter(0, 0, 0))
        assertEquals(5, FilterComponentIndex.forFilter(0, 0, 4))
        assertEquals(6, FilterComponentIndex.forFilter(0, 1, 0))
        assertEquals(10, FilterComponentIndex.forFilter(0, 1, 4))
    }

    @Test fun `crossover filter indexes for pair 2 (4 per channel)`() {
        assertEquals(21, FilterComponentIndex.forFilter(2, 0, 0))
        assertEquals(24, FilterComponentIndex.forFilter(2, 0, 3))
        assertEquals(25, FilterComponentIndex.forFilter(2, 1, 0))
        assertEquals(28, FilterComponentIndex.forFilter(2, 1, 3))
    }

    @Test fun `EQ band indexes for pair 0 (30 per channel)`() {
        assertEquals(37, FilterComponentIndex.forEqBand(0, 0, 0))
        assertEquals(66, FilterComponentIndex.forEqBand(0, 0, 29))
        assertEquals(67, FilterComponentIndex.forEqBand(0, 1, 0))
        assertEquals(96, FilterComponentIndex.forEqBand(0, 1, 29))
    }

    @Test fun `EQ band indexes for pair 2 (9 per channel)`() {
        assertEquals(147, FilterComponentIndex.forEqBand(2, 0, 0))
        assertEquals(155, FilterComponentIndex.forEqBand(2, 0, 8))
        assertEquals(156, FilterComponentIndex.forEqBand(2, 1, 0))
        assertEquals(164, FilterComponentIndex.forEqBand(2, 1, 8))
    }

    @Test fun `input EQ bands occupy 183-191`() {
        assertEquals(183, FilterComponentIndex.forInputEqBand(0))
        assertEquals(191, FilterComponentIndex.forInputEqBand(8))
    }

    @Test fun `describe inverts forFilter`() {
        for (pair in 0..3) {
            for (pairSel in 0..1) {
                val perCh = FilterComponentIndex.filtersPerChannel(pair)
                for (slot in 0 until perCh) {
                    val idx = FilterComponentIndex.forFilter(pair, pairSel, slot)
                    val described = FilterComponentIndex.describe(idx)
                    assertEquals(FilterComponentIndex.Kind.CrossoverFilter, described?.kind)
                    assertEquals(pair, described?.pair)
                    assertEquals(pairSel, described?.pairSelection)
                    assertEquals(slot, described?.slot)
                }
            }
        }
    }

    @Test fun `describe inverts forEqBand`() {
        for (pair in 0..3) {
            for (pairSel in 0..1) {
                val perCh = FilterComponentIndex.eqBandsPerChannel(pair)
                for (slot in 0 until perCh) {
                    val idx = FilterComponentIndex.forEqBand(pair, pairSel, slot)
                    val described = FilterComponentIndex.describe(idx)
                    assertEquals(FilterComponentIndex.Kind.EqBand, described?.kind)
                    assertEquals(pair, described?.pair)
                    assertEquals(pairSel, described?.pairSelection)
                    assertEquals(slot, described?.slot)
                }
            }
        }
    }

    @Test fun `describe returns null for out-of-range`() {
        assertNull(FilterComponentIndex.describe(0))
        assertNull(FilterComponentIndex.describe(192))
        assertNull(FilterComponentIndex.describe(255))
    }
}
