package com.github.iscle.gladendsp.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsDataStore,
) : ViewModel() {

    val snapshot: StateFlow<SettingsDataStore.Snapshot> = store.snapshot.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsDataStore.Snapshot(
            themeMode = SettingsDataStore.ThemeMode.SYSTEM,
            dynamicColor = true,
            frequencyUnit = SettingsDataStore.FrequencyUnit.HZ,
            delayUnit = SettingsDataStore.DelayDisplayUnit.MS,
            levelUnit = SettingsDataStore.LevelDisplayUnit.DB,
            advancedUnlocked = false,
            verboseProtocolLog = false,
            lastDeviceAddress = null,
            onboardingCompleted = false,
        ),
    )

    fun setThemeMode(mode: SettingsDataStore.ThemeMode) =
        viewModelScope.launch { store.setTheme(mode) }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { store.setDynamicColor(enabled) }
    fun setFrequencyUnit(unit: SettingsDataStore.FrequencyUnit) =
        viewModelScope.launch { store.setFrequencyUnit(unit) }

    fun setDelayUnit(unit: SettingsDataStore.DelayDisplayUnit) =
        viewModelScope.launch { store.setDelayUnit(unit) }

    fun setLevelUnit(unit: SettingsDataStore.LevelDisplayUnit) =
        viewModelScope.launch { store.setLevelUnit(unit) }

    fun setAdvancedUnlocked(unlocked: Boolean) =
        viewModelScope.launch { store.setAdvancedUnlocked(unlocked) }

    fun setVerboseProtocolLog(verbose: Boolean) =
        viewModelScope.launch { store.setVerboseProtocolLog(verbose) }
}
