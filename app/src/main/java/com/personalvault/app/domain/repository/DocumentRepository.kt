package com.personalvault.app.domain.repository

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.VaultDocument
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Repository contract for Document Vault encrypted import, preview, export, and deletion.
 */
interface DocumentRepository {
    fun observeDocuments(): Flow<List<VaultDocument>>
    suspend fun importDocument(
        displayName: String,
        mimeType: String?,
        categoryId: String?,
        inputStream: InputStream
    ): AppResult<VaultDocument>
    suspend fun preparePreviewFile(documentId: String): AppResult<File>
    suspend fun exportDocument(documentId: String, outputStream: OutputStream): AppResult<Unit>
    suspend fun deleteDocument(documentId: String): AppResult<Unit>
    suspend fun clearPreviewFiles()
    suspend fun reconcileOrphanFiles(): AppResult<Int>
}
