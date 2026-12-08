package com.personalvault.app.core.data

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.entity.DocumentEntity
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.EncryptedPayload
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.core.storage.EncryptedFileStore
import com.personalvault.app.domain.model.DocumentPreviewType
import com.personalvault.app.domain.model.VaultDocument
import com.personalvault.app.domain.repository.DocumentRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Coordinates encrypted document storage (`EncryptedFileStore`) with Room metadata.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DocumentRepositoryImpl(
    private val dispatchers: DispatcherProvider,
    private val databaseManager: SqlCipherVaultDatabaseManager,
    private val sessionManager: VaultSessionManager,
    private val cryptoService: CryptoService,
    private val fileStore: EncryptedFileStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : DocumentRepository {

    override fun observeDocuments(): Flow<List<VaultDocument>> {
        return sessionManager.sessionState.flatMapLatest { state ->
            val db = if (state == VaultSessionState.UNLOCKED) {
                databaseManager.requireOpenDatabase()
            } else {
                null
            }
            if (db == null) {
                flowOf(emptyList())
            } else {
                db.documentDao().observeAll().map { entities ->
                    val fieldKey = (sessionManager.requireFieldKey() as? AppResult.Success)?.value
                    try {
                        if (fieldKey == null) emptyList() else entities.map { it.toDomain(fieldKey) }
                    } finally {
                        fieldKey?.fill(0)
                    }
                }.flowOn(dispatchers.default)
            }
        }
    }

    override suspend fun importDocument(
        displayName: String,
        mimeType: String?,
        categoryId: String?,
        inputStream: InputStream
    ): AppResult<VaultDocument> = withContext(dispatchers.io) {
        val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)

        val fieldKey = when (val res = sessionManager.requireFieldKey()) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return@withContext res
        }
        val documentKey = when (val res = sessionManager.requireDocumentKey()) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> {
                fieldKey.fill(0)
                return@withContext res
            }
        }

        val id = UUID.randomUUID().toString()
        var nameBytes: ByteArray? = null
        var encryptedRelativePath: String? = null

        try {
            val fileMetaResult = fileStore.encryptStreamToPrivateFile(
                documentId = id,
                documentKey = documentKey, // zeroed inside fileStore
                inputStream = inputStream
            )
            val fileMeta = when (fileMetaResult) {
                is AppResult.Success -> fileMetaResult.value
                is AppResult.Failure -> return@withContext fileMetaResult
            }
            encryptedRelativePath = fileMeta.relativePath

            val rawName = displayName.toByteArray(Charsets.UTF_8)
            nameBytes = rawName
            val encryptedName = cryptoService.encrypt(
                key = fieldKey,
                plaintext = rawName,
                associatedData = displayNameAad(id)
            )

            val now = clockMs()
            val entity = DocumentEntity(
                id = id,
                categoryId = categoryId,
                displayNameCiphertext = encryptedName.ciphertext,
                displayNameNonce = encryptedName.nonce,
                mimeType = mimeType,
                sizeBytes = fileMeta.sizeBytes,
                encryptedRelativePath = fileMeta.relativePath,
                fileCryptoVersion = fileMeta.cryptoVersion,
                fileNonce = fileMeta.baseNonce,
                createdAt = now,
                updatedAt = now
            )

            db.documentDao().upsert(entity)
            AppResult.Success(
                VaultDocument(
                    id = id,
                    categoryId = categoryId,
                    displayName = displayName,
                    mimeType = mimeType,
                    sizeBytes = fileMeta.sizeBytes,
                    previewType = DocumentPreviewType.fromMimeType(mimeType),
                    createdAt = now,
                    updatedAt = now
                )
            )
        } catch (_: Exception) {
            encryptedRelativePath?.let { fileStore.deleteEncryptedFile(it) }
            AppResult.Failure(VaultError.DatabaseFailure(category = "document_import"))
        } finally {
            fieldKey.fill(0)
            documentKey.fill(0)
            nameBytes?.fill(0)
        }
    }

    override suspend fun preparePreviewFile(documentId: String): AppResult<File> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            val documentKey = when (val res = sessionManager.requireDocumentKey()) {
                is AppResult.Success -> res.value
                is AppResult.Failure -> return@withContext res
            }
            try {
                val entity = db.documentDao().getById(documentId)
                    ?: return@withContext AppResult.Failure(
                        VaultError.InvalidInput(reason = "Dokumen tidak ditemukan.")
                    )
                fileStore.decryptToTempPreviewFile(
                    documentId = entity.id,
                    relativePath = entity.encryptedRelativePath,
                    expectedBaseNonce = entity.fileNonce,
                    documentKey = documentKey // zeroed inside fileStore
                )
            } catch (_: Exception) {
                AppResult.Failure(VaultError.StorageUnavailable)
            } finally {
                documentKey.fill(0)
            }
        }

    override suspend fun exportDocument(
        documentId: String,
        outputStream: OutputStream
    ): AppResult<Unit> = withContext(dispatchers.io) {
        val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
        val documentKey = when (val res = sessionManager.requireDocumentKey()) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return@withContext res
        }
        try {
            val entity = db.documentDao().getById(documentId)
                ?: return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Dokumen tidak ditemukan.")
                )
            fileStore.decryptToOutputStream(
                documentId = entity.id,
                relativePath = entity.encryptedRelativePath,
                expectedBaseNonce = entity.fileNonce,
                documentKey = documentKey,
                outputStream = outputStream
            )
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        } finally {
            documentKey.fill(0)
        }
    }

    override suspend fun deleteDocument(documentId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                val entity = db.documentDao().getById(documentId)
                    ?: return@withContext AppResult.Success(Unit)
                db.documentDao().deleteById(documentId)
                fileStore.deleteEncryptedFile(entity.encryptedRelativePath)
                AppResult.Success(Unit)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "document_delete"))
            }
        }

    override suspend fun clearPreviewFiles() {
        withContext(dispatchers.io) {
            fileStore.clearPreviewTempFiles()
        }
    }

    override suspend fun reconcileOrphanFiles(): AppResult<Int> = withContext(dispatchers.io) {
        val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
        try {
            val validPaths = db.documentDao().getAllRelativePaths().toSet()
            AppResult.Success(fileStore.reconcileOrphanFiles(validPaths))
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    private fun DocumentEntity.toDomain(fieldKey: ByteArray): VaultDocument {
        val decryptedName = when (
            val nameResult = cryptoService.decrypt(
                key = fieldKey,
                payload = EncryptedPayload(
                    ciphertext = displayNameCiphertext,
                    nonce = displayNameNonce
                ),
                associatedData = displayNameAad(id)
            )
        ) {
            is AppResult.Success -> {
                val text = String(nameResult.value, Charsets.UTF_8)
                nameResult.value.fill(0)
                text
            }
            is AppResult.Failure -> "Dokumen Terenkripsi"
        }

        return VaultDocument(
            id = id,
            categoryId = categoryId,
            displayName = decryptedName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            previewType = DocumentPreviewType.fromMimeType(mimeType),
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun requireUnlockedDb() =
        if (sessionManager.sessionState.value == VaultSessionState.UNLOCKED) {
            databaseManager.requireOpenDatabase()
        } else {
            null
        }

    private fun displayNameAad(docId: String): ByteArray =
        "document-v1:$docId:display_name".toByteArray(Charsets.UTF_8)
}
