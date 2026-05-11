package com.github.iscle.gladendsp.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Resolves the initial back-stack root by reading the persisted "onboarding
 * completed" flag. Emits `null` while the flag is still being loaded from
 * DataStore so the nav host can hold off rendering until it has a real answer.
 */
@HiltViewModel
class StartupViewModel @Inject constructor(
    settings: SettingsDataStore,
) : ViewModel() {

    val initialRoute: StateFlow<Route?> = settings.snapshot
        .map { if (it.onboardingCompleted) Route.Devices else Route.Onboarding }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
