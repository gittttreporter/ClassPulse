package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "classpulse_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEADLINE_ALERTS_ENABLED = booleanPreferencesKey("deadline_alerts_enabled")
        val EVALUATION_ALERTS_ENABLED = booleanPreferencesKey("evaluation_alerts_enabled")
        val NOTIFIED_IDS = stringSetPreferencesKey("notified_event_ids")
    }

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    val deadlineAlertsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEADLINE_ALERTS_ENABLED] ?: true
    }

    val evaluationAlertsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.EVALUATION_ALERTS_ENABLED] ?: true
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setDeadlineAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DEADLINE_ALERTS_ENABLED] = enabled
        }
    }

    suspend fun setEvaluationAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EVALUATION_ALERTS_ENABLED] = enabled
        }
    }

    suspend fun hasNotified(eventKey: String): Boolean {
        val set = context.dataStore.data.first()[Keys.NOTIFIED_IDS] ?: emptySet()
        return eventKey in set
    }

    suspend fun markNotified(eventKey: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.NOTIFIED_IDS] ?: emptySet()
            prefs[Keys.NOTIFIED_IDS] = (current + eventKey).toList().takeLast(200).toSet()
        }
    }
}
