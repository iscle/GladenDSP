package com.github.iscle.gladendsp.ui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
    ) { conn, preset -> HomeUiState(connection = conn, activePreset = preset) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setPreset(preset: PresetSlot) = viewModelScope.launch {
        connectionRepo.setActivePreset(preset)
    }

    fun disconnect() = viewModelScope.launch {
        connectionRepo.disconnect()
    }
}
