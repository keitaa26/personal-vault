package com.personalvault.app.feature.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultDocument
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.DocumentRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.documents.ImportDocumentUseCase
import com.personalvault.app.domain.usecase.documents.SearchDocumentsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.io.OutputStream

data class ActiveDocumentPreview(
    val document: VaultDocument,
    val decryptedTempFile: File
)

data class DocumentVaultUiState(
    val documents: List<VaultDocument> = emptyList(),
    val categories: List<Category> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val activePreview: ActiveDocumentPreview? = null,
    val pendingExportDocument: VaultDocument? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Coordinates UC-08 Document Vault import, direct preview/export inside unlocked sessions, and temp file cleanup.
 */
class DocumentVaultViewModel(
    private val documentRepository: DocumentRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val importDocumentUseCase: ImportDocumentUseCase,
    private val searchDocumentsUseCase: SearchDocumentsUseCase
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(DocumentVaultUiState())
    val uiState: StateFlow<DocumentVaultUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.DOCUMENT)
            documentRepository.reconcileOrphanFiles()
            combine(
                documentRepository.observeDocuments(),
                manageCategoriesUseCase.observeCategories(VaultModuleType.DOCUMENT),
                searchQueryFlow,
                selectedCategoryFlow
            ) { allDocs, categories, query, catId ->
                val filtered = searchDocumentsUseCase.execute(
                    documents = allDocs,
                    query = query,
                    selectedCategoryId = catId
                )
                _uiState.value.copy(
                    documents = filtered,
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

    fun importDocument(
        displayName: String,
        mimeType: String?,
        categoryId: String?,
        inputStream: InputStream
    ) {
        if (_uiState.value.isBusy) {
            runCatching { inputStream.close() }
            return
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            try {
                val result = inputStream.use { stream ->
                    importDocumentUseCase.execute(
                        displayName = displayName,
                        mimeType = mimeType,
                        categoryId = categoryId,
                        inputStream = stream
                    )
                }
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Dokumen \"${result.value.displayName}\" dienkripsi dan disimpan."
                        )
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isBusy = false, errorMessage = mapError(result.error))
                    }
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = "Gagal membaca dokumen sumber.")
                }
            }
        }
    }

    fun requestOpenPreview(document: VaultDocument) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            openVerifiedPreview(document)
        }
    }

    fun requestExport(document: VaultDocument) {
        _uiState.update { it.copy(pendingExportDocument = document, errorMessage = null) }
    }

    private suspend fun openVerifiedPreview(document: VaultDocument) {
        closePreview()
        when (val fileResult = documentRepository.preparePreviewFile(document.id)) {
            is AppResult.Success -> _uiState.update {
                it.copy(
                    isBusy = false,
                    activePreview = ActiveDocumentPreview(document, fileResult.value)
                )
            }
            is AppResult.Failure -> _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = mapError(fileResult.error)
                )
            }
        }
    }

    fun completeExportToStream(outputStream: OutputStream) {
        val document = _uiState.value.pendingExportDocument ?: run {
            runCatching { outputStream.close() }
            return
        }
        _uiState.update { it.copy(pendingExportDocument = null, isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val result = outputStream.use { stream ->
                    documentRepository.exportDocument(document.id, stream)
                }
                when (result) {
                    is AppResult.Success -> _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Dokumen \"${document.displayName}\" berhasil diekspor."
                        )
                    }
                    is AppResult.Failure -> _uiState.update {
                        it.copy(isBusy = false, errorMessage = mapError(result.error))
                    }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isBusy = false, errorMessage = "Gagal mengekspor dokumen.") }
            }
        }
    }

    fun cancelPendingExport() {
        _uiState.update { it.copy(pendingExportDocument = null) }
    }

    fun closePreview() {
        val current = _uiState.value.activePreview
        _uiState.update { it.copy(activePreview = null) }
        if (current != null) {
            runCatching { current.decryptedTempFile.delete() }
            viewModelScope.launch {
                documentRepository.clearPreviewFiles()
            }
        }
    }

    fun deleteDocument(documentId: String) {
        viewModelScope.launch {
            when (val result = documentRepository.deleteDocument(documentId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(statusMessage = "Dokumen terenkripsi dan metadata dihapus.")
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = mapError(result.error))
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun mapError(error: VaultError): String = when (error) {
        is VaultError.InvalidInput -> error.reason
        is VaultError.DocumentTooLarge -> "Ukuran file melebihi batas maksimal 25 MB."
        is VaultError.AuthenticationFailed -> "Integritas file terenkripsi gagal diverifikasi."
        is VaultError.StorageUnavailable -> "File dokumen tidak tersedia atau gagal diakses."
        is VaultError.VaultLocked -> "Vault terkunci."
        else -> "Operasi dokumen gagal."
    }

    override fun onCleared() {
        _uiState.value.activePreview?.decryptedTempFile?.delete()
        super.onCleared()
    }

    class Factory(
        private val documentRepository: DocumentRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val importDocumentUseCase: ImportDocumentUseCase,
        private val searchDocumentsUseCase: SearchDocumentsUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DocumentVaultViewModel(
                documentRepository = documentRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                importDocumentUseCase = importDocumentUseCase,
                searchDocumentsUseCase = searchDocumentsUseCase
            ) as T
        }
    }
}
