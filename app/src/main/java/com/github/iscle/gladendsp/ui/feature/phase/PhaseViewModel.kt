package com.github.iscle.gladendsp.ui.feature.phase

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PhaseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class PhaseUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val phase: PhaseSettings = PhaseSettings(),
    val visibleChannels: List<Int> = (0 until PhaseSettings.CHANNEL_COUNT).toList(),
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
}

@HiltViewModel
class PhaseViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val phaseRepo: PhaseRepository,
) : ViewModel() {

    val uiState: StateFlow<PhaseUiState> =
        combine(connectionRepo.state, phaseRepo.phase) { conn, phase ->
            PhaseUiState(
                connection = conn,
                phase = phase,
                visibleChannels = visibleChannelsFor(conn),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhaseUiState())

    fun setInverted(channel: Int, inverted: Boolean) {
        phaseRepo.setInverted(channel, inverted)
    }

    private fun visibleChannelsFor(state: ConnectionState): List<Int> {
        val model = state.activeModel
            ?: return (0 until PhaseSettings.CHANNEL_COUNT).toList()
        return (0 until model.outputChannels).filterNot { it in model.capabilities.channelsToHide }
    }
}
