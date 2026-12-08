package com.personalvault.app.feature.passwords

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.PasswordEntrySummary
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.PasswordRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.password.SearchPasswordEntriesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PasswordVaultUiState(
    val entries: List<PasswordEntrySummary> = emptyList(),
    val categories: List<Category> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val isLoading: Boolean = true
)

/**
 * Coordinates the Password Vault list, category filtering, and non-secret search.
 */
class PasswordVaultViewModel(
    private val passwordRepository: PasswordRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val searchPasswordEntriesUseCase: SearchPasswordEntriesUseCase
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(PasswordVaultUiState())
    val uiState: StateFlow<PasswordVaultUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.PASSWORD)
            combine(
                passwordRepository.observeSummaries(),
                manageCategoriesUseCase.observeCategories(VaultModuleType.PASSWORD),
                searchQueryFlow,
                selectedCategoryFlow
            ) { allEntries, categories, query, selectedCategoryId ->
                val filtered = searchPasswordEntriesUseCase.execute(
                    entries = allEntries,
                    query = query,
                    selectedCategoryId = selectedCategoryId
                )
                PasswordVaultUiState(
                    entries = filtered,
                    categories = categories,
                    searchQuery = query,
                    selectedCategoryId = selectedCategoryId,
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQueryFlow.value = query
    }

    fun onCategorySelected(categoryId: String?) {
        selectedCategoryFlow.update { current ->
            if (current == categoryId) null else categoryId
        }
    }

    class Factory(
        private val passwordRepository: PasswordRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val searchPasswordEntriesUseCase: SearchPasswordEntriesUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PasswordVaultViewModel(
                passwordRepository = passwordRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                searchPasswordEntriesUseCase = searchPasswordEntriesUseCase
            ) as T
        }
    }
}
