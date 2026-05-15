package com.github.iscle.gladendsp.ui.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.usecase.DownloadDeviceConfigUseCase
import com.github.iscle.gladendsp.domain.usecase.ResetDeviceConfigUseCase
import com.github.iscle.gladendsp.domain.usecase.UploadDeviceConfigUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Backs the on-connect sync prompt. The user picks one of three directions
 * (Download / Keep / Reset); the matching use-case runs against the active
 * connection. While an operation is running the screen disables back navigation
 * to avoid mid-sync disconnects.
 */
@HiltViewModel
class SyncOnConnectViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val download: DownloadDeviceConfigUseCase,
    private val upload: UploadDeviceConfigUseCase,
    private val reset: ResetDeviceConfigUseCase,
) : ViewModel() {

    enum class Action { Download, Keep, Reset }

    data class UiState(
        val runningAction: Action? = null,
        val completed: Boolean = false,
        val error: String? = null,
        val syncedCount: Int = 0,
        val failedCount: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun run(action: Action) {
        if (_state.value.runningAction != null) return
        val address = connectionRepo.state.value.editorAddress ?: run {
            _state.update { it.copy(error = "No active connection") }
            return
        }
        if (connectionRepo.state.value !is ConnectionState.Connected) {
            _state.update { it.copy(error = "Device is no longer connected") }
            return
        }

        _state.update { it.copy(runningAction = action, error = null) }
        viewModelScope.launch {
            val (synced, failed) = runCatching {
                when (action) {
                    Action.Download -> download(address).let { it.slotsSynced to it.slotsFailed }
                    Action.Keep -> upload(address).let { it.slotsSynced to it.slotsFailed }
                    Action.Reset -> reset(address).let { it.slotsReset to it.slotsFailed }
                }
            }.getOrElse { e ->
                Timber.e(e, "sync action %s failed", action)
                _state.update {
                    it.copy(
                        runningAction = null,
                        error = e.message ?: "Sync failed",
                    )
                }
                return@launch
            }
            _state.update {
                it.copy(
                    runningAction = null,
                    completed = failed.isEmpty(),
                    syncedCount = synced.size,
                    failedCount = failed.size,
                    error = if (failed.isEmpty()) null else
                        "${failed.size} of ${PresetSlot.entries.size} slots failed",
                )
            }
        }
    }

    /** Tear down the live session — called when the user backs out of the prompt. */
    fun cancelAndDisconnect() {
        viewModelScope.launch { connectionRepo.disconnect() }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }
}
