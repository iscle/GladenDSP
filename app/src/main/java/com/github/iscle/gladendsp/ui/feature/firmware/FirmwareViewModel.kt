package com.github.iscle.gladendsp.ui.feature.firmware

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.usecase.UpdateFirmwareUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class FirmwareUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val pickedUri: Uri? = null,
    val pickedSize: Long = 0L,
    val pickedName: String? = null,
    val sentBytes: Long = 0L,
    val isUploading: Boolean = false,
    val isDone: Boolean = false,
    val errorMessage: String? = null,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val progressFraction: Float get() = if (pickedSize > 0) (sentBytes.toFloat() / pickedSize) else 0f
}

@HiltViewModel
class FirmwareViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val updateFirmware: UpdateFirmwareUseCase,
    @ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    private val transient = MutableStateFlow(FirmwareUiState())

    val uiState: StateFlow<FirmwareUiState> = combine(connectionRepo.state, transient) { conn, t ->
        t.copy(connection = conn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FirmwareUiState())

    fun setPickedFile(uri: Uri?) {
        if (uri == null) {
            transient.update { it.copy(pickedUri = null, pickedSize = 0L, pickedName = null) }
            return
        }
        val (name, size) = readMetadata(uri, context.contentResolver)
        transient.update {
            it.copy(
                pickedUri = uri,
                pickedSize = size,
                pickedName = name,
                sentBytes = 0L,
                isDone = false,
                errorMessage = null,
            )
        }
    }

    fun upload() = viewModelScope.launch {
        val state = transient.value
        val uri = state.pickedUri ?: return@launch
        transient.update {
            it.copy(
                isUploading = true,
                isDone = false,
                errorMessage = null,
                sentBytes = 0L
            )
        }
        val stream = context.contentResolver.openInputStream(uri) ?: run {
            transient.update {
                it.copy(
                    isUploading = false,
                    errorMessage = "Couldn't open the firmware file"
                )
            }
            return@launch
        }
        updateFirmware.upload(stream, state.pickedSize).collect { event ->
            when (event) {
                is UpdateFirmwareUseCase.Event.Progress ->
                    transient.update { it.copy(sentBytes = event.sent) }

                UpdateFirmwareUseCase.Event.Done ->
                    transient.update { it.copy(isUploading = false, isDone = true) }

                is UpdateFirmwareUseCase.Event.Failed -> {
                    Timber.tag("FirmwareVM").w("upload failed: %s", event.message)
                    transient.update { it.copy(isUploading = false, errorMessage = event.message) }
                }
            }
        }
    }

    fun dismissError() {
        transient.update { it.copy(errorMessage = null) }
    }

    private fun readMetadata(uri: Uri, resolver: ContentResolver): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }
}
