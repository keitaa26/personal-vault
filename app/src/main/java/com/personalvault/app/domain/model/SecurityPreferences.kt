package com.personalvault.app.domain.model

/**
 * Non-sensitive security and display preferences stored in DataStore.
 * Defaults reflect the approved Fase 0 balanced security baseline.
 */
data class SecurityPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val autoLockTimeoutSeconds: Long = DEFAULT_AUTO_LOCK_SECONDS,
    val backgroundLockTimeoutSeconds: Long = DEFAULT_BACKGROUND_LOCK_SECONDS,
    val clipboardClearTimeoutSeconds: Long = DEFAULT_CLIPBOARD_CLEAR_SECONDS,
    val protectRecentApps: Boolean = true,
    val biometricEnabled: Boolean = false,
    val appLockEnabled: Boolean = false
) {
    companion object {
        const val DEFAULT_AUTO_LOCK_SECONDS = 120L
        const val DEFAULT_BACKGROUND_LOCK_SECONDS = 30L
        const val DEFAULT_CLIPBOARD_CLEAR_SECONDS = 30L
    }
}
