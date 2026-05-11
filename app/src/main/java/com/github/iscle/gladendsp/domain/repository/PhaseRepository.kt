package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlinx.coroutines.flow.StateFlow

interface PhaseRepository {
    val phase: StateFlow<PhaseSettings>

    suspend fun refresh(preset: PresetSlot): Result<PhaseSettings>
    fun setInverted(channel: Int, inverted: Boolean)
    suspend fun flush(): Result<Unit>
}
