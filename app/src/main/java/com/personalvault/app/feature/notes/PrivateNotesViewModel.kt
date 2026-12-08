package com.personalvault.app.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.PrivateNote
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.PrivateNoteRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.notes.SearchPrivateNotesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PrivateNotesUiState(
    val notes: List<PrivateNote> = emptyList(),
    val categories: List<Category> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Coordinates UC-07 Private Notes list and in-memory local search while unlocked.
 */
class PrivateNotesViewModel(
    private val privateNoteRepository: PrivateNoteRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val searchPrivateNotesUseCase: SearchPrivateNotesUseCase
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(PrivateNotesUiState())
    val uiState: StateFlow<PrivateNotesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.NOTE)
            combine(
                privateNoteRepository.observeNotes(),
                manageCategoriesUseCase.observeCategories(VaultModuleType.NOTE),
                searchQueryFlow,
                selectedCategoryFlow
            ) { allNotes, categories, query, catId ->
                val filtered = searchPrivateNotesUseCase.execute(
                    notes = allNotes,
                    query = query,
                    selectedCategoryId = catId
                )
                _uiState.value.copy(
                    notes = filtered,
                    categories = categories,
                    searchQuery = query,
                    selectedCategoryId = catId,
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
        selectedCategoryFlow.update { current -> if (current == categoryId) null else categoryId }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            when (val result = privateNoteRepository.deleteNote(noteId)) {
                is AppResult.Success -> _uiState.update { it.copy(errorMessage = null) }
                is AppResult.Failure -> {
                    val msg = if (result.error is VaultError.VaultLocked) {
                        "Vault terkunci."
                    } else {
                        "Gagal menghapus catatan."
                    }
                    _uiState.update { it.copy(errorMessage = msg) }
                }
            }
        }
    }

    class Factory(
        private val privateNoteRepository: PrivateNoteRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val searchPrivateNotesUseCase: SearchPrivateNotesUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PrivateNotesViewModel(
                privateNoteRepository = privateNoteRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                searchPrivateNotesUseCase = searchPrivateNotesUseCase
            ) as T
        }
    }
}
