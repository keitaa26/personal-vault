package com.personalvault.app.domain.repository

import com.personalvault.app.domain.model.AppThemeMode
import com.personalvault.app.domain.model.SecurityPreferences
import kotlinx.coroutines.flow.Flow

/**
 * Access contract for non-sensitive application preferences.
 */
interface PreferencesRepository {
    val preferences: Flow<SecurityPreferences>

    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setAutoLockTimeoutSeconds(seconds: Long)
    suspend fun setBackgroundLockTimeoutSeconds(seconds: Long)
    suspend fun setClipboardClearTimeoutSeconds(seconds: Long)
    suspend fun setProtectRecentApps(enabled: Boolean)
    suspend fun setBiometricEnabled(enabled: Boolean)
    suspend fun setAppLockEnabled(enabled: Boolean)
}
