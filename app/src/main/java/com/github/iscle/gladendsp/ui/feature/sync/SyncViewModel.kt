package com.github.iscle.gladendsp.ui.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PhoneCopies
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.repository.TuningSource
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property isErased the processor has never held presets, so there is nothing to load.
 * @property transfer what is under way, null while the user is choosing.
 */
data class SyncUiState(
    val deviceName: String = "",
    val copies: PhoneCopies = PhoneCopies(),
    val isErased: Boolean = false,
    val transfer: Transfer? = null,
    val error: UiText? = null,
    val isDone: Boolean = false,
) {
    /** @property progress 0..1. */
    data class Transfer(val isUpload: Boolean, val progress: Float)
}

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val connection: ConnectionRepository,
    private val tuning: TuningRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SyncUiState((connection.state.value as? ConnectionState.Connected)?.device?.model?.displayName.orEmpty()),
    )
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            val copies = tuning.phoneCopies()
            _uiState.update { it.copy(copies = copies) }
        }
    }

    fun load() = transfer(isUpload = false) { tuning.loadFromDevice(it) }

    fun send(source: TuningSource) = transfer(isUpload = true) { tuning.sendToDevice(source, it) }

    fun cancel() {
        job?.cancel()
        _uiState.update { it.copy(transfer = null, error = UiText(R.string.sync_unfinished).takeIf { _ -> it.transfer?.isUpload == true }) }
    }

    fun disconnect() {
        viewModelScope.launch { connection.disconnect() }
    }

    private fun transfer(isUpload: Boolean, run: suspend (onProgress: (Float) -> Unit) -> Result<Unit>) {
        if (job?.isActive == true) return
        _uiState.update { it.copy(transfer = SyncUiState.Transfer(isUpload, 0f), error = null) }
        job = viewModelScope.launch {
            val result = run { progress -> _uiState.update { it.copy(transfer = SyncUiState.Transfer(isUpload, progress)) } }
            _uiState.update { state ->
                val error = result.exceptionOrNull()
                state.copy(
                    transfer = null,
                    isDone = result.isSuccess,
                    isErased = state.isErased || error is UninitializedDeviceException,
                    error = when {
                        error == null || error is UninitializedDeviceException -> null
                        isUpload -> UiText(R.string.sync_failed_unfinished, listOf(error.problem.text))
                        else -> error.problem.text
                    },
                )
            }
        }
    }
}
