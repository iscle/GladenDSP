package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlinx.coroutines.flow.StateFlow

/**
 * Editing surface for the per-channel level / mute on the active preset.
 *
 * The repo owns the canonical client-side state for the active preset's levels
 * and pushes writes to the device behind a debounce. The UI observes [levels]
 * for the source of truth at all times.
 */
interface LevelsRepository {
    val levels: StateFlow<LevelSettings>

    /** Pull the device's current state for [preset] into [levels]. */
    suspend fun refresh(preset: PresetSlot): Result<LevelSettings>

    /** Set the level of [channel] and schedule a write. */
    fun setLevel(channel: Int, raw: Int)

    /** Toggle mute on [channel] and schedule a write. */
    fun setMuted(channel: Int, muted: Boolean)

    /** Flush any pending change to the device immediately. */
    suspend fun flush(): Result<Unit>
}
