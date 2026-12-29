package com.github.iscle.gladendsp.ui.feature.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.repository.Settings
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import com.github.iscle.gladendsp.ui.designsystem.UiText
import com.github.iscle.gladendsp.ui.designsystem.text
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property device the connected processor, null while offline. */
data class SettingsUiState(
    val settings: Settings = Settings(),
    val device: DeviceInfo? = null,
    val hasPin: Boolean = false,
    val message: UiText? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val connection: ConnectionRepository,
) : ViewModel() {

    private val message = MutableStateFlow<UiText?>(null)

    val uiState: StateFlow<SettingsUiState> =
        combine(settings.settings, connection.state, message) { settings, state, message ->
            val connected = state as? ConnectionState.Connected
            SettingsUiState(settings, connected?.device, connected?.hasPin == true, message)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setTheme(theme: ThemeMode) {
        viewModelScope.launch { settings.setTheme(theme) }
    }

    fun setDelayUnit(unit: DelayUnit) {
        viewModelScope.launch { settings.setDelayUnit(unit) }
    }

    /** @param pin four digits, or null to remove the protection. */
    fun setPin(pin: String?) = run(if (pin == null) R.string.settings_done_pin_removed else R.string.settings_done_pin_set) { connection.setPin(pin) }

    fun resetRemote() = run(R.string.settings_done_remote) { connection.resetRemoteLevels() }

    fun leave() {
        viewModelScope.launch { connection.disconnect() }
    }

    fun messageShown() {
        message.value = null
    }

    private fun run(@StringRes success: Int, action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            message.value = action().fold({ UiText(success) }, { UiText(R.string.settings_failed, listOf(it.problem.text)) })
        }
    }
}
