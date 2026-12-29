package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset

/** Presets as files the user can keep, share or open in the Windows app. */
interface PresetFileRepository {

    /** Reads a preset in any [PresetFormat] from the document at [uri]. */
    suspend fun read(uri: String): Result<PresetFile>

    suspend fun write(uri: String, format: PresetFormat, preset: Preset, model: DspModel): Result<Unit>
}

/** @property model the processor the preset was made for; null when the file does not say. */
data class PresetFile(val name: String, val preset: Preset, val model: DspModel?)

enum class PresetFormat(val extension: String) {
    /** The format of the Windows app. */
    Windows("628"),

    /** The app's own format, which also keeps filters that are switched off. */
    App("gldn.json"),
}
