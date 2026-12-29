package com.github.iscle.gladendsp.domain.model

import com.github.iscle.gladendsp.domain.model.DspModel.Mode4to6
import com.github.iscle.gladendsp.domain.model.DspModel.Mode6to8
import com.github.iscle.gladendsp.domain.model.DspModel.Mode6to8Pro
import com.github.iscle.gladendsp.domain.model.DspModel.Mode6to8V8
import com.github.iscle.gladendsp.domain.model.DspModel.ModeD21304
import com.github.iscle.gladendsp.domain.model.DspModel.ModeD24
import com.github.iscle.gladendsp.domain.model.DspModel.ModeD26
import com.github.iscle.gladendsp.domain.model.DspModel.ModeD608
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DspModelTest {

    @Test fun `identity tags resolve to their model`() {
        for (model in DspModel.entries) assertEquals(model, DspModel.fromIdent(model.identRx, is8V = model == Mode6to8V8))
        assertEquals("the D2-80.6 answers with another tag than it is asked for", ModeD26, DspModel.fromIdent("D2-6", false))
        assertNull(DspModel.fromIdent("D2T", is8V = false))
    }

    @Test fun `keys are unique, because stored data refers to them`() {
        for (model in DspModel.entries) assertEquals(model, DspModel.byKey(model.key))
        assertNull(DspModel.byKey("7to9"))
    }

    @Test fun `six-channel models lose outputs 7+8, inputs 5+6 and the input equalizer`() {
        val small = setOf(Mode4to6, ModeD24, ModeD21304)
        for (model in DspModel.entries) {
            assertEquals("$model", if (model in small) 6 else 8, model.outputs.count())
            assertEquals("$model", model !in small, MixerSettings.INPUT_56 in model.matrixInputs)
            assertEquals("$model", model !in small, ChannelLayout.INPUT_EQ_PAIR in model.eqPairs)
        }
    }

    @Test fun `models without optical input hide it everywhere`() {
        val withoutOptical = setOf(ModeD21304, ModeD608, Mode6to8Pro)
        for (model in DspModel.entries) {
            assertEquals("$model", model !in withoutOptical, MixerSource.Optical in model.mixerSources)
            assertEquals("$model", model !in withoutOptical, MixerSettings.INPUT_OPTICAL in model.matrixInputs)
        }
    }

    @Test fun `levels are shown as the desktop app does`() {
        assertEquals(0.0, Mode6to8.levelDb(0), 0.0)
        assertEquals(-20.0, Mode6to8.levelDb(40), 0.0)
        assertEquals(6.0, Mode6to8V8.levelDb(0), 0.0)
        assertEquals(0.0, ModeD24.levelDb(12), 0.0)
        for (model in DspModel.entries) for (raw in LevelSettings.RAW_RANGE) {
            assertEquals(raw, model.levelRaw(model.levelDb(raw)))
        }
        assertEquals("cannot be louder than wide open", 0, Mode6to8.levelRaw(3.0))
        assertEquals("255 means muted, not quiet", 254, Mode6to8.levelRaw(-500.0))
    }

    @Test fun `factory levels leave the headroom unused`() {
        assertEquals(List(8) { 0 }, Preset.defaultsFor(Mode6to8).levels.rawLevels.toList())
        assertEquals(List(8) { 12 }, Preset.defaultsFor(Mode6to8V8).levels.rawLevels.toList())
        assertEquals(listOf(12, 12, 12, 12, 0, 0, 12, 12), Preset.defaultsFor(ModeD24).levels.rawLevels.toList())
    }
}
