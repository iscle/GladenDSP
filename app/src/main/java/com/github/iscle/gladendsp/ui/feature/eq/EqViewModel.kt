package com.github.iscle.gladendsp.ui.feature.eq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex
import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.connection.isOnDevice
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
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

data class EqUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val preset: Preset = Preset(),
    val visiblePairs: List<Int> = (0 until Preset.EqBank.PAIR_COUNT).toList(),
    val selectedPair: Int = 0,
    val selectedChannel: Int = 0,
    val linkedPairs: Set<Int> = emptySet(),
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable

    /** The number of EQ bands actually addressable on the device for this pair. */
    val bandsForSelection: Int =
        FilterComponentIndex.eqBandsPerChannel(selectedPair.coerceAtMost(3))

    val bandsList: List<EqBand>
        get() = preset.eqs.pairs.getOrNull(selectedPair)?.let {
            if (selectedChannel == 0) it.channelA else it.channelB
        }?.take(bandsForSelection) ?: emptyList()

    /** Only stereo pairs (0..3) can be linked; the input bank is single-channel. */
    val isCurrentPairLinked: Boolean
        get() = selectedPair < 4 && selectedPair in linkedPairs
}

@HiltViewModel
class EqViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val presetRepo: PresetRepository,
    private val connectionImpl: ConnectionRepositoryImpl,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val selection = MutableStateFlow(0 to 0) // (pair, channel)
    private val linkedPairs = MutableStateFlow(emptySet<Int>())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<EqUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
        connectionRepo.state.flatMapLatest { state ->
            val address = state.editorAddress
            if (address == null) emptyFlow() else presetRepo.observeSlots(address)
        },
        selection,
        linkedPairs,
    ) { conn, active, slots, sel, linked ->
        val current = slots.firstOrNull { it.slot == active }?.preset ?: Preset()
        EqUiState(
            connection = conn,
            activePreset = active,
            preset = current,
            selectedPair = sel.first,
            selectedChannel = sel.second,
            linkedPairs = linked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EqUiState())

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

    fun updateBand(index: Int, band: EqBand) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val channel = state.selectedChannel
        val mirror = pair < 4 && pair in state.linkedPairs

        val updatedPair = state.preset.eqs.pairs[pair].let { p ->
            if (mirror) {
                val listA = p.channelA.toMutableList().also { it[index] = band }
                val listB = p.channelB.toMutableList().also { it[index] = band }
                p.copy(channelA = listA, channelB = listB)
            } else {
                val list = (if (channel == 0) p.channelA else p.channelB).toMutableList()
                list[index] = band
                if (channel == 0) p.copy(channelA = list) else p.copy(channelB = list)
            }
        }
        val newPairs = state.preset.eqs.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(eqs = state.preset.eqs.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val channels = if (mirror) listOf(0, 1) else listOf(channel)
                for (ch in channels) {
                    val componentIndex =
                        if (pair < 4) FilterComponentIndex.forEqBand(pair, ch, index)
                        else FilterComponentIndex.forInputEqBand(index.coerceAtMost(8))
                    writeBand(state.activePreset, componentIndex, band, address)
                }
            }
        }
    }

    /**
     * One-shot copy of [fromChannel] → [toChannel] within [pair]. Overwrites every
     * band on the destination, persists once, then issues a wire write per band.
     */
    fun copyChannel(pair: Int, fromChannel: Int, toChannel: Int) = viewModelScope.launch {
        if (pair !in 0..3 || fromChannel == toChannel) return@launch
        if (fromChannel !in 0..1 || toChannel !in 0..1) return@launch
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch

        val current = state.preset.eqs.pairs[pair]
        val source = if (fromChannel == 0) current.channelA else current.channelB
        val updatedPair = if (toChannel == 0) {
            current.copy(channelA = source.toList())
        } else {
            current.copy(channelB = source.toList())
        }
        val newPairs = state.preset.eqs.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(eqs = state.preset.eqs.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val bandCount = FilterComponentIndex.eqBandsPerChannel(pair)
                for (i in 0 until bandCount) {
                    val band = source[i]
                    val componentIndex = FilterComponentIndex.forEqBand(pair, toChannel, i)
                    writeBand(state.activePreset, componentIndex, band, address)
                }
            }
        }
    }

    private suspend fun writeBand(
        preset: PresetSlot,
        componentIndex: Int,
        band: EqBand,
        address: String,
    ) {
        val filter = BiQuadFilter(
            enabled = band.enabled,
            type = BiQuadFilter.FilterType.EQ,
            frequencyHz = band.frequencyHz,
            q = band.q,
            gainDb = band.gainDb,
            slewRate = BiQuadFilter.SlewRate.Undefined,
            qSelection = BiQuadFilter.QSelection.Undefined,
        )
        val result = connectionImpl.exchanger().writeFilter(preset, componentIndex, filter)
        result.onFailure { Timber.tag("EqVM").w(it, "writeFilter failed for EQ band") }
        result.onSuccess { presetRepo.markSynced(address, preset) }
    }
}
