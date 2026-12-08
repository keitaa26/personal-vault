package com.personalvault.app.domain.usecase.notes

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.PrivateNote
import com.personalvault.app.domain.repository.PrivateNoteRepository

/**
 * Validates and persists a private note along with normalized deduplicated tags.
 */
class SavePrivateNoteUseCase(
    private val privateNoteRepository: PrivateNoteRepository
) {
    suspend fun execute(
        noteId: String?,
        categoryId: String?,
        title: String,
        body: String,
        rawTags: List<String>
    ): AppResult<PrivateNote> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            return AppResult.Failure(
                VaultError.InvalidInput(field = "title", reason = "Judul catatan wajib diisi.")
            )
        }
        val trimmedBody = body.trim()
        if (trimmedBody.isEmpty()) {
            return AppResult.Failure(
                VaultError.InvalidInput(field = "body", reason = "Isi catatan wajib diisi.")
            )
        }

        val normalizedTags = normalizeTags(rawTags)
        return privateNoteRepository.saveNote(
            noteId = noteId,
            categoryId = categoryId?.takeIf { it.isNotBlank() },
            title = trimmedTitle,
            body = body,
            tags = normalizedTags
        )
    }

    private fun normalizeTags(rawTags: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        val result = mutableListOf<String>()
        for (tag in rawTags) {
            val trimmed = tag.trim()
            if (trimmed.isNotEmpty()) {
                val key = trimmed.lowercase()
                if (seen.add(key)) {
                    result.add(trimmed)
                }
            }
        }
        return result
    }
}
