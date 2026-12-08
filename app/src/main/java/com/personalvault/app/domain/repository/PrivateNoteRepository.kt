package com.personalvault.app.domain.repository

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.PrivateNote
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for Private Notes CRUD operations.
 */
interface PrivateNoteRepository {
    fun observeNotes(): Flow<List<PrivateNote>>
    suspend fun getNoteById(noteId: String): AppResult<PrivateNote>
    suspend fun saveNote(
        noteId: String?,
        categoryId: String?,
        title: String,
        body: String,
        tags: List<String>
    ): AppResult<PrivateNote>
    suspend fun deleteNote(noteId: String): AppResult<Unit>
}
