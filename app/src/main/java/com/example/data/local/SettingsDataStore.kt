package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tasbihDataStore: DataStore<Preferences> by preferencesDataStore(name = "tasbih_settings")

enum class ListenMode {
    CONTINUOUS,
    HOLD,
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class UserSettings(
    val listenMode: ListenMode = ListenMode.CONTINUOUS,
    val autoDetectAll: Boolean = true,
    val selectedDhikrId: Long = 1L,
    val cooldownMs: Long = 850L,
    val hapticEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LISTEN_MODE = stringPreferencesKey("listen_mode")
        val AUTO_DETECT_ALL = booleanPreferencesKey("auto_detect_all")
        val SELECTED_DHIKR_ID = longPreferencesKey("selected_dhikr_id")
        val COOLDOWN_MS = longPreferencesKey("cooldown_ms")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.tasbihDataStore.data.map { prefs ->
        val listenMode = prefs[Keys.LISTEN_MODE]?.let {
            runCatching { ListenMode.valueOf(it) }.getOrNull()
        } ?: ListenMode.CONTINUOUS
        val themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { AppThemeMode.valueOf(it) }.getOrNull()
        } ?: AppThemeMode.SYSTEM

        UserSettings(
            listenMode = listenMode,
            autoDetectAll = prefs[Keys.AUTO_DETECT_ALL] ?: true,
            selectedDhikrId = prefs[Keys.SELECTED_DHIKR_ID] ?: 1L,
            cooldownMs = (prefs[Keys.COOLDOWN_MS] ?: 850L).coerceIn(400L, 2000L),
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            themeMode = themeMode,
        )
    }

    suspend fun setListenMode(mode: ListenMode) {
        context.tasbihDataStore.edit { it[Keys.LISTEN_MODE] = mode.name }
    }

    suspend fun setAutoDetectAll(enabled: Boolean) {
        context.tasbihDataStore.edit { it[Keys.AUTO_DETECT_ALL] = enabled }
    }

    suspend fun setSelectedDhikrId(id: Long) {
        context.tasbihDataStore.edit { it[Keys.SELECTED_DHIKR_ID] = id }
    }

    suspend fun setCooldownMs(cooldownMs: Long) {
        context.tasbihDataStore.edit { it[Keys.COOLDOWN_MS] = cooldownMs.coerceIn(400L, 2000L) }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        context.tasbihDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.tasbihDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.tasbihDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }
}
