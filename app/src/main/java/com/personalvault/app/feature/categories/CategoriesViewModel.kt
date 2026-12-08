package com.personalvault.app.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeleteCategoryPrompt(
    val category: Category,
    val usageCount: Int
)

data class CategoriesUiState(
    val moduleType: VaultModuleType = VaultModuleType.PASSWORD,
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val deletePrompt: DeleteCategoryPrompt? = null
)

class CategoriesViewModel(
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val moduleType: VaultModuleType = VaultModuleType.PASSWORD
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategoriesUiState(moduleType = moduleType))
    val uiState: StateFlow<CategoriesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(moduleType)
            manageCategoriesUseCase.observeCategories(moduleType).collect { list ->
                _uiState.update { it.copy(categories = list, isLoading = false) }
            }
        }
    }

    fun createCategory(name: String) {
        viewModelScope.launch {
            when (val result = manageCategoriesUseCase.createCategory(moduleType, name)) {
                is AppResult.Success -> _uiState.update { it.copy(errorMessage = null) }
                is AppResult.Failure -> _uiState.update { it.copy(errorMessage = mapError(result.error)) }
            }
        }
    }

    fun renameCategory(categoryId: String, newName: String) {
        viewModelScope.launch {
            when (val result = manageCategoriesUseCase.renameCategory(categoryId, newName)) {
                is AppResult.Success -> _uiState.update { it.copy(errorMessage = null) }
                is AppResult.Failure -> _uiState.update { it.copy(errorMessage = mapError(result.error)) }
            }
        }
    }

    fun requestDelete(category: Category) {
        viewModelScope.launch {
            when (val countResult = manageCategoriesUseCase.getUsageCount(moduleType, category.id)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(deletePrompt = DeleteCategoryPrompt(category, countResult.value))
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = mapError(countResult.error))
                }
            }
        }
    }

    fun confirmDelete(replacementCategoryId: String?) {
        val prompt = _uiState.value.deletePrompt ?: return
        viewModelScope.launch {
            val result = manageCategoriesUseCase.deleteCategory(
                moduleType = moduleType,
                categoryId = prompt.category.id,
                replacementCategoryId = replacementCategoryId
            )
            when (result) {
                is AppResult.Success -> _uiState.update {
                    it.copy(deletePrompt = null, errorMessage = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(deletePrompt = null, errorMessage = mapError(result.error))
                }
            }
        }
    }

    fun dismissDeletePrompt() {
        _uiState.update { it.copy(deletePrompt = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun mapError(error: VaultError): String = when (error) {
        is VaultError.InvalidInput -> error.reason
        is VaultError.VaultLocked -> "Vault terkunci."
        else -> "Gagal memproses kategori."
    }

    class Factory(
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val moduleType: VaultModuleType = VaultModuleType.PASSWORD
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CategoriesViewModel(manageCategoriesUseCase, moduleType) as T
        }
    }
}
