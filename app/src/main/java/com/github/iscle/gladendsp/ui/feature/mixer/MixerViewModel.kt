package com.github.iscle.gladendsp.ui.feature.mixer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.connection.editorAddress
import com.github.iscle.gladendsp.domain.connection.isEditable
import com.github.iscle.gladendsp.domain.connection.isOnDevice
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

data class MixerUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val activePreset: PresetSlot = PresetSlot.Preset1,
    val mixer: MixerSettings = MixerSettings(),
    val selectedInput: Int = 0,
    val mixerSupported: Boolean = true,
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isEditable: Boolean get() = connection.isEditable
}

@HiltViewModel
class MixerViewModel @Inject constructor(
    private val connectionRepo: ConnectionRepository,
    private val presetRepo: PresetRepository,
    private val connectionImpl: ConnectionRepositoryImpl,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val selectedInput = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MixerUiState> = combine(
        connectionRepo.state,
        connectionRepo.activePreset,
        connectionRepo.state.flatMapLatest { state ->
            val address = state.editorAddress
            if (address == null) emptyFlow() else presetRepo.observeSlots(address)
        },
        selectedInput,
    ) { conn, active, slots, input ->
        val preset = slots.firstOrNull { it.slot == active }?.preset ?: Preset()
        val supported = conn.activeModel?.capabilities?.supportsMixer ?: true
        MixerUiState(
            connection = conn,
            activePreset = active,
            mixer = preset.mixer,
            selectedInput = input,
            mixerSupported = supported,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MixerUiState())

    fun selectInput(input: Int) {
        selectedInput.value = input
    }

    fun setMatrixCell(input: Int, cell: Int, value: Int) = updateMatrix(input) { it[cell] = value }

    fun setVolumeAdaption(enabled: Boolean) = viewModelScope.launch {
        val (preset, address) = currentPresetWithAddress() ?: return@launch
        val newPreset = preset.copy(mixer = preset.mixer.copy(volumeAdaption = enabled))
        presetRepo.saveSlot(address, uiState.value.activePreset, newPreset, markDirty = true)
        if (uiState.value.connection.isOnDevice) withContext(io) {
            val result =
                connectionImpl.exchanger().writeVolumeAdaption(uiState.value.activePreset, enabled)
            result.onFailure { Timber.tag("MixerVM").w(it, "vol-adaption write failed") }
        }
    }

    fun setInputEnabled(input: Int, enabled: Boolean) = viewModelScope.launch {
        val (preset, address) = currentPresetWithAddress() ?: return@launch
        val newInputs = preset.mixer.inputs.mapIndexed { i, mi ->
            if (i == input) mi.copy(enabled = enabled) else mi
        }
        val newPreset = preset.copy(mixer = preset.mixer.copy(inputs = newInputs))
        presetRepo.saveSlot(address, uiState.value.activePreset, newPreset, markDirty = true)
        if (uiState.value.connection.isOnDevice) flushThresholds(newPreset.mixer)
    }

    fun setInputThreshold(input: Int, threshold: Int) = viewModelScope.launch {
        val (preset, address) = currentPresetWithAddress() ?: return@launch
        val newInputs = preset.mixer.inputs.mapIndexed { i, mi ->
            if (i == input) mi.copy(threshold = threshold) else mi
        }
        val newPreset = preset.copy(mixer = preset.mixer.copy(inputs = newInputs))
        presetRepo.saveSlot(address, uiState.value.activePreset, newPreset, markDirty = true)
        if (uiState.value.connection.isOnDevice) flushThresholds(newPreset.mixer)
    }

    private fun updateMatrix(input: Int, mutate: (IntArray) -> Unit) = viewModelScope.launch {
        val (preset, address) = currentPresetWithAddress() ?: return@launch
        val target = preset.mixer.inputs[input]
        val updated = target.matrix.copyOf().also { mutate(it) }
        val newInputs =
            preset.mixer.inputs.toMutableList().also { it[input] = target.copy(matrix = updated) }
        val newPreset = preset.copy(mixer = preset.mixer.copy(inputs = newInputs))
        presetRepo.saveSlot(address, uiState.value.activePreset, newPreset, markDirty = true)
        if (uiState.value.connection.isOnDevice) withContext(io) {
            val bytes = ByteArray(MixerSettings.MATRIX_BYTES) { updated[it].toByte() }
            val result = connectionImpl.exchanger()
                .writeMixerMatrix(uiState.value.activePreset, input + 1, bytes)
            result.onFailure {
                Timber.tag("MixerVM").w(it, "matrix write failed for input ${input + 1}")
            }
            result.onSuccess { presetRepo.markSynced(address, uiState.value.activePreset) }
        }
    }

    private suspend fun flushThresholds(mixer: MixerSettings) = withContext(io) {
        val thresholds = IntArray(4) { mixer.inputs[it].threshold }
        val enabled = BooleanArray(4) { mixer.inputs[it].enabled }
        val result = connectionImpl.exchanger()
            .writeMixerThreshold(uiState.value.activePreset, mixer.delay, thresholds, enabled)
        result.onFailure { Timber.tag("MixerVM").w(it, "threshold write failed") }
    }

    private fun currentPresetWithAddress(): Pair<Preset, String>? {
        val state = uiState.value
        if (!state.isEditable) return null
        val address = state.connection.editorAddress ?: return null
        val preset = Preset(mixer = state.mixer)
        return preset to address
    }

}
