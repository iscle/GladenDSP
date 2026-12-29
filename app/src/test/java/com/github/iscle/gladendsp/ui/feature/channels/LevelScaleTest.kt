package com.github.iscle.gladendsp.ui.feature.channels

import com.github.iscle.gladendsp.domain.model.LevelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelScaleTest {

    @Test fun `every level has its own place on the fader`() {
        for (raw in LevelSettings.RAW_RANGE) assertEquals(raw, LevelScale.raw(LevelScale.position(raw)))
    }

    @Test fun `up is louder and half way is minus 20 dB`() {
        assertEquals(1f, LevelScale.position(0))
        assertEquals(0.5f, LevelScale.position(40))
        assertEquals(0f, LevelScale.position(254))
        assertTrue(LevelSettings.RAW_RANGE.zipWithNext().all { (a, b) -> LevelScale.position(a) > LevelScale.position(b) })
    }
}
