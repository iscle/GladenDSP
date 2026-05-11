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

/**
 * Per-pair / per-band default values, matching the Windows app:
 *  - `DataSingleEQ` constructor → `enabled = true`, `q = 4.0`, `gainDb = 0`
 *  - `EQ2Channel.GetDefaultFC` per-band frequency tables (`_fcListCh12/34/5678`)
 */
private object EqDefaults {
    const val DEFAULT_Q = 4.0
    const val DEFAULT_GAIN_DB = 0f
    const val DEFAULT_ENABLED = true

    // _fcListCh12 — Pair 0 (30 bands)
    private val FC_PAIR_0 = intArrayOf(
        25, 31, 40, 50, 63, 80, 100, 125, 160, 200,
        250, 315, 400, 500, 630, 800, 1000, 1250, 1600, 2000,
        2500, 3150, 4000, 5000, 6300, 8000, 10000, 12500, 16000, 20000,
    )
    // _fcListCh34 — Pair 1 (25 bands)
    private val FC_PAIR_1 = intArrayOf(
        50, 63, 80, 100, 125, 160, 200, 250, 315, 400,
        500, 630, 800, 1000, 1250, 1600, 2000, 2500, 3150, 4000,
        5000, 6300, 8000, 10000, 12500,
    )
    // _fcListCh5678 — Pair 2, 3, and Input (9 bands each)
    private val FC_PAIR_2_3_INPUT = intArrayOf(
        50, 100, 200, 400, 800, 1600, 3200, 6400, 12800,
    )

    fun defaultFrequency(pair: Int, bandIndex: Int): Int {
        val table = when (pair) {
            0 -> FC_PAIR_0
            1 -> FC_PAIR_1
            2, 3, 4 -> FC_PAIR_2_3_INPUT
            else -> return 1_000
        }
        return table.getOrElse(bandIndex) { 1_000 }
    }

    fun defaultBand(pair: Int, bandIndex: Int): EqBand = EqBand(
        enabled = DEFAULT_ENABLED,
        frequencyHz = defaultFrequency(pair, bandIndex),
        q = DEFAULT_Q,
        gainDb = DEFAULT_GAIN_DB,
    )
}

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

    /** Bands of the non-selected channel within the current pair; empty for input. */
    val otherChannelBands: List<EqBand>
        get() = if (selectedPair < 4) {
            preset.eqs.pairs.getOrNull(selectedPair)?.let {
                if (selectedChannel == 0) it.channelB else it.channelA
            }?.take(bandsForSelection) ?: emptyList()
        } else emptyList()

    /** Only stereo pairs (0..3) can be linked; the input bank is single-channel. */
    val isCurrentPairLinked: Boolean
        get() = selectedPair < 4 && selectedPair in linkedPairs

    /**
     * True when the pair is linked but A and B aren't actually identical. Existing
     * differences aren't auto-resolved on link toggle — only future edits mirror —
     * so the UI should surface the divergence.
     */
    val isCurrentPairOutOfSync: Boolean
        get() = isCurrentPairLinked && bandsList != otherChannelBands

    /** True when any band on the current pair is enabled (the EQ has effect). */
    val isEqOnForCurrentPair: Boolean
        get() = bandsList.any { it.enabled } ||
            (selectedPair < 4 && otherChannelBands.any { it.enabled })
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

    /**
     * Reset a single band to the Windows defaults for this pair/index.
     * Mirrors to both channels when the pair is linked, otherwise only touches
     * the currently selected channel.
     */
    fun resetBand(index: Int) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val channel = state.selectedChannel
        val defaultBand = EqDefaults.defaultBand(pair, index)
        val mirror = pair < 4 && pair in state.linkedPairs

        val updatedPair = state.preset.eqs.pairs[pair].let { p ->
            if (mirror) {
                val listA = p.channelA.toMutableList().also { it[index] = defaultBand }
                val listB = p.channelB.toMutableList().also { it[index] = defaultBand }
                p.copy(channelA = listA, channelB = listB)
            } else {
                val list = (if (channel == 0) p.channelA else p.channelB).toMutableList()
                list[index] = defaultBand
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
                    writeBand(state.activePreset, componentIndex, defaultBand, address)
                }
            }
        }
    }

    /**
     * Master EQ on/off for the current pair — flips every band's enabled flag
     * to [enabled]. Matches `btnEQonoff_Click` in `frmEQ.cs`: per-pair scope,
     * affects both channels for stereo pairs, no original-state restoration.
     */
    fun setEqEnabledForCurrentPair(enabled: Boolean) = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val bandCount = FilterComponentIndex.eqBandsPerChannel(pair.coerceAtMost(3))

        val updatedPair = state.preset.eqs.pairs[pair].let { p ->
            val newA = p.channelA.mapIndexed { i, b ->
                if (i < bandCount) b.copy(enabled = enabled) else b
            }
            val newB = p.channelB.mapIndexed { i, b ->
                if (i < bandCount) b.copy(enabled = enabled) else b
            }
            if (pair < 4) p.copy(channelA = newA, channelB = newB)
            else p.copy(channelA = newA)
        }
        val newPairs = state.preset.eqs.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(eqs = state.preset.eqs.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val channels = if (pair < 4) listOf(0, 1) else listOf(0)
                for (ch in channels) {
                    val list = if (ch == 0) updatedPair.channelA else updatedPair.channelB
                    for (i in 0 until bandCount) {
                        val componentIndex =
                            if (pair < 4) FilterComponentIndex.forEqBand(pair, ch, i)
                            else FilterComponentIndex.forInputEqBand(i.coerceAtMost(8))
                        writeBand(state.activePreset, componentIndex, list[i], address)
                    }
                }
            }
        }
    }

    /**
     * Reset every band on the current pair to defaults. For stereo pairs (0..3)
     * both channels are reset together, matching `EQ2Channel.Reset()`.
     */
    fun resetAllBands() = viewModelScope.launch {
        val state = uiState.value
        if (!state.isEditable) return@launch
        val address = state.connection.editorAddress ?: return@launch
        val pair = state.selectedPair
        val bandCount = FilterComponentIndex.eqBandsPerChannel(pair.coerceAtMost(3))
        val defaults = List(bandCount) { EqDefaults.defaultBand(pair, it) }

        val updatedPair = state.preset.eqs.pairs[pair].let { p ->
            if (pair < 4) {
                val newA = p.channelA.toMutableList().apply {
                    for (i in 0 until bandCount) this[i] = defaults[i]
                }
                val newB = p.channelB.toMutableList().apply {
                    for (i in 0 until bandCount) this[i] = defaults[i]
                }
                p.copy(channelA = newA, channelB = newB)
            } else {
                val newA = p.channelA.toMutableList().apply {
                    for (i in 0 until bandCount) this[i] = defaults[i]
                }
                p.copy(channelA = newA)
            }
        }
        val newPairs = state.preset.eqs.pairs.toMutableList().also { it[pair] = updatedPair }
        val newPreset = state.preset.copy(eqs = state.preset.eqs.copy(pairs = newPairs))
        presetRepo.saveSlot(address, state.activePreset, newPreset, markDirty = true)

        if (state.connection.isOnDevice) {
            withContext(io) {
                val channels = if (pair < 4) listOf(0, 1) else listOf(0)
                for (ch in channels) {
                    for (i in 0 until bandCount) {
                        val componentIndex =
                            if (pair < 4) FilterComponentIndex.forEqBand(pair, ch, i)
                            else FilterComponentIndex.forInputEqBand(i.coerceAtMost(8))
                        writeBand(state.activePreset, componentIndex, defaults[i], address)
                    }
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
