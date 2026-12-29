package com.github.iscle.gladendsp.ui.feature.presets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.CrossoverEdge
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.crossoverEdge
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.domain.repository.PresetFile
import com.github.iscle.gladendsp.domain.repository.PresetFileRepository
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property imported a file that was read and waits for the user to confirm.
 * @property isWriting a preset is being sent, which takes several seconds.
 */
data class PresetsUiState(
    val model: DspModel = DspModel.Mode6to8,
    val activeSlot: PresetSlot = PresetSlot.Preset1,
    val presets: List<Summary> = emptyList(),
    val imported: Import? = null,
    val isWriting: Boolean = false,
    val message: UiText? = null,
) {
    /** @property bands crossover edges of each output pair, high-pass and low-pass. */
    data class Summary(val slot: PresetSlot, val bands: List<Pair<CrossoverEdge?, CrossoverEdge?>>, val equalizedBands: Int)

    data class Import(val slot: PresetSlot, val file: PresetFile) {
        fun isForAnother(model: DspModel): Boolean = file.model != null && file.model != model
    }
}

@HiltViewModel
class PresetsViewModel @Inject constructor(
    private val tuning: TuningRepository,
    private val files: PresetFileRepository,
) : ViewModel() {

    private data class Local(
        val imported: PresetsUiState.Import? = null,
        val isWriting: Boolean = false,
        val message: UiText? = null,
    )

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<PresetsUiState> = combine(tuning.session.filterNotNull(), local) { session, local ->
        PresetsUiState(
            model = session.model,
            activeSlot = session.activeSlot,
            presets = PresetSlot.entries.map { summarize(it, session.presets[it.ordinal], session.model) },
            imported = local.imported,
            isWriting = local.isWriting,
            message = local.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PresetsUiState())

    fun copy(from: PresetSlot, to: PresetSlot) {
        val preset = tuning.session.value?.presets?.get(from.ordinal) ?: return
        replace(to, preset, UiText(R.string.presets_copied, listOf(from.number, to.number)))
    }

    /** Reads a file; nothing changes until [confirmImport]. */
    fun openFile(uri: String, slot: PresetSlot) {
        viewModelScope.launch {
            files.read(uri)
                .onSuccess { file -> local.update { it.copy(imported = PresetsUiState.Import(slot, file)) } }
                .onFailure { error -> show(error.problem.text) }
        }
    }

    fun confirmImport() {
        val import = local.value.imported ?: return
        cancelImport()
        replace(import.slot, import.file.preset, UiText(R.string.presets_loaded, listOf(import.file.name, import.slot.number)))
    }

    fun cancelImport() = local.update { it.copy(imported = null) }

    fun export(uri: String, slot: PresetSlot, format: PresetFormat) {
        val session = tuning.session.value ?: return
        viewModelScope.launch {
            files.write(uri, format, session.presets[slot.ordinal], session.model)
                .onSuccess { show(UiText(R.string.presets_exported, listOf(slot.number))) }
                .onFailure { show(it.problem.text) }
        }
    }

    fun messageShown() = local.update { it.copy(message = null) }

    private fun replace(slot: PresetSlot, preset: Preset, success: UiText) {
        local.update { it.copy(isWriting = true) }
        viewModelScope.launch {
            val result = tuning.replaceSlot(slot, preset)
            local.update {
                it.copy(
                    isWriting = false,
                    message = result.fold({ success }, { UiText(R.string.presets_send_failed, listOf(it.problem.text)) }),
                )
            }
        }
    }

    private fun show(message: UiText) = local.update { it.copy(message = message) }

    private fun summarize(slot: PresetSlot, preset: Preset, model: DspModel) = PresetsUiState.Summary(
        slot = slot,
        bands = model.outputPairs.map { pair ->
            val filters = preset.filters(pair, 0)
            filters.crossoverEdge(FilterType.HighPass) to filters.crossoverEdge(FilterType.LowPass)
        },
        equalizedBands = model.eqPairs.sumOf { pair ->
            ChannelLayout.sides(pair).sumOf { side -> preset.eq(pair, side).count { it.enabled && it.gainDb != 0f } }
        },
    )
}
