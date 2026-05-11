package com.github.iscle.gladendsp.ui.feature.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.protocol.biquad.ChartCalculator
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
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
import javax.inject.Inject

data class ChartUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val curves: Map<Int, DoubleArray> = emptyMap(),
    val frequencyAxisHz: DoubleArray = DoubleArray(0),
    val visibleChannels: List<Int> = (0 until 8).toList(),
    val selectedChannels: Set<Int> = (0 until 8).toSet(),
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable

    override fun equals(other: Any?): Boolean = other is ChartUiState &&
            connection == other.connection &&
            curves.keys == other.curves.keys &&
            curves.all { (k, v) -> other.curves[k]?.contentEquals(v) == true } &&
            frequencyAxisHz.contentEquals(other.frequencyAxisHz) &&
            visibleChannels == other.visibleChannels &&
            selectedChannels == other.selectedChannels

    override fun hashCode(): Int = connection.hashCode()
}

@HiltViewModel
class ChartViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val presetRepo: PresetRepository,
) : ViewModel() {

    private val selectedChannels = MutableStateFlow((0 until 8).toSet())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ChartUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
        connectionRepo.state.flatMapLatest { state ->
            val address = state.editorAddress
            if (address == null) emptyFlow() else presetRepo.observeSlots(address)
        },
        selectedChannels,
    ) { conn, active, slots, selected ->
        val preset = slots.firstOrNull { it.slot == active }?.preset ?: Preset()
        val info = (conn as? ConnectionState.Connected)?.device
        val sampleRateHz = info?.sampleRateHz ?: 48_000
        val model = conn.activeModel
        val calculator = ChartCalculator(sampleRateHz.toDouble())
        val visible = visibleChannelsFor(model)
        val curves = visible.associateWith { ch ->
            calculator.responseForChannel(preset, ch, is6to8V8 = model is DspModel.Mode6to8V8)
        }
        ChartUiState(
            connection = conn,
            curves = curves,
            frequencyAxisHz = calculator.frequencyAxisHz,
            visibleChannels = visible,
            selectedChannels = selected.filter { it in visible }.toSet(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChartUiState())

    fun toggleChannel(channel: Int) {
        selectedChannels.update { current ->
            if (channel in current) current - channel else current + channel
        }
    }

    private fun visibleChannelsFor(model: DspModel?): List<Int> {
        if (model == null) return (0 until 8).toList()
        return (0 until model.outputChannels).filterNot { it in model.capabilities.channelsToHide }
    }

}
