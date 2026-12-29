package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.testing.desktopPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetJsonCodecTest {

    private val codec = PresetJsonCodec()
    private val file = codec.encode(desktopPreset, DspModel.Mode6to8Pro)

    @Test fun `reads back what it writes`() {
        assertEquals(PresetJsonCodec.Decoded(desktopPreset, DspModel.Mode6to8Pro), codec.decode(file).getOrThrow())
    }

    @Test fun `accepts files of older versions with fields that are gone`() {
        val old = file.replaceFirst("{", "{ \"name\": \"Mine\", \"appVersion\": \"0.9\",")
            .replaceFirst("\"preset\": {", "\"preset\": { \"schemaVersion\": 1,")
        assertEquals(desktopPreset, codec.decode(old).getOrThrow().preset)
    }

    @Test fun `brings out-of-range values back into range`() {
        val decoded = codec.decode(file.replace("\"gainDb\": 4.5", "\"gainDb\": 99.0")).getOrThrow()
        assertEquals(12f, decoded.preset.filters(2, 0)[0].gainDb)
    }

    @Test fun `an unknown model does not prevent the import`() {
        assertNull(codec.decode(file.replace("6t8p", "9to9")).getOrThrow().model)
    }

    @Test fun `rejects newer files and garbage`() {
        assertTrue(codec.decode(file.replaceFirst("\"schemaVersion\": 1", "\"schemaVersion\": 2")).isFailure)
        assertTrue(codec.decode("{}").isFailure)
        assertTrue(codec.decode("nope").isFailure)
    }
}
