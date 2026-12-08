package com.personalvault.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personalvault.app.domain.model.AppThemeMode
import com.personalvault.app.domain.model.SecurityPreferences
import com.personalvault.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "personal_vault_preferences"
)

/**
 * Stores strictly non-sensitive application preferences in Jetpack DataStore.
 * Never store master passwords, recovery keys, or cryptographic keys here.
 */
class AppPreferencesDataStore(
    private val context: Context
) : PreferencesRepository {

    override val preferences: Flow<SecurityPreferences> =
        context.appPreferencesDataStore.data.map { prefs ->
            SecurityPreferences(
                themeMode = prefs[KEY_THEME_MODE]?.let { raw ->
                    AppThemeMode.entries.firstOrNull { it.name == raw }
                } ?: AppThemeMode.DARK,
                autoLockTimeoutSeconds = prefs[KEY_AUTO_LOCK_SECONDS]
                    ?: SecurityPreferences.DEFAULT_AUTO_LOCK_SECONDS,
                backgroundLockTimeoutSeconds = prefs[KEY_BACKGROUND_LOCK_SECONDS]
                    ?: SecurityPreferences.DEFAULT_BACKGROUND_LOCK_SECONDS,
                clipboardClearTimeoutSeconds = prefs[KEY_CLIPBOARD_CLEAR_SECONDS]
                    ?: SecurityPreferences.DEFAULT_CLIPBOARD_CLEAR_SECONDS,
                protectRecentApps = prefs[KEY_PROTECT_RECENT_APPS] ?: true,
                biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: false,
                appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false
            )
        }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        updatePreference(KEY_THEME_MODE, mode.name)
    }

    override suspend fun setAutoLockTimeoutSeconds(seconds: Long) {
        require(seconds > 0L) { "Auto-lock timeout must be positive." }
        updatePreference(KEY_AUTO_LOCK_SECONDS, seconds)
    }

    override suspend fun setBackgroundLockTimeoutSeconds(seconds: Long) {
        require(seconds >= 0L) { "Background lock timeout must not be negative." }
        updatePreference(KEY_BACKGROUND_LOCK_SECONDS, seconds)
    }

    override suspend fun setClipboardClearTimeoutSeconds(seconds: Long) {
        require(seconds > 0L) { "Clipboard clear timeout must be positive." }
        updatePreference(KEY_CLIPBOARD_CLEAR_SECONDS, seconds)
    }

    override suspend fun setProtectRecentApps(enabled: Boolean) {
        updatePreference(KEY_PROTECT_RECENT_APPS, enabled)
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        updatePreference(KEY_BIOMETRIC_ENABLED, enabled)
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        updatePreference(KEY_APP_LOCK_ENABLED, enabled)
    }

    private suspend fun <T> updatePreference(key: Preferences.Key<T>, value: T) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[key] = value
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_AUTO_LOCK_SECONDS = longPreferencesKey("auto_lock_timeout_seconds")
        val KEY_BACKGROUND_LOCK_SECONDS = longPreferencesKey("background_lock_timeout_seconds")
        val KEY_CLIPBOARD_CLEAR_SECONDS = longPreferencesKey("clipboard_clear_timeout_seconds")
        val KEY_PROTECT_RECENT_APPS = booleanPreferencesKey("protect_recent_apps")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    }
}
