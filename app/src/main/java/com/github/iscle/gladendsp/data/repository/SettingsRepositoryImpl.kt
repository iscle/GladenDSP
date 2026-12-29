package com.github.iscle.gladendsp.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import com.github.iscle.gladendsp.domain.repository.Settings
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<Settings> = store.data.map { prefs ->
        val defaults = Settings()
        Settings(
            theme = prefs.enum(THEME) ?: defaults.theme,
            delayUnit = prefs.enum(DELAY_UNIT) ?: defaults.delayUnit,
            onboardingCompleted = prefs[ONBOARDING_COMPLETED] ?: defaults.onboardingCompleted,
        )
    }

    override suspend fun setTheme(theme: ThemeMode) = put(THEME, theme.name)

    override suspend fun setDelayUnit(unit: DelayUnit) = put(DELAY_UNIT, unit.name)

    override suspend fun completeOnboarding() = put(ONBOARDING_COMPLETED, true)

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>): T? =
        enumValues<T>().firstOrNull { it.name == this[key] }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val DELAY_UNIT = stringPreferencesKey("delay_display_unit")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
