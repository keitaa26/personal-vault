package com.personalvault.app.domain.usecase.notes

import com.personalvault.app.domain.model.PrivateNote

/**
 * Local in-memory search over decrypted private notes when the vault is unlocked.
 */
class SearchPrivateNotesUseCase {
    fun execute(
        notes: List<PrivateNote>,
        query: String,
        selectedCategoryId: String?
    ): List<PrivateNote> {
        val normalizedQuery = query.trim().lowercase()
        return notes.filter { note ->
            val matchesCategory = selectedCategoryId == null || note.categoryId == selectedCategoryId
            if (!matchesCategory) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            note.title.lowercase().contains(normalizedQuery) ||
                note.body.lowercase().contains(normalizedQuery) ||
                note.tags.any { it.lowercase().contains(normalizedQuery) }
        }
    }
}
