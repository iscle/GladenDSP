package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.PresetSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusByteTest {

    @Test fun `preset bits round-trip`() {
        for (slot in PresetSlot.entries) {
            val byte = StatusByte(slot)
            assertEquals(slot, byte.preset())
            assertEquals(slot.wireValue, byte.asInt and StatusByte.PRESET_MASK)
        }
    }

    @Test fun `flag setters compose without clobbering preset bits`() {
        val byte = StatusByte(PresetSlot.Preset3)
            .withReadRequest(true)
            .withRawData(true)
            .withEepromWrite(true)
            .withMixerVolume(true)

        assertEquals(PresetSlot.Preset3, byte.preset())
        assertTrue(byte.isReadRequest())
        assertTrue(byte.isRawData())
        assertTrue(byte.isEepromWrite())
        assertTrue(byte.isMixerVolume())
    }

    @Test fun `flags clear independently`() {
        val byte = StatusByte(PresetSlot.Preset2)
            .withReadRequest(true)
            .withReadRequest(false)

        assertFalse(byte.isReadRequest())
        assertEquals(PresetSlot.Preset2, byte.preset())
    }

    @Test fun `bit values match the Windows source`() {
        // From StatusByteCalculation.cs:
        //   bit 3 (0x08) mixer volume
        //   bit 4 (0x10) read data
        //   bit 5 (0x20) raw data
        //   bit 6 (0x40) eeprom write
        assertEquals(0x08, StatusByte.MIXER_VOLUME)
        assertEquals(0x10, StatusByte.READ_DATA)
        assertEquals(0x20, StatusByte.RAW_DATA)
        assertEquals(0x40, StatusByte.EEPROM_WRITE)
    }
}
