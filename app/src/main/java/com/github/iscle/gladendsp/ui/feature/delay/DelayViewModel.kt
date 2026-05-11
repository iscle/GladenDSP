package com.github.iscle.gladendsp.ui.feature.delay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DelayRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DelayUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val delays: TimeDelaySettings = TimeDelaySettings(),
    val visibleChannels: List<Int> = (0 until TimeDelaySettings.CHANNEL_COUNT).toList(),
    val sampleRateHz: Int = 48_000,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
}

@HiltViewModel
class DelayViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val delayRepo: DelayRepository,
) : ViewModel() {

    val uiState: StateFlow<DelayUiState> =
        combine(connectionRepo.state, delayRepo.delays) { conn, delays ->
            val connected = conn as? ConnectionState.Connected
            DelayUiState(
                connection = conn,
                delays = delays,
                visibleChannels = visibleChannelsFor(conn.activeModel),
                sampleRateHz = connected?.device?.sampleRateHz ?: 48_000,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DelayUiState())

    fun setUnits(channel: Int, units: Int) {
        delayRepo.setChannelUnits(channel, units)
    }

    private fun visibleChannelsFor(model: com.github.iscle.gladendsp.domain.model.DspModel?): List<Int> {
        if (model == null) return (0 until TimeDelaySettings.CHANNEL_COUNT).toList()
        return (0 until model.outputChannels).filterNot { it in model.capabilities.channelsToHide }
    }
}
