package com.github.iscle.gladendsp.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DspModelTest {

    @Test fun `all 8 variants are listed`() {
        assertEquals(8, DspModel.ALL.size)
    }

    @Test fun `keys are unique`() {
        val keys = DspModel.ALL.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun `byKey resolves known variants`() {
        for (model in DspModel.ALL) {
            assertEquals(model, DspModel.byKey(model.key))
        }
    }

    @Test fun `byKey returns null for unknown`() {
        assertNull(DspModel.byKey("nope"))
    }

    @Test fun `fromIdentRx matches per the Windows source`() {
        // Same TX and RX for the common variants.
        assertEquals(DspModel.Mode6to8, DspModel.fromIdentRx("6to8".toByteArray(Charsets.US_ASCII)))
        // D26 sends "D2T" but receives "D2-6".
        assertEquals(DspModel.ModeD26, DspModel.fromIdentRx("D2-6".toByteArray(Charsets.US_ASCII)))
    }

    @Test fun `D24 hides channels 4 and 5 per PC app convention`() {
        val caps = DspModel.ModeD24.capabilities
        assertEquals(setOf(4, 5), caps.channelsToHide)
    }

    @Test fun `8V flag only on the V8 variant`() {
        for (m in DspModel.ALL) {
            val expected = m is DspModel.Mode6to8V8
            assertEquals(expected, m.capabilities.is8V)
        }
    }

    @Test fun `Pro flag only on the Pro variant`() {
        for (m in DspModel.ALL) {
            val expected = m is DspModel.Mode6to8Pro
            assertEquals(expected, m.capabilities.isPro)
        }
    }

    @Test fun `mixer support matches PC app feature map`() {
        // PC source: mixer is present on 4to6, 6to8, 6to8V8, D608, 6to8Pro;
        // absent on D24, D26, D21304.
        assertEquals(true, DspModel.Mode4to6.capabilities.supportsMixer)
        assertEquals(true, DspModel.Mode6to8.capabilities.supportsMixer)
        assertEquals(true, DspModel.Mode6to8V8.capabilities.supportsMixer)
        assertEquals(true, DspModel.ModeD608.capabilities.supportsMixer)
        assertEquals(true, DspModel.Mode6to8Pro.capabilities.supportsMixer)
        assertEquals(false, DspModel.ModeD24.capabilities.supportsMixer)
        assertEquals(false, DspModel.ModeD26.capabilities.supportsMixer)
        assertEquals(false, DspModel.ModeD21304.capabilities.supportsMixer)
    }
}
