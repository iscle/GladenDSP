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

/**
 * Reset target for a filter slot — a disabled 12 dB/oct high-pass at 1 kHz.
 * The PC app uses "None" as the placeholder type, but we don't expose None
 * in the UI, so reset lands on a real type that the user can immediately
 * tweak by flipping the Switch on.
 */
internal val FilterSlotDefault = BiQuadFilter(
    enabled = false,
    type = BiQuadFilter.FilterType.HighPass,
    slewRate = BiQuadFilter.SlewRate.SR12dB,
    frequencyHz = 1_000,
    q = 0.707,
    gainDb = 0f,
    qSelection = BiQuadFilter.QSelection.Undefined,
)

data class FiltersUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val preset: Preset = Preset(),
    val visiblePairs: List<Int> = (0 until Preset.FilterBank.PAIR_COUNT).toList(),
    val selectedPair: Int = 0,
    val selectedChannel: Int = 0,
    val linkedPairs: Set<Int> = emptySet(),
    val templates: List<CrossoverTemplate> = CrossoverTemplate.ALL,
    val isApplyingTemplate: Boolean = false,
    val templateToast: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable

    /** Number of filter slots actually addressable on the device for the current pair. */
    val filtersPerSelection: Int =
        FilterComponentIndex.filtersPerChannel(selectedPair.coerceAtMost(3))

    val filtersForSelection: List<BiQuadFilter>
        get() = preset.filters.pairs.getOrNull(selectedPair)?.let {
            if (selectedChannel == 0) it.channelA else it.channelB
        }?.take(filtersPerSelection) ?: emptyList()

    /** Filter slots of the channel NOT currently selected — used for shadow rendering when linked. */
    val otherChannelFilters: List<BiQuadFilter>
        get() = preset.filters.pairs.getOrNull(selectedPair)?.let {
            if (selectedChannel == 0) it.channelB else it.channelA
        }?.take(filtersPerSelection) ?: emptyList()

    val isCurrentPairLinked: Boolean
        get() = selectedPair in linkedPairs

    /**
     * True when the pair is linked but A and B aren't actually identical.
     * Existing differences aren't auto-resolved on link toggle — only future
     * edits mirror — so the UI should surface the divergence.
     */
    val isCurrentPairOutOfSync: Boolean
        get() = isCurrentPairLinked && filtersForSelection != otherChannelFilters

    /** True when any slot on the current pair (either channel) is enabled. */
    val isFiltersOnForCurrentPair: Boolean
        get() = filtersForSelection.any { it.enabled } || otherChannelFilters.any { it.enabled }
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
    private val linkedPairs = MutableStateFlow(emptySet<Int>())
    private val template = MutableStateFlow(TemplateState())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<FiltersUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
        connectionRepo.state.flatMapLatest { state ->
            val address = state.editorAddress
            if (address == null) emptyFlow() else presetRepo.observeSlots(address)
        },
        combine(selection, linkedPairs, ::Pair),
        template,
    ) { conn, active, slots, selAndLinks, tpl ->
        val (sel, links) = selAndLinks
        val current = slots.firstOrNull { it.slot == active }?.preset ?: Preset()
        FiltersUiState(
            connection = conn,
            activePreset = active,
            preset = current,
            selectedPair = sel.first,
            selectedChannel = sel.second,
            linkedPairs = links,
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

    fun setLinked(pair: Int, linked: Boolean) {
        if (pair !in 0..3) return
        linkedPairs.update { current ->
            if (linked) current + pair else current - pair
        }
    }

    fun updateFilter(index: Int, filter: BiQuadFilter) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val channel = state.selectedChannel
        val mirror = pair in state.linkedPairs

        val updatedPair = state.preset.filters.pairs[pair].let { p ->
            if (mirror) {
                val listA = p.channelA.toMutableList().also { it[index] = filter }
                val listB = p.channelB.toMutableList().also { it[index] = filter }
                p.copy(channelA = listA, channelB = listB)
            } else {
                val list = (if (channel == 0) p.channelA else p.channelB).toMutableList()
                list[index] = filter
                if (channel == 0) p.copy(channelA = list) else p.copy(channelB = list)
            }
        }
        val newPairs = state.preset.filters.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(filters = state.preset.filters.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val channels = if (mirror) listOf(0, 1) else listOf(channel)
                for (ch in channels) {
                    writeFilter(state.activePreset, pair, ch, index, filter, address)
                }
            }
        }
    }

    /**
     * One-shot copy of [fromChannel] → [toChannel] within [pair]. Overwrites every
     * filter slot on the destination, persists once, then issues a wire write per slot.
     */
    fun copyChannel(pair: Int, fromChannel: Int, toChannel: Int) = viewModelScope.launch {
        if (pair !in 0..3 || fromChannel == toChannel) return@launch
        if (fromChannel !in 0..1 || toChannel !in 0..1) return@launch
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch

        val current = state.preset.filters.pairs[pair]
        val source = if (fromChannel == 0) current.channelA else current.channelB
        val updatedPair = if (toChannel == 0) {
            current.copy(channelA = source.toList())
        } else {
            current.copy(channelB = source.toList())
        }
        val newPairs = state.preset.filters.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(filters = state.preset.filters.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val slotCount = FilterComponentIndex.filtersPerChannel(pair)
                for (i in 0 until slotCount) {
                    writeFilter(state.activePreset, pair, toChannel, i, source[i], address)
                }
            }
        }
    }

    /**
     * Reset a single filter slot to the blank-slot default. Mirrors to both
     * channels when the pair is linked.
     */
    fun resetFilter(index: Int) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val channel = state.selectedChannel
        val mirror = pair in state.linkedPairs

        val updatedPair = state.preset.filters.pairs[pair].let { p ->
            if (mirror) {
                val listA = p.channelA.toMutableList().also { it[index] = FilterSlotDefault }
                val listB = p.channelB.toMutableList().also { it[index] = FilterSlotDefault }
                p.copy(channelA = listA, channelB = listB)
            } else {
                val list = (if (channel == 0) p.channelA else p.channelB).toMutableList()
                list[index] = FilterSlotDefault
                if (channel == 0) p.copy(channelA = list) else p.copy(channelB = list)
            }
        }
        val newPairs = state.preset.filters.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(filters = state.preset.filters.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val channels = if (mirror) listOf(0, 1) else listOf(channel)
                for (ch in channels) {
                    writeFilter(state.activePreset, pair, ch, index, FilterSlotDefault, address)
                }
            }
        }
    }

    /** Reset every addressable slot on the current pair (both channels). */
    fun resetAllFilters() = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val slotCount = FilterComponentIndex.filtersPerChannel(pair.coerceAtMost(3))

        val updatedPair = state.preset.filters.pairs[pair].let { p ->
            val newA = p.channelA.mapIndexed { i, f ->
                if (i < slotCount) FilterSlotDefault else f
            }
            val newB = p.channelB.mapIndexed { i, f ->
                if (i < slotCount) FilterSlotDefault else f
            }
            p.copy(channelA = newA, channelB = newB)
        }
        val newPairs = state.preset.filters.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(filters = state.preset.filters.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                for (ch in 0..1) {
                    for (i in 0 until slotCount) {
                        writeFilter(state.activePreset, pair, ch, i, FilterSlotDefault, address)
                    }
                }
            }
        }
    }

    /**
     * Master crossover on/off for the current pair — flips every slot's enabled
     * flag. Affects both channels.
     */
    fun setFiltersEnabledForCurrentPair(enabled: Boolean) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val slotCount = FilterComponentIndex.filtersPerChannel(pair.coerceAtMost(3))

        val updatedPair = state.preset.filters.pairs[pair].let { p ->
            val newA = p.channelA.mapIndexed { i, f ->
                if (i < slotCount) f.copy(enabled = enabled) else f
            }
            val newB = p.channelB.mapIndexed { i, f ->
                if (i < slotCount) f.copy(enabled = enabled) else f
            }
            p.copy(channelA = newA, channelB = newB)
        }
        val newPairs = state.preset.filters.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(filters = state.preset.filters.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                for (ch in 0..1) {
                    val list = if (ch == 0) updatedPair.channelA else updatedPair.channelB
                    for (i in 0 until slotCount) {
                        writeFilter(state.activePreset, pair, ch, i, list[i], address)
                    }
                }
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

    private suspend fun writeFilter(
        preset: PresetSlot,
        pair: Int,
        channel: Int,
        index: Int,
        filter: BiQuadFilter,
        address: String,
    ) {
        val componentIndex = FilterComponentIndex.forFilter(pair, channel, index)
        val exchanger: DataExchanger = connectionImpl.exchanger()
        val result = exchanger.writeFilter(preset, componentIndex, filter)
        result.onFailure { Timber.tag("FiltersVM").w(it, "writeFilter failed") }
        result.onSuccess { presetRepo.markSynced(address, preset) }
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
