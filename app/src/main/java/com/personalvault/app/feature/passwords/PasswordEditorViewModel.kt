package com.personalvault.app.feature.passwords

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.PasswordGeneratorConfig
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.PasswordRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.password.GeneratePasswordUseCase
import com.personalvault.app.domain.usecase.password.SavePasswordUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PasswordEditorSeed(
    val serviceName: String,
    val categoryId: String?,
    val username: String,
    val password: String,
    val loginUrl: String,
    val notes: String
)

data class PasswordEditorUiState(
    val isEditMode: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val categories: List<Category> = emptyList(),
    val seed: PasswordEditorSeed? = null,
    val errorMessage: String? = null
)

class PasswordEditorViewModel(
    private val entryId: String?,
    private val passwordRepository: PasswordRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val savePasswordUseCase: SavePasswordUseCase,
    private val generatePasswordUseCase: GeneratePasswordUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PasswordEditorUiState(
            isEditMode = entryId != null,
            isLoading = entryId != null
        )
    )
    val uiState: StateFlow<PasswordEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.PASSWORD)
            manageCategoriesUseCase.observeCategories(VaultModuleType.PASSWORD).collect { cats ->
                _uiState.update { it.copy(categories = cats) }
            }
        }
        if (entryId != null) {
            loadExistingEntry(entryId)
        }
    }

    private fun loadExistingEntry(id: String) {
        viewModelScope.launch {
            when (val result = passwordRepository.getDecryptedEntry(id)) {
                is AppResult.Success -> {
                    val secret = result.value
                    val passwordString = String(secret.password)
                    secret.clear()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            seed = PasswordEditorSeed(
                                serviceName = secret.summary.serviceName,
                                categoryId = secret.summary.categoryId,
                                username = secret.summary.username.orEmpty(),
                                password = passwordString,
                                loginUrl = secret.summary.loginUrl.orEmpty(),
                                notes = secret.notes.orEmpty()
                            )
                        )
                    }
                }
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Gagal memuat entri password."
                        )
                    }
                }
            }
        }
    }

    fun consumeSeed() {
        _uiState.update { it.copy(seed = null) }
    }

    fun generatePassword(config: PasswordGeneratorConfig): String? {
        return when (val result = generatePasswordUseCase.execute(config)) {
            is AppResult.Success -> {
                val generated = String(result.value)
                result.value.fill('\u0000')
                _uiState.update { it.copy(errorMessage = null) }
                generated
            }
            is AppResult.Failure -> {
                val msg = (result.error as? VaultError.InvalidInput)?.reason
                    ?: "Gagal membuat password."
                _uiState.update { it.copy(errorMessage = msg) }
                null
            }
        }
    }

    fun save(
        serviceName: String,
        categoryId: String?,
        username: String,
        password: String,
        loginUrl: String,
        notes: String,
        onSaved: () -> Unit
    ) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        val passwordChars = password.toCharArray()

        viewModelScope.launch {
            val result = savePasswordUseCase.execute(
                entryId = entryId,
                categoryId = categoryId,
                serviceName = serviceName,
                username = username,
                password = passwordChars,
                loginUrl = loginUrl,
                notes = notes
            )
            when (result) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isSaving = false, errorMessage = null) }
                    onSaved()
                }
                is AppResult.Failure -> {
                    val msg = when (val err = result.error) {
                        is VaultError.InvalidInput -> err.reason
                        is VaultError.VaultLocked -> "Vault terkunci."
                        else -> "Gagal menyimpan entri password."
                    }
                    _uiState.update { it.copy(isSaving = false, errorMessage = msg) }
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(
        private val entryId: String?,
        private val passwordRepository: PasswordRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val savePasswordUseCase: SavePasswordUseCase,
        private val generatePasswordUseCase: GeneratePasswordUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PasswordEditorViewModel(
                entryId = entryId,
                passwordRepository = passwordRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                savePasswordUseCase = savePasswordUseCase,
                generatePasswordUseCase = generatePasswordUseCase
            ) as T
        }
    }
}
