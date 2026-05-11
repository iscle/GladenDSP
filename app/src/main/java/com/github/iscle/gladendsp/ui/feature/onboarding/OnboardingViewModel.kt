package com.github.iscle.gladendsp.ui.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.bluetooth.BluetoothPermissions
import com.github.iscle.gladendsp.data.prefs.SettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsDataStore,
    private val permissions: BluetoothPermissions,
) : ViewModel() {

    val requiredPermissions: Array<String> = permissions.required

    fun completeOnboarding() = viewModelScope.launch {
        settings.setOnboardingCompleted(true)
    }
}
