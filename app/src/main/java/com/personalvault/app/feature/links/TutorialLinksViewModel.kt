package com.personalvault.app.feature.links

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.platform.ExternalUrlOpener
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.TutorialLinkRepository
import com.personalvault.app.domain.usecase.categories.ManageCategoriesUseCase
import com.personalvault.app.domain.usecase.links.SaveTutorialLinkUseCase
import com.personalvault.app.domain.usecase.links.SearchTutorialLinksUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TutorialLinksUiState(
    val links: List<TutorialLink> = emptyList(),
    val categories: List<Category> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val selectedSourceType: TutorialSourceType? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

/**
 * Coordinates Tutorial & Link Manager CRUD, local filtering, and external URL opening.
 */
class TutorialLinksViewModel(
    private val tutorialLinkRepository: TutorialLinkRepository,
    private val manageCategoriesUseCase: ManageCategoriesUseCase,
    private val saveTutorialLinkUseCase: SaveTutorialLinkUseCase,
    private val searchTutorialLinksUseCase: SearchTutorialLinksUseCase,
    private val externalUrlOpener: ExternalUrlOpener
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<String?>(null)
    private val selectedSourceFlow = MutableStateFlow<TutorialSourceType?>(null)

    private val _uiState = MutableStateFlow(TutorialLinksUiState())
    val uiState: StateFlow<TutorialLinksUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            manageCategoriesUseCase.ensureDefaults(VaultModuleType.TUTORIAL)
            combine(
                tutorialLinkRepository.observeLinks(),
                manageCategoriesUseCase.observeCategories(VaultModuleType.TUTORIAL),
                searchQueryFlow,
                selectedCategoryFlow,
                selectedSourceFlow
            ) { allLinks, categories, query, catId, source ->
                val filtered = searchTutorialLinksUseCase.execute(
                    links = allLinks,
                    query = query,
                    selectedCategoryId = catId,
                    selectedSourceType = source
                )
                _uiState.value.copy(
                    links = filtered,
                    categories = categories,
                    searchQuery = query,
                    selectedCategoryId = catId,
                    selectedSourceType = source,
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

    fun onSourceSelected(sourceType: TutorialSourceType?) {
        selectedSourceFlow.update { current ->
            if (current == sourceType) null else sourceType
        }
    }

    fun saveLink(
        linkId: String?,
        categoryId: String?,
        title: String,
        url: String,
        sourceType: TutorialSourceType?,
        description: String?,
        notes: String?,
        tagsCommaSeparated: String,
        onSaved: () -> Unit
    ) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }

        val rawTags = tagsCommaSeparated.split(',').map { it.trim() }
        viewModelScope.launch {
            val result = saveTutorialLinkUseCase.execute(
                linkId = linkId,
                categoryId = categoryId,
                title = title,
                url = url,
                sourceType = sourceType,
                description = description,
                notes = notes,
                rawTags = rawTags
            )
            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = null,
                            statusMessage = "Tautan tutorial disimpan."
                        )
                    }
                    onSaved()
                }
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = mapError(result.error)
                        )
                    }
                }
            }
        }
    }

    fun deleteLink(linkId: String) {
        viewModelScope.launch {
            when (val result = tutorialLinkRepository.deleteLink(linkId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(statusMessage = "Tautan dihapus.", errorMessage = null)
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(errorMessage = mapError(result.error))
                }
            }
        }
    }

    fun openExternalUrl(url: String) {
        when (val result = externalUrlOpener.openUrl(url)) {
            is AppResult.Success -> Unit
            is AppResult.Failure -> _uiState.update {
                it.copy(errorMessage = mapError(result.error))
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    private fun mapError(error: VaultError): String = when (error) {
        is VaultError.InvalidInput -> error.reason
        is VaultError.VaultLocked -> "Vault terkunci."
        else -> "Gagal memproses tautan tutorial."
    }

    class Factory(
        private val tutorialLinkRepository: TutorialLinkRepository,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val saveTutorialLinkUseCase: SaveTutorialLinkUseCase,
        private val searchTutorialLinksUseCase: SearchTutorialLinksUseCase,
        private val externalUrlOpener: ExternalUrlOpener
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TutorialLinksViewModel(
                tutorialLinkRepository = tutorialLinkRepository,
                manageCategoriesUseCase = manageCategoriesUseCase,
                saveTutorialLinkUseCase = saveTutorialLinkUseCase,
                searchTutorialLinksUseCase = searchTutorialLinksUseCase,
                externalUrlOpener = externalUrlOpener
            ) as T
        }
    }
}
