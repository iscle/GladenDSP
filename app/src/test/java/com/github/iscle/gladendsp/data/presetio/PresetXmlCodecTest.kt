package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.testing.desktopFile
import com.github.iscle.gladendsp.testing.desktopPreset
import com.github.iscle.gladendsp.testing.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetXmlCodecTest {

    private val codec = PresetXmlCodec()

    @Test fun `reads a preset saved by the desktop app`() {
        assertEquals(desktopPreset, codec.decode(desktopFile("pc-preset.628")).getOrThrow())
    }

    @Test fun `reads back what it writes`() {
        assertEquals(desktopPreset, codec.decode(codec.encode(desktopPreset)).getOrThrow())
        assertEquals(Preset(), codec.decode(codec.encode(Preset())).getOrThrow())
    }

    @Test fun `writes the same file as the desktop app`() {
        assertEquals(
            desktopFile("pc-preset.628").removePrefix("\uFEFF").trim().lines(),
            codec.encode(desktopPreset).trim().lines(),
        )
    }

    @Test fun `a filter that is off becomes an unused one`() {
        val off = BiQuadFilter.of(BiQuadFilter.FilterType.LowPass).copy(enabled = false)
        val preset = Preset().editFilters(0, 0..1) { it.with(0, off) }
        assertEquals(Preset(), codec.decode(codec.encode(preset)).getOrThrow())
    }

    @Test fun `tolerates a byte order mark`() {
        assertTrue(codec.decode("\uFEFF" + codec.encode(Preset())).isSuccess)
    }

    @Test fun `rejects anything else`() {
        for (text in listOf("", "hello", "<html/>", codec.encode(Preset()).dropLast(200))) {
            assertEquals(text.take(20), Problem.NotAPreset, codec.decode(text).exceptionOrNull()?.problem)
        }
        assertEquals(Problem.PresetDamaged, codec.decode("<PresetSettings/>").exceptionOrNull()?.problem)
        val damaged = codec.encode(Preset()).replaceFirst("<Channels>1<", "<Channels>x<")
        assertEquals(Problem.PresetDamaged, codec.decode(damaged).exceptionOrNull()?.problem)
    }
}
