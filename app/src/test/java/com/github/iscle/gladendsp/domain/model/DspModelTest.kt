package com.github.iscle.gladendsp.domain.model

import org.junit.Assert.assertEquals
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
        // Cross-checked against the PC source: `SettingsOverviewControl.cs`
        // adds `btnInputAdjusting` (the Mixer button) unconditionally, and
        // `SingleMixer.cs` only disables individual matrix cells per mode —
        // every DspModel opens the mixer feature.
        DspModel.ALL.forEach { model ->
            assertEquals(
                "${model.key} should support mixer",
                true,
                model.capabilities.supportsMixer,
            )
        }
    }
}
