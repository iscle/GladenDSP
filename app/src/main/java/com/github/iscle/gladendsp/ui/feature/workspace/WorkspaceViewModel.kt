package com.github.iscle.gladendsp.ui.feature.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.SyncStatus
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** @property sync null while working offline. */
data class WorkspaceUiState(
    val modelName: String = "",
    val activeSlot: PresetSlot = PresetSlot.Preset1,
    val sync: SyncStatus? = null,
    val message: String? = null,
)

/** What stays on screen whichever tab is open: the processor, its state and the active preset. */
@HiltViewModel
class WorkspaceViewModel @Inject constructor(private val tuning: TuningRepository) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<WorkspaceUiState> = combine(tuning.session.filterNotNull(), message) { session, message ->
        WorkspaceUiState(
            modelName = session.model.displayName,
            activeSlot = session.activeSlot,
            sync = session.sync.takeIf { session.isOnDevice },
            message = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkspaceUiState())

    fun selectSlot(slot: PresetSlot) {
        viewModelScope.launch {
            tuning.selectSlot(slot).onFailure { message.value = "Could not switch to preset ${slot.number}: ${it.message}" }
        }
    }

    fun messageShown() {
        message.value = null
    }

    fun retry() = tuning.retry()
}
