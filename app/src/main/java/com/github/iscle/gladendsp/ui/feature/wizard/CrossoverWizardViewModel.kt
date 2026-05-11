package com.github.iscle.gladendsp.ui.feature.wizard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.connection.isOnDevice
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.domain.usecase.SyncDirtyPresetsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CrossoverWizardUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val currentPreset: Preset = Preset(),
    val templates: List<CrossoverTemplate> = CrossoverTemplate.ALL,
    val isApplying: Boolean = false,
    val toast: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
}

@HiltViewModel
class CrossoverWizardViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val presetRepo: PresetRepository,
    private val sync: SyncDirtyPresetsUseCase,
) : ViewModel() {

    private val transient = MutableStateFlow(CrossoverWizardUiState())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CrossoverWizardUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
        connectionRepo.state.flatMapLatest { state ->
            val address = state.editorAddress
            if (address == null) emptyFlow() else presetRepo.observeSlots(address)
        },
        transient,
    ) { conn, active, slots, t ->
        val current = slots.firstOrNull { it.slot == active }?.preset ?: Preset()
        t.copy(connection = conn, activePreset = active, currentPreset = current)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CrossoverWizardUiState())

    fun apply(template: CrossoverTemplate) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) {
            transient.update { it.copy(toast = "Pick a device or model first") }
            return@launch
        }
        val address = state.connection.editorAddress ?: return@launch

        transient.update { it.copy(isApplying = true, toast = null) }
        val newPreset = template.applyTo(state.currentPreset)
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        val message = if (state.connection.isOnDevice) {
            val report = sync(address)
            if (state.activePreset in report.slotsSynced) "Applied ${template.displayName}"
            else "Saved locally — couldn't push every section to the device"
        } else {
            "Saved ${template.displayName} (offline)"
        }
        transient.update { it.copy(isApplying = false, toast = message) }
    }

    fun dismissToast() { transient.update { it.copy(toast = null) } }

}
