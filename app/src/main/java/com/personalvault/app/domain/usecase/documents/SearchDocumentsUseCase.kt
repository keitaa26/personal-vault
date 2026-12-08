package com.personalvault.app.domain.usecase.documents

import com.personalvault.app.domain.model.VaultDocument

/**
 * Local in-memory filtering of decrypted document metadata while the vault is unlocked.
 */
class SearchDocumentsUseCase {
    fun execute(
        documents: List<VaultDocument>,
        query: String,
        selectedCategoryId: String?
    ): List<VaultDocument> {
        val normalizedQuery = query.trim().lowercase()
        return documents.filter { doc ->
            val matchesCategory = selectedCategoryId == null || doc.categoryId == selectedCategoryId
            if (!matchesCategory) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            doc.displayName.lowercase().contains(normalizedQuery) ||
                (doc.mimeType?.lowercase()?.contains(normalizedQuery) == true)
        }
    }
}
