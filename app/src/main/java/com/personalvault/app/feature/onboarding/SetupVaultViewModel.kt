package com.personalvault.app.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.usecase.vault.PasswordPolicyValidator
import com.personalvault.app.domain.usecase.vault.SetupVaultUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SetupStep {
    CREATE_PASSWORD,
    CONFIRM_RECOVERY_KEY
}

data class SetupVaultUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Coordinates UC-01 vault initialization without placing master passwords or recovery keys into ViewModel state.
 */
class SetupVaultViewModel(
    private val setupVaultUseCase: SetupVaultUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupVaultUiState())
    val uiState: StateFlow<SetupVaultUiState> = _uiState.asStateFlow()

    fun prepareRecoveryKey(password: String, confirmPassword: String): String? {
        val passwordChars = password.toCharArray()
        val confirmChars = confirmPassword.toCharArray()
        return try {
            val validationError = PasswordPolicyValidator.validateNewPassword(passwordChars, confirmChars)
            if (validationError != null) {
                _uiState.update { it.copy(errorMessage = validationError.reason) }
                null
            } else {
                _uiState.update { it.copy(errorMessage = null) }
                setupVaultUseCase.generateRecoveryKey()
            }
        } finally {
            passwordChars.fill('\u0000')
            confirmChars.fill('\u0000')
        }
    }

    fun completeSetup(
        masterPassword: String,
        confirmPassword: String,
        expectedRecoveryKey: String,
        enteredRecoveryKey: String,
        onSuccess: () -> Unit = {}
    ) {
        if (_uiState.value.isLoading || masterPassword.isEmpty() || expectedRecoveryKey.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Sesi setup tidak lengkap. Silakan ulangi.") }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        val passwordChars = masterPassword.toCharArray()
        val confirmChars = confirmPassword.toCharArray()
        viewModelScope.launch {
            val result = setupVaultUseCase.execute(
                masterPassword = passwordChars,
                confirmPassword = confirmChars,
                expectedRecoveryKey = expectedRecoveryKey,
                recoveryKeyConfirmation = enteredRecoveryKey
            )
            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                    onSuccess()
                }
                is AppResult.Failure -> {
                    val message = when (val error = result.error) {
                        is VaultError.InvalidInput -> error.reason
                        is VaultError.DatabaseFailure -> "Gagal menginisialisasi database terenkripsi."
                        is VaultError.StorageUnavailable -> "Penyimpanan aplikasi tidak tersedia."
                        else -> "Setup vault gagal. Silakan coba kembali."
                    }
                    _uiState.update { it.copy(isLoading = false, errorMessage = message) }
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(
        private val setupVaultUseCase: SetupVaultUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SetupVaultViewModel(setupVaultUseCase) as T
        }
    }
}
