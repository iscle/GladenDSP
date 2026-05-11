package com.github.iscle.gladendsp.ui.feature.filters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.protocol.DataExchanger
import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex
import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.connection.isOnDevice
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.domain.usecase.SyncDirtyPresetsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

data class FiltersUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val preset: Preset = Preset(),
    val visiblePairs: List<Int> = (0 until Preset.FilterBank.PAIR_COUNT).toList(),
    val selectedPair: Int = 0,
    val selectedChannel: Int = 0,
    val templates: List<CrossoverTemplate> = CrossoverTemplate.ALL,
    val isApplyingTemplate: Boolean = false,
    val templateToast: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
    val filtersForSelection: List<BiQuadFilter>
        get() = preset.filters.pairs.getOrNull(selectedPair)?.let {
            if (selectedChannel == 0) it.channelA else it.channelB
        } ?: emptyList()
}

private data class TemplateState(
    val isApplying: Boolean = false,
    val toast: String? = null,
)

@HiltViewModel
class FiltersViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val presetRepo: PresetRepository,
    private val connectionImpl: ConnectionRepositoryImpl,
    private val sync: SyncDirtyPresetsUseCase,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val selection = MutableStateFlow(0 to 0) // pair, channel
    private val template = MutableStateFlow(TemplateState())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<FiltersUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
        connectionRepo.state.flatMapLatest { state ->
            val address = state.editorAddress
            if (address == null) emptyFlow() else presetRepo.observeSlots(address)
        },
        selection,
        template,
    ) { conn, active, slots, sel, tpl ->
        val current = slots.firstOrNull { it.slot == active }?.preset ?: Preset()
        FiltersUiState(
            connection = conn,
            activePreset = active,
            preset = current,
            selectedPair = sel.first,
            selectedChannel = sel.second,
            visiblePairs = visiblePairsFor(conn.activeModel),
            isApplyingTemplate = tpl.isApplying,
            templateToast = tpl.toast,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FiltersUiState())

    fun selectPair(pair: Int) {
        selection.update { pair to it.second }
    }

    fun selectChannel(channel: Int) {
        selection.update { it.first to channel }
    }

    fun updateFilter(index: Int, filter: BiQuadFilter) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val channel = state.selectedChannel

        // Build the updated preset and persist locally first.
        val updatedPair = state.preset.filters.pairs[pair].let { p ->
            val list = (if (channel == 0) p.channelA else p.channelB).toMutableList()
            list[index] = filter
            if (channel == 0) p.copy(channelA = list) else p.copy(channelB = list)
        }
        val newPairs = state.preset.filters.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(filters = state.preset.filters.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        // Only push to the device when we actually have one connected. Offline edits
        // stay marked dirty and get replayed on next connect.
        if (state.connection.isOnDevice) {
            withContext(io) {
                val componentIndex = FilterComponentIndex.forFilter(pair, channel, index)
                val exchanger: DataExchanger = connectionImpl.exchanger()
                val result = exchanger.writeFilter(state.activePreset, componentIndex, filter)
                result.onFailure { Timber.tag("FiltersVM").w(it, "writeFilter failed") }
                result.onSuccess { presetRepo.markSynced(address, state.activePreset) }
            }
        }
    }

    fun applyTemplate(t: CrossoverTemplate) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) {
            template.update { it.copy(toast = "Pick a device or model first") }
            return@launch
        }
        val address = state.connection.editorAddress ?: return@launch

        template.update { it.copy(isApplying = true, toast = null) }
        val newPreset = t.applyTo(state.preset)
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        val message = if (state.connection.isOnDevice) {
            val report = sync(address)
            if (state.activePreset in report.slotsSynced) "Applied ${t.displayName}"
            else "Saved locally — couldn't push every section to the device"
        } else {
            "Saved ${t.displayName} (offline)"
        }
        template.update { it.copy(isApplying = false, toast = message) }
    }

    fun dismissTemplateToast() {
        template.update { it.copy(toast = null) }
    }

    private fun visiblePairsFor(model: DspModel?): List<Int> {
        if (model == null) return (0 until Preset.FilterBank.PAIR_COUNT).toList()
        // Hide pairs that contain only hidden channels (e.g. D24 hides 4/5).
        return (0 until Preset.FilterBank.PAIR_COUNT).filter { pair ->
            val chA = pair * 2
            val chB = pair * 2 + 1
            (chA !in model.capabilities.channelsToHide || chB !in model.capabilities.channelsToHide) &&
                    (chA < model.outputChannels || chB < model.outputChannels)
        }
    }

}
