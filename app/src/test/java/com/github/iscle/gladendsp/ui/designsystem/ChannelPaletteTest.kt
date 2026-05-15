package com.github.iscle.gladendsp.ui.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Every per-channel UI element (chart legend, EQ curve, levels rows…) must
 * pick the *same* color for the same channel — the legend would otherwise
 * lie about which curve is which. That contract is encoded as one shared
 * function on purpose; this test pins it.
 */
class ChannelPaletteTest {

    @Test fun `each of the 8 channels gets a distinct color`() {
        val seen = (0 until 8).map { colorForChannel(it) }
        assertEquals("expected 8 unique channel colors", 8, seen.toSet().size)
    }

    @Test fun `channel index wraps modulo the palette size`() {
        // Channel 8 should land on channel 0's color (palette has 8 entries).
        assertEquals(colorForChannel(0), colorForChannel(8))
        assertEquals(colorForChannel(3), colorForChannel(11))
    }

    @Test fun `negative channel indices still produce a valid color`() {
        // We use `mod` (not `%`) so the result is always non-negative.
        assertEquals(colorForChannel(7), colorForChannel(-1))
        assertEquals(colorForChannel(0), colorForChannel(-8))
    }

    @Test fun `channel 0 differs from its neighbours`() {
        // A trivial regression guard: if someone collapses the palette into
        // a single color, this fails immediately.
        assertNotEquals(colorForChannel(0), colorForChannel(1))
        assertNotEquals(colorForChannel(1), colorForChannel(2))
    }
}
