package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.PresetSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bit values from `StatusByteCalculation.cs`. */
class StatusByteTest {

    @Test fun `the preset takes the two lowest bits`() {
        for (slot in PresetSlot.entries) {
            assertEquals(slot.wireValue, StatusByte(slot).asInt)
            assertEquals(slot, StatusByte((0xFC or slot.wireValue).toByte()).preset())
        }
    }

    @Test fun `a read request sets bit 4 and keeps the preset`() {
        assertEquals(0x12, StatusByte(PresetSlot.Preset3).asReadRequest().asInt)
    }

    @Test fun `volume adaption is bit 3`() {
        assertTrue(StatusByte(0x08).isMixerVolume())
        assertFalse(StatusByte(0xF7.toByte()).isMixerVolume())
    }
}
