package com.github.iscle.gladendsp.ui.feature.channel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DelayRepository
import com.github.iscle.gladendsp.domain.repository.LevelsRepository
import com.github.iscle.gladendsp.domain.repository.PhaseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ChannelInspectorUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val levels: LevelSettings = LevelSettings(),
    val phase: PhaseSettings = PhaseSettings(),
    val delays: TimeDelaySettings = TimeDelaySettings(),
    val visibleChannels: List<Int> = (0 until LevelSettings.CHANNEL_COUNT).toList(),
    val selectedChannel: Int = 0,
    val sampleRateHz: Int = 48_000,
) {
    val isEditable: Boolean get() = connection.isEditable
    val isConnected: Boolean get() = connection is ConnectionState.Connected
}

@HiltViewModel
class ChannelInspectorViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val levelsRepo: LevelsRepository,
    private val phaseRepo: PhaseRepository,
    private val delayRepo: DelayRepository,
) : ViewModel() {

    private val selection = MutableStateFlow(0)

    val uiState: StateFlow<ChannelInspectorUiState> = combine(
        connectionRepo.state,
        levelsRepo.levels,
        phaseRepo.phase,
        delayRepo.delays,
        selection,
    ) { conn, levels, phase, delays, selected ->
        val visible = visibleChannelsFor(conn.activeModel)
        val clamped = if (selected in visible) selected else (visible.firstOrNull() ?: 0)
        ChannelInspectorUiState(
            connection = conn,
            levels = levels,
            phase = phase,
            delays = delays,
            visibleChannels = visible,
            selectedChannel = clamped,
            sampleRateHz = (conn as? ConnectionState.Connected)?.device?.sampleRateHz ?: 48_000,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChannelInspectorUiState())

    fun selectChannel(channel: Int) {
        selection.value = channel
    }

    fun setLevel(channel: Int, raw: Int) = levelsRepo.setLevel(channel, raw)
    fun setMuted(channel: Int, muted: Boolean) = levelsRepo.setMuted(channel, muted)
    fun setInverted(channel: Int, inverted: Boolean) = phaseRepo.setInverted(channel, inverted)
    fun setDelayUnits(channel: Int, units: Int) = delayRepo.setChannelUnits(channel, units)

    private fun visibleChannelsFor(model: DspModel?): List<Int> {
        if (model == null) return (0 until LevelSettings.CHANNEL_COUNT).toList()
        val hidden = model.capabilities.channelsToHide
        return (0 until model.outputChannels).filterNot { it in hidden }
    }
}
