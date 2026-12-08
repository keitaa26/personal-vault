package com.personalvault.app.domain.usecase.notes

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.PrivateNote
import com.personalvault.app.domain.repository.PrivateNoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PrivateNotesUseCasesTest {

    private class FakePrivateNoteRepository : PrivateNoteRepository {
        val notes = linkedMapOf<String, PrivateNote>()
        private val flow = MutableStateFlow<List<PrivateNote>>(emptyList())

        override fun observeNotes(): Flow<List<PrivateNote>> = flow

        override suspend fun getNoteById(noteId: String): AppResult<PrivateNote> =
            notes[noteId]?.let { AppResult.Success(it) }
                ?: AppResult.Failure(VaultError.InvalidInput(reason = "Missing"))

        override suspend fun saveNote(
            noteId: String?,
            categoryId: String?,
            title: String,
            body: String,
            tags: List<String>
        ): AppResult<PrivateNote> {
            val id = noteId ?: UUID.randomUUID().toString()
            val note = PrivateNote(
                id = id,
                categoryId = categoryId,
                title = title,
                body = body,
                tags = tags,
                createdAt = 1L,
                updatedAt = 1L
            )
            notes[id] = note
            flow.value = notes.values.toList()
            return AppResult.Success(note)
        }

        override suspend fun deleteNote(noteId: String): AppResult<Unit> {
            notes.remove(noteId)
            flow.value = notes.values.toList()
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun savePrivateNote_validatesTitleBodyAndDeduplicatesTags() = runTest {
        val repo = FakePrivateNoteRepository()
        val save = SavePrivateNoteUseCase(repo)

        assertTrue(save.execute(null, null, "   ", "Isi", emptyList()) is AppResult.Failure)
        assertTrue(save.execute(null, null, "Judul", "   ", emptyList()) is AppResult.Failure)

        val valid = save.execute(
            noteId = null,
            categoryId = "cat-1",
            title = "  Catatan Rahasia  ",
            body = "Detail penting",
            rawTags = listOf("Penting", "penting", " Kerja ", "")
        )
        assertTrue(valid is AppResult.Success)
        val note = (valid as AppResult.Success).value
        assertEquals("Catatan Rahasia", note.title)
        assertEquals(listOf("Penting", "Kerja"), note.tags)
    }

    @Test
    fun searchPrivateNotes_filtersTitleBodyTagsAndCategoryInMemory() {
        val search = SearchPrivateNotesUseCase()
        val notes = listOf(
            PrivateNote("1", "personal", "Rencana Liburan", "Tiket pesawat ke Bali", listOf("travel"), 1, 1),
            PrivateNote("2", "work", "Checklist Rilis", "Periksa migrasi SQLCipher", listOf("android", "security"), 1, 2)
        )

        assertEquals(listOf("1"), search.execute(notes, "bali", null).map { it.id })
        assertEquals(listOf("2"), search.execute(notes, "security", "work").map { it.id })
        assertEquals(emptyList<String>(), search.execute(notes, "bali", "work").map { it.id })
    }
}
