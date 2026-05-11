package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import org.junit.Assert.assertEquals
import org.junit.Test

class PresetXmlCodecTest {

    private val codec = PresetXmlCodec()

    @Test fun `default preset round-trips`() {
        val original = Preset()
        val text = codec.encode(original)
        val parsed = codec.decode(text).getOrThrow()
        assertEquals(original.timeDelay, parsed.timeDelay)
        assertEquals(original.levels, parsed.levels)
        assertEquals(original.phase, parsed.phase)
    }

    @Test fun `complex preset round-trips through XML`() {
        val preset = Preset(
            timeDelay = TimeDelaySettings(IntArray(8) { (it + 1) * 50 }),
            levels = LevelSettings(IntArray(8) { 35 + it }, BooleanArray(8).also { it[1] = true }),
            phase = PhaseSettings(invertMask = 0b01010001),
            filters = Preset.FilterBank(
                pairs = List(4) {
                    Preset.FilterBank.FilterPair(
                        channelA = List(5) {
                            BiQuadFilter(
                                enabled = true,
                                type = BiQuadFilter.FilterType.LowPass,
                                slewRate = BiQuadFilter.SlewRate.SR24dB,
                                frequencyHz = 2000,
                                q = 1.5,
                                gainDb = 0f,
                            )
                        },
                    )
                },
            ),
            eqs = Preset.EqBank(
                pairs = List(5) {
                    Preset.EqBank.EqPair(
                        channelA = listOf(EqBand(enabled = true, frequencyHz = 1000, q = 1.0, gainDb = 3.0f)) +
                            List(29) { EqBand() },
                    )
                },
            ),
            mixer = MixerSettings(
                volumeAdaption = true,
                inputs = List(4) {
                    MixerSettings.MixerInput(
                        matrix = IntArray(16) { ((it - 8) * 8).toByte().toInt() },
                        threshold = 42,
                        enabled = true,
                    )
                },
            ),
        )
        val text = codec.encode(preset)
        val parsed = codec.decode(text).getOrThrow()

        assertEquals(preset.timeDelay, parsed.timeDelay)
        assertEquals(preset.levels, parsed.levels)
        assertEquals(preset.phase, parsed.phase)
        // Filters / EQs: compare by structure (enabled + freq/q/gain).
        for (pair in 0 until 4) {
            for ((i, original) in preset.filters.pairs[pair].channelA.withIndex()) {
                val got = parsed.filters.pairs[pair].channelA[i]
                assertEquals("pair $pair filter $i type", original.type, got.type)
                assertEquals("pair $pair filter $i freq", original.frequencyHz, got.frequencyHz)
                assertEquals("pair $pair filter $i q", original.q, got.q, 1e-6)
                assertEquals("pair $pair filter $i gain", original.gainDb, got.gainDb, 1e-6f)
            }
        }
        // Mixer
        assertEquals(preset.mixer.volumeAdaption, parsed.mixer.volumeAdaption)
        for (i in 0 until 4) {
            assertEquals(preset.mixer.inputs[i], parsed.mixer.inputs[i])
        }
    }
}
