package com.github.iscle.gladendsp.ui.feature.levels

import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot

data class LevelsUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val levels: LevelSettings = LevelSettings(),
    val phase: PhaseSettings = PhaseSettings(),
    /** Model-specific channel set; we hide channels the connected model doesn't expose. */
    val visibleChannels: List<Int> = (0 until LevelSettings.CHANNEL_COUNT).toList(),
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
    val connectedModel: DspModel? get() = connection.activeModel

    companion object {
        fun visibleChannelsFor(model: DspModel?): List<Int> {
            if (model == null) return (0 until LevelSettings.CHANNEL_COUNT).toList()
            val hidden = model.capabilities.channelsToHide
            return (0 until model.outputChannels).filterNot { it in hidden }
        }
    }
}
