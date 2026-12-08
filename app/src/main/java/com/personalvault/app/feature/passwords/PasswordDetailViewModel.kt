package com.personalvault.app.feature.passwords

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.platform.ClipboardController
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.PasswordEntrySummary
import com.personalvault.app.domain.model.SecurityPreferences
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.PasswordRepository
import com.personalvault.app.domain.repository.PreferencesRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PasswordDetailUiState(
    val summary: PasswordEntrySummary? = null,
    val categoryName: String? = null,
    val notes: String? = null,
    val revealedPassword: String? = null,
    val isLoading: Boolean = true,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Coordinates password detail view, direct reveal/copy inside unlocked sessions, and timed clipboard clearing.
 */
class PasswordDetailViewModel(
    private val entryId: String,
    private val passwordRepository: PasswordRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val clipboardController: ClipboardController,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PasswordDetailUiState())
    val uiState: StateFlow<PasswordDetailUiState> = _uiState.asStateFlow()

    private var revealTimeoutJob: Job? = null

    init {
        loadDetail()
    }

    fun loadDetail() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val categories: List<Category> = manageCategoriesUseCase
                .observeCategories(VaultModuleType.PASSWORD)
                .first()
            when (val result = passwordRepository.getDecryptedEntry(entryId)) {
                is AppResult.Success -> {
                    val secret = result.value
                    val summary = secret.summary
                    val notes = secret.notes
                    secret.clear()
                    val categoryName = summary.categoryId?.let { cid ->
                        categories.firstOrNull { it.id == cid }?.name
                    }
                    _uiState.update {
                        it.copy(
                            summary = summary,
                            categoryName = categoryName,
                            notes = notes,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Detail entri password tidak dapat dimuat."
                        )
                    }
                }
            }
        }
    }

    fun requestRevealPassword() {
        if (_uiState.value.revealedPassword != null) {
            hidePassword()
            return
        }
        viewModelScope.launch {
            when (val secretResult = passwordRepository.getDecryptedEntry(entryId)) {
                is AppResult.Success -> {
                    val secret = secretResult.value
                    val revealed = String(secret.password)
                    secret.clear()
                    _uiState.update { it.copy(revealedPassword = revealed) }
                    scheduleRevealAutoHide()
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(errorMessage = "Gagal mendekripsi password.") }
                }
            }
        }
    }

    fun requestCopyPassword() {
        viewModelScope.launch {
            when (val secretResult = passwordRepository.getDecryptedEntry(entryId)) {
                is AppResult.Success -> {
                    val secret = secretResult.value
                    val timeoutSeconds = runCatching {
                        preferencesRepository.preferences.first().clipboardClearTimeoutSeconds
                    }.getOrDefault(SecurityPreferences.DEFAULT_CLIPBOARD_CLEAR_SECONDS)
                        .coerceAtLeast(1L)
                    clipboardController.copySecret(
                        label = "Personal Vault Password",
                        secret = secret.password,
                        clearAfterSeconds = timeoutSeconds
                    )
                    secret.clear()
                    _uiState.update {
                        it.copy(statusMessage = "Password disalin (akan dibersihkan dalam $timeoutSeconds detik).")
                    }
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(errorMessage = "Gagal mendekripsi password.") }
                }
            }
        }
    }

    private fun scheduleRevealAutoHide() {
        revealTimeoutJob?.cancel()
        revealTimeoutJob = viewModelScope.launch {
            delay(REVEAL_AUTO_HIDE_MS)
            hidePassword()
        }
    }

    fun hidePassword() {
        revealTimeoutJob?.cancel()
        revealTimeoutJob = null
        _uiState.update { it.copy(revealedPassword = null) }
    }

    fun copyUsername(username: String) {
        viewModelScope.launch {
            val timeoutSeconds = runCatching {
                preferencesRepository.preferences.first().clipboardClearTimeoutSeconds
            }.getOrDefault(SecurityPreferences.DEFAULT_CLIPBOARD_CLEAR_SECONDS)
            clipboardController.copyText(
                label = "Personal Vault Username",
                text = username,
                clearAfterSeconds = timeoutSeconds
            )
            _uiState.update { it.copy(statusMessage = "Username disalin.") }
        }
    }

    fun deleteEntry(onDeleted: () -> Unit) {
        viewModelScope.launch {
            hidePassword()
            when (passwordRepository.deleteEntry(entryId)) {
                is AppResult.Success -> onDeleted()
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = "Gagal menghapus entri password.")
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        hidePassword()
        super.onCleared()
    }

    companion object {
        private const val REVEAL_AUTO_HIDE_MS = 30_000L
    }

    class Factory(
        private val entryId: String,
        private val passwordRepository: PasswordRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val clipboardController: ClipboardController,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PasswordDetailViewModel(
                entryId = entryId,
                passwordRepository = passwordRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                clipboardController = clipboardController,
                preferencesRepository = preferencesRepository
            ) as T
        }
    }
}
