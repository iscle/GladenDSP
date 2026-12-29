package com.github.iscle.gladendsp.testing

import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.repository.Settings
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(settings: Settings = Settings()) : SettingsRepository {
    override val settings = MutableStateFlow(settings)

    override suspend fun setTheme(theme: ThemeMode) = settings.update { it.copy(theme = theme) }
    override suspend fun setDelayUnit(unit: DelayUnit) = settings.update { it.copy(delayUnit = unit) }
    override suspend fun completeOnboarding() = settings.update { it.copy(onboardingCompleted = true) }
}
