package com.personalvault.app.feature.unlock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.platform.BiometricAuthenticator
import com.personalvault.app.domain.repository.PreferencesRepository
import com.personalvault.app.domain.usecase.vault.DeviceVaultBootstrapUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UnlockVaultUiState(
    val isLoading: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val isDeviceCredentialAvailable: Boolean = false,
    val isLegacyPasswordVault: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Coordinates phone-credential app lock unlock and seamless legacy vault migration.
 */
class UnlockVaultViewModel(
    private val deviceVaultBootstrapUseCase: DeviceVaultBootstrapUseCase,
    private val biometricAuthenticator: BiometricAuthenticator,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        UnlockVaultUiState(
            isDeviceCredentialAvailable = biometricAuthenticator.isDeviceCredentialAvailable(),
            isLegacyPasswordVault = deviceVaultBootstrapUseCase.hasLegacyPasswordOnlyVault()
        )
    )
    val uiState: StateFlow<UnlockVaultUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        isAppLockEnabled = prefs.appLockEnabled,
                        isDeviceCredentialAvailable = biometricAuthenticator.isDeviceCredentialAvailable(),
                        isLegacyPasswordVault = deviceVaultBootstrapUseCase.hasLegacyPasswordOnlyVault()
                    )
                }
            }
        }
    }

    fun unlockWithDeviceCredentialSuccess() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = deviceVaultBootstrapUseCase.unlockOrInitializeDeviceVault()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLegacyPasswordVault = deviceVaultBootstrapUseCase.hasLegacyPasswordOnlyVault(),
                        errorMessage = mapBootstrapError(result.error)
                    )
                }
            }
        }
    }

    fun unlockWithoutLockAndDisableAppLock() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            preferencesRepository.setAppLockEnabled(false)
            when (val result = deviceVaultBootstrapUseCase.unlockOrInitializeDeviceVault()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = mapBootstrapError(result.error)
                    )
                }
            }
        }
    }

    fun migrateLegacyVault(password: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        val chars = password.toCharArray()
        viewModelScope.launch {
            when (val result = deviceVaultBootstrapUseCase.migrateLegacyPasswordVault(chars)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLegacyPasswordVault = false,
                        errorMessage = null
                    )
                }
                is AppResult.Failure -> {
                    val msg = when (result.error) {
                        is VaultError.InvalidInput -> result.error.reason
                        is VaultError.AuthenticationFailed -> "Password lama tidak cocok."
                        else -> mapBootstrapError(result.error)
                    }
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = msg)
                    }
                }
            }
        }
    }

    fun resetLegacyVault() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            preferencesRepository.setAppLockEnabled(false)
            when (val result = deviceVaultBootstrapUseCase.resetLegacyVaultAndStartFresh()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLegacyPasswordVault = false,
                        errorMessage = null
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = mapBootstrapError(result.error)
                    )
                }
            }
        }
    }

    fun reportAuthError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun mapBootstrapError(error: VaultError): String = when (error) {
        is VaultError.DatabaseFailure -> "Database brankas tidak dapat dibuka."
        else -> "Gagal membuka brankas terenkripsi."
    }

    class Factory(
        private val deviceVaultBootstrapUseCase: DeviceVaultBootstrapUseCase,
        private val biometricAuthenticator: BiometricAuthenticator,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return UnlockVaultViewModel(
                deviceVaultBootstrapUseCase = deviceVaultBootstrapUseCase,
                biometricAuthenticator = biometricAuthenticator,
                preferencesRepository = preferencesRepository
            ) as T
        }
    }
}
