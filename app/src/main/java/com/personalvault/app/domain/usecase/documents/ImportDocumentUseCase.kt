package com.personalvault.app.domain.usecase.documents

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.VaultDocument
import com.personalvault.app.domain.repository.DocumentRepository
import java.io.InputStream

/**
 * UC-08 / FL-10: Validates metadata and imports a document into encrypted app-private storage.
 */
class ImportDocumentUseCase(
    private val documentRepository: DocumentRepository
) {
    suspend fun execute(
        displayName: String,
        mimeType: String?,
        categoryId: String?,
        inputStream: InputStream
    ): AppResult<VaultDocument> {
        val sanitizedName = displayName.trim().ifEmpty { "Dokumen Tanpa Nama" }
        if (sanitizedName.length > MAX_DISPLAY_NAME_LENGTH) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "displayName",
                    reason = "Nama file maksimal $MAX_DISPLAY_NAME_LENGTH karakter."
                )
            )
        }
        return documentRepository.importDocument(
            displayName = sanitizedName,
            mimeType = mimeType?.trim()?.takeIf { it.isNotEmpty() },
            categoryId = categoryId?.takeIf { it.isNotBlank() },
            inputStream = inputStream
        )
    }

    companion object {
        const val MAX_DISPLAY_NAME_LENGTH = 150
    }
}
