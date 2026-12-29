package com.github.iscle.gladendsp.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * @property isLinked a processor is connected and unlocked.
 * @property hasSession its presets, or offline ones, are open for tuning.
 */
data class AppUiState(
    val startRoute: Route,
    val theme: ThemeMode,
    val isLinked: Boolean,
    val hasSession: Boolean,
)

/** What concerns the app as a whole rather than one screen. */
@HiltViewModel
class AppViewModel @Inject constructor(
    settings: SettingsRepository,
    connection: ConnectionRepository,
    tuning: TuningRepository,
) : ViewModel() {

    private val startRoute = flow {
        emit(if (settings.settings.first().onboardingCompleted) Route.Devices else Route.Onboarding)
    }

    /** Null until the settings are read; the splash screen covers that moment. */
    val uiState: StateFlow<AppUiState?> =
        combine(startRoute, settings.settings, connection.state, tuning.session) { start, settings, state, session ->
            AppUiState(start, settings.theme, state is ConnectionState.Connected, session != null)
        }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val events: Flow<ConnectionEvent> = connection.events
}
