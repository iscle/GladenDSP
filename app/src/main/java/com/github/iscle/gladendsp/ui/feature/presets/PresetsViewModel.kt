package com.github.iscle.gladendsp.ui.feature.presets

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.presetio.PresetFile
import com.github.iscle.gladendsp.data.presetio.PresetJsonCodec
import com.github.iscle.gladendsp.data.presetio.PresetXmlCodec
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

data class PresetsUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val slots: List<PresetRepository.SlotSnapshot> = PresetSlot.entries.map { slot ->
        PresetRepository.SlotSnapshot(slot, Preset(), false, 0L, 0L)
    },
    val toast: String? = null,
    val pendingImport: PendingImport? = null,
)

/** Holds a parsed preset file waiting for the user to pick a destination slot. */
data class PendingImport(
    val sourceLabel: String,
    val presetModelKey: String,
    val preset: Preset,
)

@HiltViewModel
class PresetsViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val presetRepo: PresetRepository,
    private val jsonCodec: PresetJsonCodec,
    private val xmlCodec: PresetXmlCodec,
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val transientToast = MutableStateFlow<String?>(null)
    private val pendingImport = MutableStateFlow<PendingImport?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<PresetsUiState> =
        combine(
            connectionRepo.state,
            connectionRepo.activePreset,
            connectionRepo.state.flatMapLatest { state ->
                val address = (state as? ConnectionState.Connected)?.address
                if (address == null) emptyFlow() else presetRepo.observeSlots(address)
            }.distinctUntilChanged(),
            transientToast,
            pendingImport,
        ) { conn, active, slots, toast, pending ->
            PresetsUiState(
                connection = conn,
                activePreset = active,
                slots = slots,
                toast = toast,
                pendingImport = pending,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PresetsUiState())

    fun switchTo(slot: PresetSlot) = viewModelScope.launch {
        connectionRepo.setActivePreset(slot)
            .onFailure { Timber.tag("PresetsVM").w(it, "preset switch failed") }
    }

    fun copy(from: PresetSlot, to: PresetSlot) = viewModelScope.launch {
        val address = currentAddress() ?: return@launch flash("Connect to a device first")
        presetRepo.copySlot(address, from, to)
        flash("Copied ${from.ordinal + 1} → ${to.ordinal + 1}")
    }

    /** Read a SAF Uri and parse it as either JSON or XML (sniffed by leading bytes). */
    fun openFileForImport(uri: Uri, displayName: String?) = viewModelScope.launch {
        val result = readAndParse(uri)
        result
            .onSuccess {
                pendingImport.value =
                    PendingImport(displayName ?: uri.toString(), it.first, it.second)
            }
            .onFailure { flash("Couldn't read preset: ${it.message}") }
    }

    fun cancelImport() {
        pendingImport.value = null
    }

    fun confirmImport(slot: PresetSlot) = viewModelScope.launch {
        val pending = pendingImport.value ?: return@launch
        val address = currentAddress() ?: run {
            flash("Connect to a device first")
            return@launch
        }
        presetRepo.saveSlot(address, slot, pending.preset, markDirty = true)
        pendingImport.value = null
        flash("Imported into slot ${slot.ordinal + 1}")
    }

    fun exportSlot(slot: PresetSlot, uri: Uri, format: ExportFormat) = viewModelScope.launch {
        val address = currentAddress() ?: return@launch flash("Connect to a device first")
        val snapshot = presetRepo.readSlot(address, slot)
            ?: PresetRepository.SlotSnapshot(slot, Preset(), false, 0L, 0L)
        val model = (connectionRepo.state.value as? ConnectionState.Connected)?.device?.model
            ?: DspModel.Mode6to8

        val text = when (format) {
            ExportFormat.Json -> jsonCodec.encode(
                jsonCodec.wrap(
                    snapshot.preset,
                    "Preset ${slot.ordinal + 1}",
                    model,
                    BuildConfigVersion
                ),
            )

            ExportFormat.WindowsXml -> xmlCodec.encode(snapshot.preset)
        }
        withContext(io) {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")
                    ?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    ?: error("Couldn't open destination")
            }.onSuccess { flash("Exported slot ${slot.ordinal + 1}") }
                .onFailure { flash("Export failed: ${it.message}") }
        }
    }

    fun dismissToast() {
        transientToast.value = null
    }

    enum class ExportFormat { Json, WindowsXml }

    private suspend fun readAndParse(uri: Uri): Result<Pair<String, Preset>> = withContext(io) {
        runCatching {
            val text =
                context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                    ?: error("Couldn't open source")
            val trimmed = text.trimStart()
            if (trimmed.startsWith("<")) {
                val preset = xmlCodec.decode(trimmed).getOrThrow()
                // We can't recover the source model from XML; assume current device model on import.
                val modelKey =
                    (connectionRepo.state.value as? ConnectionState.Connected)?.device?.model?.key
                        ?: ""
                modelKey to preset
            } else {
                val file: PresetFile = jsonCodec.decode(trimmed).getOrThrow()
                file.modelKey to file.preset
            }
        }
    }

    private fun flash(message: String) {
        transientToast.value = message
    }

    private fun currentAddress(): String? =
        (connectionRepo.state.value as? ConnectionState.Connected)?.address

    private companion object {
        const val BuildConfigVersion = "1.0"
    }
}
