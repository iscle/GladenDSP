package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetJsonCodecTest {

    private val codec = PresetJsonCodec()

    @Test fun `empty preset round-trips`() {
        val original = codec.wrap(
            preset = Preset(),
            name = "Defaults",
            model = DspModel.Mode6to8,
            appVersion = "1.0.0",
        )
        val text = codec.encode(original)
        val parsed = codec.decode(text).getOrThrow()
        assertEquals(original.preset, parsed.preset)
        assertEquals("Defaults", parsed.name)
        assertEquals("6to8", parsed.modelKey)
    }

    @Test fun `complex preset round-trips`() {
        val preset = Preset(
            timeDelay = TimeDelaySettings(IntArray(8) { (it + 1) * 100 }),
            levels = LevelSettings(IntArray(8) { 40 + it }, BooleanArray(8).also { it[2] = true }),
            phase = PhaseSettings(invertMask = 0b10100110),
            eqs = Preset.EqBank(
                pairs = List(5) {
                    Preset.EqBank.EqPair(
                        channelA = List(Preset.EqBank.BANDS_PER_PAIR) { idx ->
                            EqBand(enabled = idx % 3 == 0, frequencyHz = 100 + idx * 20, q = 1.0, gainDb = 1.5f)
                        },
                    )
                },
            ),
            filters = Preset.FilterBank(
                pairs = List(4) {
                    Preset.FilterBank.FilterPair(
                        channelA = List(Preset.FilterBank.FILTERS_PER_PAIR) {
                            BiQuadFilter(
                                enabled = true,
                                type = BiQuadFilter.FilterType.HighPass,
                                slewRate = BiQuadFilter.SlewRate.SR12dB,
                                frequencyHz = 80,
                                q = 0.707,
                                gainDb = 0f,
                            )
                        },
                    )
                },
            ),
        )
        val file = codec.wrap(preset, "Complex", DspModel.Mode6to8Pro, "1.0.0")
        val text = codec.encode(file)
        val parsed = codec.decode(text).getOrThrow()
        assertEquals(preset, parsed.preset)
    }

    @Test fun `rejects newer schema versions`() {
        val text = """
        {
          "schemaVersion": 99,
          "name": "From future",
          "modelKey": "6to8",
          "createdAt": 1234567890,
          "appVersion": "2.0.0",
          "preset": {}
        }
        """.trimIndent()
        val result = codec.decode(text)
        assertTrue(result.isFailure)
    }
}
