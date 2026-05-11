package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Native preset file format. JSON wrapping a [Preset] alongside metadata so
 * we can refuse imports targeted at a different DSP variant.
 *
 * File extension: `.gldn.json`.
 *
 * Schema notes:
 *  - [schemaVersion] mirrors [Preset.SCHEMA_VERSION] and is bumped lockstep
 *    when the preset model changes shape; the decoder rejects newer schemas
 *    rather than guessing at fields it doesn't understand.
 *  - [modelKey] is `DspModel.key` (e.g. `"6to8"`, `"6t8p"`) — the importer
 *    checks compatibility with the connected device.
 *  - [createdAt] / [appVersion] are advisory only, surfaced in the UI when
 *    asking the user to confirm an import.
 */
@Serializable
data class PresetFile(
    val schemaVersion: Int = Preset.SCHEMA_VERSION,
    val name: String,
    val modelKey: String,
    val createdAt: Long,
    val appVersion: String,
    val preset: Preset,
)

class PresetJsonCodec @Inject constructor() {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = false
        encodeDefaults = true
        explicitNulls = false
        // Older presets may still contain enum values that have since been
        // removed (e.g. `FilterType.None`). Coerce those back to the field's
        // default so loading doesn't fail outright.
        coerceInputValues = true
    }

    fun encode(file: PresetFile): String = json.encodeToString(file)

    fun decode(text: String): Result<PresetFile> = runCatching {
        val parsed = json.decodeFromString<PresetFile>(text)
        require(parsed.schemaVersion <= Preset.SCHEMA_VERSION) {
            "Preset file is schema v${parsed.schemaVersion}; this app understands up to v${Preset.SCHEMA_VERSION}."
        }
        parsed
    }

    /** Convenience: build a [PresetFile] around an existing [Preset]. */
    fun wrap(preset: Preset, name: String, model: DspModel, appVersion: String): PresetFile =
        PresetFile(
            name = name,
            modelKey = model.key,
            createdAt = System.currentTimeMillis(),
            appVersion = appVersion,
            preset = preset,
        )

    companion object {
        const val MIME_TYPE = "application/json"
        const val FILE_EXTENSION = "gldn.json"
    }
}
