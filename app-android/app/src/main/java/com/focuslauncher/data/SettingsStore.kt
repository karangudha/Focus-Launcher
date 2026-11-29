package com.focuslauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.first

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

object SettingsKeys {
    val setupCompleted = booleanPreferencesKey("setup_completed")
    val looseningDelayEnabled = booleanPreferencesKey("loosening_delay_enabled")
    val maximumCooldownMinutes = intPreferencesKey("maximum_cooldown_minutes")
}

object LimiterDefaults {
    const val LOOSENING_DELAY_ENABLED = true
    const val MAXIMUM_COOLDOWN_MINUTES = 30
}

class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun isSetupCompleted(): Boolean =
        context.settingsDataStore.data.first()[SettingsKeys.setupCompleted] ?: false

    suspend fun setSetupCompleted(completed: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[SettingsKeys.setupCompleted] = completed
        }
    }

    suspend fun isLooseningDelayEnabled(): Boolean =
        context.settingsDataStore.data.first()[SettingsKeys.looseningDelayEnabled]
            ?: LimiterDefaults.LOOSENING_DELAY_ENABLED

    suspend fun maximumCooldownMinutes(): Int =
        context.settingsDataStore.data.first()[SettingsKeys.maximumCooldownMinutes]
            ?: LimiterDefaults.MAXIMUM_COOLDOWN_MINUTES

    suspend fun setLooseningDelayEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[SettingsKeys.looseningDelayEnabled] = enabled
        }
    }
}
