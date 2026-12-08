package com.personalvault.app.domain.usecase.documents

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.DocumentPreviewType
import com.personalvault.app.domain.model.VaultDocument
import com.personalvault.app.domain.repository.DocumentRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentVaultUseCasesTest {

    private class FakeDocumentRepository : DocumentRepository {
        var lastDisplayName: String? = null
        override fun observeDocuments(): Flow<List<VaultDocument>> = MutableStateFlow(emptyList())

        override suspend fun importDocument(
            displayName: String,
            mimeType: String?,
            categoryId: String?,
            inputStream: InputStream
        ): AppResult<VaultDocument> {
            lastDisplayName = displayName
            return AppResult.Success(
                VaultDocument(
                    id = "doc-1",
                    categoryId = categoryId,
                    displayName = displayName,
                    mimeType = mimeType,
                    sizeBytes = 128L,
                    previewType = DocumentPreviewType.fromMimeType(mimeType),
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
        }

        override suspend fun preparePreviewFile(documentId: String): AppResult<File> =
            throw UnsupportedOperationException()

        override suspend fun exportDocument(documentId: String, outputStream: OutputStream): AppResult<Unit> =
            throw UnsupportedOperationException()

        override suspend fun deleteDocument(documentId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun clearPreviewFiles() {}
        override suspend fun reconcileOrphanFiles(): AppResult<Int> = AppResult.Success(0)
    }

    @Test
    fun previewType_mapsSupportedAndUnsupportedMimeTypesCorrectly() {
        assertEquals(DocumentPreviewType.PDF, DocumentPreviewType.fromMimeType("application/pdf"))
        assertEquals(DocumentPreviewType.IMAGE, DocumentPreviewType.fromMimeType("image/jpeg"))
        assertEquals(DocumentPreviewType.IMAGE, DocumentPreviewType.fromMimeType("IMAGE/PNG"))
        assertEquals(DocumentPreviewType.PLAIN_TEXT, DocumentPreviewType.fromMimeType("text/plain; charset=utf-8"))
        assertEquals(DocumentPreviewType.UNSUPPORTED, DocumentPreviewType.fromMimeType("application/zip"))
        assertEquals(DocumentPreviewType.UNSUPPORTED, DocumentPreviewType.fromMimeType(null))
    }

    @Test
    fun importDocumentUseCase_sanitizesDisplayNameAndRejectsTooLong() = runTest {
        val repo = FakeDocumentRepository()
        val import = ImportDocumentUseCase(repo)

        val tooLong = "a".repeat(ImportDocumentUseCase.MAX_DISPLAY_NAME_LENGTH + 1)
        assertTrue(import.execute(tooLong, "application/pdf", null, ByteArrayInputStream(byteArrayOf())) is AppResult.Failure)

        val fallbackName = import.execute("   ", "application/pdf", "cat-1", ByteArrayInputStream(byteArrayOf()))
        assertTrue(fallbackName is AppResult.Success)
        assertEquals("Dokumen Tanpa Nama", repo.lastDisplayName)
    }

    @Test
    fun searchDocumentsUseCase_filtersByNameMimeAndCategory() {
        val search = SearchDocumentsUseCase()
        val docs = listOf(
            VaultDocument("1", "id", "KTP.png", "image/png", 100L, DocumentPreviewType.IMAGE, 1L, 1L),
            VaultDocument("2", "tax", "NPWP.pdf", "application/pdf", 200L, DocumentPreviewType.PDF, 1L, 2L)
        )

        assertEquals(listOf("2"), search.execute(docs, "pdf", null).map { it.id })
        assertEquals(listOf("1"), search.execute(docs, "ktp", "id").map { it.id })
        assertEquals(emptyList<String>(), search.execute(docs, "ktp", "tax").map { it.id })
    }
}
