package com.github.iscle.gladendsp.ui.feature.levels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.LevelsRepository
import com.github.iscle.gladendsp.domain.repository.PhaseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class LevelsViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val levelsRepo: LevelsRepository,
    private val phaseRepo: PhaseRepository,
) : ViewModel() {

    private val transientState = MutableStateFlow(LevelsUiState())

    val uiState: StateFlow<LevelsUiState> =
        combine(
            connectionRepo.state,
            connectionRepo.activePreset,
            levelsRepo.levels,
            phaseRepo.phase,
            transientState,
        ) { conn, preset, levels, phase, transient ->
            transient.copy(
                connection = conn,
                activePreset = preset,
                levels = levels,
                phase = phase,
                visibleChannels = LevelsUiState.visibleChannelsFor(conn.activeModel),
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LevelsUiState(),
        )

    fun disconnect() = viewModelScope.launch {
        connectionRepo.disconnect()
    }

    fun setLevel(channel: Int, raw: Int) {
        levelsRepo.setLevel(channel, raw)
    }

    fun setMuted(channel: Int, muted: Boolean) {
        levelsRepo.setMuted(channel, muted)
    }

    fun setInverted(channel: Int, inverted: Boolean) {
        phaseRepo.setInverted(channel, inverted)
    }

    fun setPreset(preset: PresetSlot) = viewModelScope.launch {
        transientState.update { it.copy(isBusy = true) }
        connectionRepo.setActivePreset(preset)
            .onFailure { Timber.tag("LevelsVM").w(it, "preset change failed") }
        refresh()
        transientState.update { it.copy(isBusy = false) }
    }

    fun refresh() = viewModelScope.launch {
        levelsRepo.refresh(connectionRepo.activePreset.value)
            .onFailure { Timber.tag("LevelsVM").w(it, "refresh failed") }
    }

    fun dismissError() {
        transientState.update { it.copy(errorMessage = null) }
    }
}
