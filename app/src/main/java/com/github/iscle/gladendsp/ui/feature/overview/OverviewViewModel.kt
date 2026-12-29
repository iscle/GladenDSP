package com.github.iscle.gladendsp.ui.feature.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.di.DefaultDispatcher
import com.github.iscle.gladendsp.domain.dsp.FrequencyResponse
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.CrossoverEdge
import com.github.iscle.gladendsp.domain.model.crossoverEdge
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.repository.TuningSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class OverviewUiState(
    val frequenciesHz: DoubleArray = DoubleArray(0),
    val outputs: List<Output> = emptyList(),
    val delayUnit: DelayUnit = DelayUnit.Milliseconds,
) {
    /** @property isShown whether the curve is drawn; a muted channel never is. */
    data class Output(
        val channel: Int,
        val curve: DoubleArray,
        val isShown: Boolean,
        val isMuted: Boolean,
        val isInverted: Boolean,
        val levelDb: Double,
        val delayUnits: Int,
        val highPass: CrossoverEdge?,
        val lowPass: CrossoverEdge?,
    )
}

@HiltViewModel
class OverviewViewModel @Inject constructor(
    tuning: TuningRepository,
    settings: SettingsRepository,
    @DefaultDispatcher cpu: CoroutineDispatcher,
) : ViewModel() {

    private val hidden = MutableStateFlow(emptySet<Int>())
    private val axis = FrequencyResponse.logAxis(CURVE_POINTS)

    val uiState: StateFlow<OverviewUiState> =
        combine(tuning.session.filterNotNull().conflate(), hidden, settings.settings) { session, hidden, settings ->
            session.toUiState(hidden, settings.delayUnit)
        }.flowOn(cpu).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OverviewUiState())

    fun toggle(channel: Int) = hidden.update { if (channel in it) it - channel else it + channel }

    private fun TuningSession.toUiState(hidden: Set<Int>, unit: DelayUnit): OverviewUiState {
        val response = FrequencyResponse(sampleRateHz.toDouble(), axis)
        return OverviewUiState(
            frequenciesHz = axis,
            delayUnit = unit,
            outputs = model.outputs.map { channel ->
                val filters = preset.filters(ChannelLayout.pairOf(channel), ChannelLayout.sideOf(channel))
                val muted = preset.levels.mutes[channel]
                OverviewUiState.Output(
                    channel = channel,
                    curve = response.ofChannel(preset, model, channel),
                    isShown = channel !in hidden && !muted,
                    isMuted = muted,
                    isInverted = preset.phase.isInverted(channel),
                    levelDb = model.levelDb(preset.levels.rawLevels[channel]),
                    delayUnits = preset.timeDelay.unitsPerChannel[channel],
                    highPass = filters.crossoverEdge(FilterType.HighPass),
                    lowPass = filters.crossoverEdge(FilterType.LowPass),
                )
            },
        )
    }

    private companion object {
        const val CURVE_POINTS = 160
    }
}
