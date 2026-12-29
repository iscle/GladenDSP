package com.github.iscle.gladendsp.ui.feature.inputs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class InputsUiState(
    val model: DspModel = DspModel.Mode6to8,
    val source: MixerSource = MixerSource.Main,
    val mixer: MixerSettings = MixerSettings(),
) {
    val input: MixerSettings.MixerInput get() = mixer.inputs[source.ordinal]
}

@HiltViewModel
class InputsViewModel @Inject constructor(private val tuning: TuningRepository) : ViewModel() {

    private val source = MutableStateFlow(MixerSource.Main)

    val uiState: StateFlow<InputsUiState> = combine(tuning.session.filterNotNull(), source) { session, source ->
        InputsUiState(session.model, source, session.preset.mixer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InputsUiState())

    fun selectSource(source: MixerSource) {
        this.source.value = source
    }

    fun setCell(output: Int, input: Int, percent: Int) = editInput { it.withCell(output, input, percent) }

    fun setEnabled(enabled: Boolean) = editInput { it.copy(enabled = enabled) }

    /** @param sensitivity 0 needs a loud signal to switch over, 1 reacts to the faintest. */
    fun setSensitivity(sensitivity: Float) = editInput { it.copy(threshold = thresholdFor(sensitivity)) }

    fun setOffDelay(steps: Int) = editMixer { it.copy(offDelaySteps = steps.coerceIn(MixerSettings.OFF_DELAY_RANGE)) }

    fun setVolumeAdaption(enabled: Boolean) = tuning.setVolumeAdaption(enabled)

    private fun editInput(transform: (MixerSettings.MixerInput) -> MixerSettings.MixerInput) {
        val source = source.value
        editMixer { it.withInput(source, transform) }
    }

    private fun editMixer(transform: (MixerSettings) -> MixerSettings) =
        tuning.edit { it.copy(mixer = transform(it.mixer)) }

    companion object {
        private val RANGE = MixerSettings.THRESHOLD_RANGE

        /** The device stores the level that must be exceeded, so the scale runs backwards. */
        fun sensitivityOf(threshold: Int): Float = (RANGE.last - threshold) / (RANGE.last - RANGE.first).toFloat()

        private fun thresholdFor(sensitivity: Float): Int =
            (RANGE.last - Math.round(sensitivity * (RANGE.last - RANGE.first))).coerceIn(RANGE)
    }
}
