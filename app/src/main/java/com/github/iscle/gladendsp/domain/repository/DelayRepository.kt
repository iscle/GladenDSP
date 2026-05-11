package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import kotlinx.coroutines.flow.StateFlow

interface DelayRepository {
    val delays: StateFlow<TimeDelaySettings>

    suspend fun refresh(preset: PresetSlot): Result<TimeDelaySettings>

    /** Set the delay for [channel] in DSP units (see [TimeDelaySettings]). */
    fun setChannelUnits(channel: Int, units: Int)
    fun setAll(delays: TimeDelaySettings)
    suspend fun flush(): Result<Unit>
}
