package com.personalvault.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.platform.BiometricAuthenticator
import com.personalvault.app.domain.model.AppThemeMode
import com.personalvault.app.domain.model.SecurityPreferences
import com.personalvault.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecuritySettingsUiState(
    val preferences: SecurityPreferences = SecurityPreferences(),
    val isDeviceCredentialAvailable: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Coordinates UC-10 security preferences and optional device-credential app lock without extra password prompts.
 */
class SecuritySettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val biometricAuthenticator: BiometricAuthenticator
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SecuritySettingsUiState(
            isDeviceCredentialAvailable = biometricAuthenticator.isDeviceCredentialAvailable()
        )
    )
    val uiState: StateFlow<SecuritySettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        preferences = prefs,
                        isDeviceCredentialAvailable = biometricAuthenticator.isDeviceCredentialAvailable()
                    )
                }
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAppLockEnabled(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Kunci aplikasi diaktifkan menggunakan kunci HP."
                    } else {
                        "Kunci aplikasi dinonaktifkan."
                    },
                    errorMessage = null
                )
            }
        }
    }

    fun setAutoLockTimeoutSeconds(seconds: Long) {
        viewModelScope.launch {
            preferencesRepository.setAutoLockTimeoutSeconds(seconds)
            _uiState.update { it.copy(statusMessage = "Batas auto-lock diperbarui.") }
        }
    }

    fun setBackgroundLockTimeoutSeconds(seconds: Long) {
        viewModelScope.launch {
            preferencesRepository.setBackgroundLockTimeoutSeconds(seconds)
            _uiState.update { it.copy(statusMessage = "Batas kunci background diperbarui.") }
        }
    }

    fun setClipboardClearTimeoutSeconds(seconds: Long) {
        viewModelScope.launch {
            preferencesRepository.setClipboardClearTimeoutSeconds(seconds)
            _uiState.update { it.copy(statusMessage = "Batas pembersihan clipboard diperbarui.") }
        }
    }

    fun setProtectRecentApps(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setProtectRecentApps(enabled)
        }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    class Factory(
        private val preferencesRepository: PreferencesRepository,
        private val biometricAuthenticator: BiometricAuthenticator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SecuritySettingsViewModel(
                preferencesRepository = preferencesRepository,
                biometricAuthenticator = biometricAuthenticator
            ) as T
        }
    }
}
