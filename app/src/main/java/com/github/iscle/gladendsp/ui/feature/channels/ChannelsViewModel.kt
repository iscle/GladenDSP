package com.github.iscle.gladendsp.ui.feature.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.usecase.ComputeTimeAlignmentUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChannelsUiState(
    val model: DspModel = DspModel.Mode6to8,
    val channels: List<Channel> = emptyList(),
    val selected: Int = 0,
    val linked: Set<Int> = emptySet(),
    val delayUnit: DelayUnit = DelayUnit.Milliseconds,
) {
    data class Channel(
        val index: Int,
        val rawLevel: Int,
        val levelDb: Double,
        val isMuted: Boolean,
        val isInverted: Boolean,
        val delayUnits: Int,
    )

    val selectedChannel: Channel? get() = channels.getOrNull(selected)
}

@HiltViewModel
class ChannelsViewModel @Inject constructor(
    private val tuning: TuningRepository,
    private val settings: SettingsRepository,
    private val computeAlignment: ComputeTimeAlignmentUseCase,
) : ViewModel() {

    private val selected = MutableStateFlow(0)
    private val linked = MutableStateFlow(emptySet<Int>())

    val uiState: StateFlow<ChannelsUiState> = combine(
        tuning.session.filterNotNull(), selected, linked, settings.settings,
    ) { session, selected, linked, settings ->
        val preset = session.preset
        ChannelsUiState(
            model = session.model,
            channels = session.model.outputs.map { ch ->
                ChannelsUiState.Channel(
                    index = ch,
                    rawLevel = preset.levels.rawLevels[ch],
                    levelDb = session.model.levelDb(preset.levels.rawLevels[ch]),
                    isMuted = preset.levels.mutes[ch],
                    isInverted = preset.phase.isInverted(ch),
                    delayUnits = preset.timeDelay.unitsPerChannel[ch],
                )
            },
            selected = selected,
            linked = linked,
            delayUnit = settings.delayUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChannelsUiState())

    fun select(channel: Int) {
        selected.value = channel
    }

    /** Adds or removes a channel from the group that moves together. */
    fun toggleLink(channel: Int) = linked.update { if (channel in it) it - channel else it + channel }

    /** Linked channels move by the same amount and stop together, so their balance never changes. */
    fun setLevel(channel: Int, raw: Int) = edit(channel) { preset, group ->
        val levels = preset.levels
        val shift = (raw - levels.rawLevels[channel]).coerceShift(group.map { levels.rawLevels[it] }, LevelSettings.RAW_RANGE)
        preset.copy(levels = group.fold(levels) { acc, ch -> acc.withLevel(ch, levels.rawLevels[ch] + shift) })
    }

    fun setDelay(channel: Int, units: Int) = edit(channel) { preset, group ->
        val delays = preset.timeDelay
        val shift = (units - delays.unitsPerChannel[channel])
            .coerceShift(group.map { delays.unitsPerChannel[it] }, TimeDelaySettings.UNIT_RANGE)
        preset.copy(timeDelay = group.fold(delays) { acc, ch -> acc.withChannel(ch, delays.unitsPerChannel[ch] + shift) })
    }

    fun setMuted(channel: Int, muted: Boolean) = edit(channel) { preset, group ->
        preset.copy(levels = group.fold(preset.levels) { acc, ch -> acc.withMute(ch, muted) })
    }

    fun setInverted(channel: Int, inverted: Boolean) = edit(channel) { preset, group ->
        preset.copy(phase = group.fold(preset.phase) { acc, ch -> acc.withChannel(ch, inverted) })
    }

    fun setDelayUnit(unit: DelayUnit) {
        viewModelScope.launch { settings.setDelayUnit(unit) }
    }

    /** @param distancesCm distance from each output's speaker to the listener, null where not measured. */
    fun alignTo(distancesCm: List<Double?>) = tuning.edit {
        it.copy(timeDelay = computeAlignment(it.timeDelay, distancesCm))
    }

    private fun edit(channel: Int, transform: (Preset, group: Set<Int>) -> Preset) {
        val group = linked.value.takeIf { channel in it } ?: setOf(channel)
        tuning.edit { transform(it, group) }
    }

    private fun Int.coerceShift(values: List<Int>, range: IntRange): Int =
        coerceIn(range.first - values.min(), range.last - values.max())
}
