package com.github.iscle.gladendsp.data.presetio

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The app's own preset file, `.gldn.json`. Unlike a `.628` it keeps the settings
 * of filters that are switched off and records which model it was made for.
 */
class PresetJsonCodec @Inject constructor() {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        // Files from older app versions may name enum values that no longer exist.
        coerceInputValues = true
    }

    fun encode(preset: Preset, model: DspModel): String = json.encodeToString(PresetFile(SCHEMA_VERSION, model.key, preset))

    fun decode(text: String): Result<Decoded> = try {
        val file = json.decodeFromString<PresetFile>(text)
        if (file.schemaVersion > SCHEMA_VERSION) throw ProblemException(Problem.PresetTooNew)
        Result.success(Decoded(file.preset.normalized(), DspModel.byKey(file.modelKey)))
    } catch (e: ProblemException) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        Result.failure(ProblemException(Problem.PresetDamaged, e))
    }

    /** @property model the processor the preset was made for, null when unknown to this version. */
    data class Decoded(val preset: Preset, val model: DspModel?)

    @Serializable
    private data class PresetFile(val schemaVersion: Int, val modelKey: String, val preset: Preset)

    private companion object {
        const val SCHEMA_VERSION = 1
    }
}
