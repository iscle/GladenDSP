package com.github.iscle.gladendsp.ui.feature.delay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DelayRepository
import com.github.iscle.gladendsp.domain.usecase.ComputeTimeAlignmentUseCase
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

enum class DistanceUnit { CM, IN }

data class DelayUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val delays: TimeDelaySettings = TimeDelaySettings(),
    val visibleChannels: List<Int> = (0 until TimeDelaySettings.CHANNEL_COUNT).toList(),
    val sampleRateHz: Int = 48_000,
    val distancesMm: List<Int> = List(TimeDelaySettings.CHANNEL_COUNT) { 0 },
    val distanceUnit: DistanceUnit = DistanceUnit.CM,
    val computedDelays: TimeDelaySettings = TimeDelaySettings(),
    val isApplyingDistances: Boolean = false,
    val distanceToast: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
}

private data class DistanceCalculatorState(
    val distancesMm: List<Int> = List(TimeDelaySettings.CHANNEL_COUNT) { 0 },
    val unit: DistanceUnit = DistanceUnit.CM,
    val isApplying: Boolean = false,
    val toast: String? = null,
)

@HiltViewModel
class DelayViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val delayRepo: DelayRepository,
    private val compute: ComputeTimeAlignmentUseCase,
) : ViewModel() {

    private val calculator = MutableStateFlow(DistanceCalculatorState())

    val uiState: StateFlow<DelayUiState> =
        combine(connectionRepo.state, delayRepo.delays, calculator) { conn, delays, calc ->
            val connected = conn as? ConnectionState.Connected
            DelayUiState(
                connection = conn,
                delays = delays,
                visibleChannels = visibleChannelsFor(conn.activeModel),
                sampleRateHz = connected?.device?.sampleRateHz ?: 48_000,
                distancesMm = calc.distancesMm,
                distanceUnit = calc.unit,
                computedDelays = compute(calc.distancesMm.toIntArray()),
                isApplyingDistances = calc.isApplying,
                distanceToast = calc.toast,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DelayUiState())

    fun setUnits(channel: Int, units: Int) {
        delayRepo.setChannelUnits(channel, units)
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        calculator.update { it.copy(unit = unit) }
    }

    fun setDistance(channel: Int, rawInput: String) {
        val value = rawInput.replace(',', '.').toDoubleOrNull()
        val unit = calculator.value.unit
        val mm = if (value == null || value < 0.0) 0 else when (unit) {
            DistanceUnit.CM -> compute.cmToMm(value)
            DistanceUnit.IN -> compute.inchesToMm(value)
        }
        calculator.update { state ->
            state.copy(distancesMm = state.distancesMm.toMutableList().also { it[channel] = mm })
        }
    }

    fun applyComputedDelays() = viewModelScope.launch {
        calculator.update { it.copy(isApplying = true, toast = null) }
        val computed = compute(calculator.value.distancesMm.toIntArray())
        delayRepo.setAll(computed)
        val result = delayRepo.flush()
        result
            .onSuccess {
                calculator.update {
                    it.copy(
                        isApplying = false,
                        toast = "Applied to active preset"
                    )
                }
            }
            .onFailure { e ->
                Timber.tag("DelayVM").w(e, "apply computed delays failed")
                calculator.update {
                    it.copy(
                        isApplying = false,
                        toast = "Couldn't apply: ${e.message}"
                    )
                }
            }
    }

    fun dismissDistanceToast() {
        calculator.update { it.copy(toast = null) }
    }

    private fun visibleChannelsFor(model: com.github.iscle.gladendsp.domain.model.DspModel?): List<Int> {
        if (model == null) return (0 until TimeDelaySettings.CHANNEL_COUNT).toList()
        return (0 until model.outputChannels).filterNot { it in model.capabilities.channelsToHide }
    }
}
