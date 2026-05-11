package com.github.iscle.gladendsp.ui.feature.timealign

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.model.DspModel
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

data class TimeAlignUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val distancesMm: IntArray = IntArray(TimeDelaySettings.CHANNEL_COUNT),
    val unit: DistanceUnit = DistanceUnit.CM,
    val previewDelays: TimeDelaySettings = TimeDelaySettings(),
    val visibleChannels: List<Int> = (0 until TimeDelaySettings.CHANNEL_COUNT).toList(),
    val isApplying: Boolean = false,
    val toast: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable

    /** Convert the internal mm value to the current unit, rounded for display. */
    fun displayValue(channel: Int): String {
        val mm = distancesMm[channel]
        return when (unit) {
            DistanceUnit.CM -> "%.1f".format(mm / 10.0)
            DistanceUnit.IN -> "%.2f".format(mm / 25.4)
        }
    }

    override fun equals(other: Any?): Boolean = other is TimeAlignUiState &&
        connection == other.connection &&
        distancesMm.contentEquals(other.distancesMm) &&
        unit == other.unit &&
        previewDelays == other.previewDelays &&
        visibleChannels == other.visibleChannels &&
        isApplying == other.isApplying &&
        toast == other.toast

    override fun hashCode(): Int {
        var h = connection.hashCode()
        h = 31 * h + distancesMm.contentHashCode()
        h = 31 * h + unit.hashCode()
        h = 31 * h + previewDelays.hashCode()
        h = 31 * h + visibleChannels.hashCode()
        h = 31 * h + isApplying.hashCode()
        h = 31 * h + (toast?.hashCode() ?: 0)
        return h
    }
}

@HiltViewModel
class TimeAlignViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val delayRepo: DelayRepository,
    private val compute: ComputeTimeAlignmentUseCase,
) : ViewModel() {

    private val transient = MutableStateFlow(TimeAlignUiState())

    val uiState: StateFlow<TimeAlignUiState> = combine(connectionRepo.state, transient) { conn, t ->
        t.copy(
            connection = conn,
            visibleChannels = visibleChannelsFor(conn.activeModel),
            previewDelays = compute(t.distancesMm),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimeAlignUiState())

    fun setUnit(unit: DistanceUnit) {
        transient.update { it.copy(unit = unit) }
    }

    fun setDistance(channel: Int, rawInput: String) {
        val value = rawInput.replace(',', '.').toDoubleOrNull()
        val mm = if (value == null || value < 0.0) 0 else when (transient.value.unit) {
            DistanceUnit.CM -> compute.cmToMm(value)
            DistanceUnit.IN -> compute.inchesToMm(value)
        }
        transient.update { state ->
            state.copy(distancesMm = state.distancesMm.copyOf().also { it[channel] = mm })
        }
    }

    fun applyToActivePreset() = viewModelScope.launch {
        transient.update { it.copy(isApplying = true, toast = null) }
        delayRepo.setAll(compute(transient.value.distancesMm))
        val result = delayRepo.flush()
        result
            .onSuccess { transient.update { it.copy(isApplying = false, toast = "Applied to active preset") } }
            .onFailure { e ->
                Timber.tag("TimeAlignVM").w(e, "apply failed")
                transient.update { it.copy(isApplying = false, toast = "Couldn't apply: ${e.message}") }
            }
    }

    fun dismissToast() {
        transient.update { it.copy(toast = null) }
    }

    private fun visibleChannelsFor(model: DspModel?): List<Int> {
        if (model == null) return (0 until TimeDelaySettings.CHANNEL_COUNT).toList()
        return (0 until model.outputChannels).filterNot { it in model.capabilities.channelsToHide }
    }
}
