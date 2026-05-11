package com.github.iscle.gladendsp.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "gladen_settings")

/**
 * Backing store for app-wide preferences: theme, units, debug toggles, and
 * the last-known Bluetooth target so the app can auto-reconnect on launch.
 *
 * All knobs are exposed as [Flow]s — callers observe them through
 * `collectAsStateWithLifecycle()` in Compose, or `first()` from a coroutine.
 */
@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    enum class ThemeMode { SYSTEM, LIGHT, DARK }

    enum class FrequencyUnit { HZ, KHZ }

    enum class DelayDisplayUnit { MS, SAMPLES, CM, INCH }

    enum class LevelDisplayUnit { DB, RAW }

    data class Snapshot(
        val themeMode: ThemeMode,
        val dynamicColor: Boolean,
        val frequencyUnit: FrequencyUnit,
        val delayUnit: DelayDisplayUnit,
        val levelUnit: LevelDisplayUnit,
        val advancedUnlocked: Boolean,
        val verboseProtocolLog: Boolean,
        val lastDeviceAddress: String?,
        val onboardingCompleted: Boolean,
    )

    val snapshot: Flow<Snapshot> = context.dataStore.data.map { prefs ->
        Snapshot(
            themeMode = ThemeMode.entries.getOrNull(prefs[KEY_THEME] ?: 0) ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: true,
            frequencyUnit = FrequencyUnit.entries.getOrNull(prefs[KEY_FREQ_UNIT] ?: 0)
                ?: FrequencyUnit.HZ,
            delayUnit = DelayDisplayUnit.entries.getOrNull(prefs[KEY_DELAY_UNIT] ?: 0)
                ?: DelayDisplayUnit.MS,
            levelUnit = LevelDisplayUnit.entries.getOrNull(prefs[KEY_LEVEL_UNIT] ?: 0)
                ?: LevelDisplayUnit.DB,
            advancedUnlocked = prefs[KEY_ADVANCED] ?: false,
            verboseProtocolLog = prefs[KEY_VERBOSE_LOG] ?: false,
            lastDeviceAddress = prefs[KEY_LAST_DEVICE],
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun setTheme(mode: ThemeMode) = put(KEY_THEME, mode.ordinal)
    suspend fun setDynamicColor(enabled: Boolean) = put(KEY_DYNAMIC_COLOR, enabled)
    suspend fun setFrequencyUnit(unit: FrequencyUnit) = put(KEY_FREQ_UNIT, unit.ordinal)
    suspend fun setDelayUnit(unit: DelayDisplayUnit) = put(KEY_DELAY_UNIT, unit.ordinal)
    suspend fun setLevelUnit(unit: LevelDisplayUnit) = put(KEY_LEVEL_UNIT, unit.ordinal)
    suspend fun setAdvancedUnlocked(unlocked: Boolean) = put(KEY_ADVANCED, unlocked)
    suspend fun setVerboseProtocolLog(verbose: Boolean) = put(KEY_VERBOSE_LOG, verbose)
    suspend fun setLastDeviceAddress(address: String?) {
        context.dataStore.edit { prefs ->
            if (address == null) prefs.remove(KEY_LAST_DEVICE) else prefs[KEY_LAST_DEVICE] = address
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = put(KEY_ONBOARDING_COMPLETED, completed)

    private suspend fun put(key: Preferences.Key<Int>, value: Int) {
        context.dataStore.edit { it[key] = value }
    }

    private suspend fun put(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    companion object {
        private val KEY_THEME = intPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_FREQ_UNIT = intPreferencesKey("freq_unit")
        private val KEY_DELAY_UNIT = intPreferencesKey("delay_unit")
        private val KEY_LEVEL_UNIT = intPreferencesKey("level_unit")
        private val KEY_ADVANCED = booleanPreferencesKey("advanced_unlocked")
        private val KEY_VERBOSE_LOG = booleanPreferencesKey("verbose_protocol_log")
        private val KEY_LAST_DEVICE = stringPreferencesKey("last_device_address")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
