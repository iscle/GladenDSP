package com.github.iscle.gladendsp.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseSettingsTest {

    @Test fun `default has nothing inverted`() {
        val p = PhaseSettings()
        for (ch in 0 until PhaseSettings.CHANNEL_COUNT) {
            assertFalse(p.isInverted(ch))
        }
    }

    @Test fun `flipping a single channel`() {
        val p = PhaseSettings().withChannel(3, true)
        assertTrue(p.isInverted(3))
        for (ch in 0 until PhaseSettings.CHANNEL_COUNT) {
            if (ch != 3) assertFalse("ch $ch should be off", p.isInverted(ch))
        }
        assertEquals(0x08, p.invertMask)
    }

    @Test fun `flip is idempotent under the same value`() {
        val a = PhaseSettings().withChannel(2, true).withChannel(2, true)
        val b = PhaseSettings().withChannel(2, true)
        assertEquals(b, a)
    }

    @Test fun `clearing returns the bit to zero`() {
        val cleared = PhaseSettings(invertMask = 0xFF).withChannel(0, false)
        assertEquals(0xFE, cleared.invertMask)
        assertFalse(cleared.isInverted(0))
    }
}
