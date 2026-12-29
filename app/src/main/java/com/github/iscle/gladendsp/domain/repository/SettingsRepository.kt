package com.github.iscle.gladendsp.domain.repository

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<Settings>

    suspend fun setTheme(theme: ThemeMode)
    suspend fun setDelayUnit(unit: DelayUnit)
    suspend fun completeOnboarding()
}

data class Settings(
    val theme: ThemeMode = ThemeMode.Dark,
    val delayUnit: DelayUnit = DelayUnit.Milliseconds,
    val onboardingCompleted: Boolean = false,
)

enum class ThemeMode { System, Light, Dark }

/** How delays are shown; the device always stores time. */
enum class DelayUnit { Milliseconds, Centimeters, Inches }
