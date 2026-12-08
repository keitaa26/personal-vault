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
import com.personalvault.app.domain.usecase.notes.SavePrivateNoteUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PrivateNoteEditorUiState(
    val isEditMode: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val categories: List<Category> = emptyList(),
    val seedNote: PrivateNote? = null,
    val errorMessage: String? = null
)

class PrivateNoteEditorViewModel(
    private val noteId: String?,
    private val privateNoteRepository: PrivateNoteRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val savePrivateNoteUseCase: SavePrivateNoteUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PrivateNoteEditorUiState(
            isEditMode = noteId != null,
            isLoading = noteId != null
        )
    )
    val uiState: StateFlow<PrivateNoteEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.NOTE)
            manageCategoriesUseCase.observeCategories(VaultModuleType.NOTE).collect { cats ->
                _uiState.update { it.copy(categories = cats) }
            }
        }
        if (noteId != null) {
            loadExistingNote(noteId)
        }
    }

    private fun loadExistingNote(id: String) {
        viewModelScope.launch {
            when (val result = privateNoteRepository.getNoteById(id)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(isLoading = false, seedNote = result.value, errorMessage = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Gagal memuat catatan.")
                }
            }
        }
    }

    fun consumeSeed() {
        _uiState.update { it.copy(seedNote = null) }
    }

    fun save(
        categoryId: String?,
        title: String,
        body: String,
        tagsCommaSeparated: String,
        onSaved: () -> Unit
    ) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        val rawTags = tagsCommaSeparated.split(',').map { it.trim() }

        viewModelScope.launch {
            val result = savePrivateNoteUseCase.execute(
                noteId = noteId,
                categoryId = categoryId,
                title = title,
                body = body,
                rawTags = rawTags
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
                        else -> "Gagal menyimpan catatan."
                    }
                    _uiState.update { it.copy(isSaving = false, errorMessage = msg) }
                }
            }
        }
    }

    fun deleteNote(onDeleted: () -> Unit) {
        val id = noteId ?: return
        viewModelScope.launch {
            when (privateNoteRepository.deleteNote(id)) {
                is AppResult.Success -> onDeleted()
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = "Gagal menghapus catatan.")
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        _uiState.update { it.copy(seedNote = null) }
        super.onCleared()
    }

    class Factory(
        private val noteId: String?,
        private val privateNoteRepository: PrivateNoteRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val savePrivateNoteUseCase: SavePrivateNoteUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PrivateNoteEditorViewModel(
                noteId = noteId,
                privateNoteRepository = privateNoteRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                savePrivateNoteUseCase = savePrivateNoteUseCase
            ) as T
        }
    }
}
