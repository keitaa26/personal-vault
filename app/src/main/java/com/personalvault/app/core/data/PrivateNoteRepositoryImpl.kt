package com.personalvault.app.core.data

import androidx.room.withTransaction
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.dao.PrivateNoteWithTags
import com.personalvault.app.core.database.entity.NoteTagCrossRef
import com.personalvault.app.core.database.entity.PrivateNoteEntity
import com.personalvault.app.core.database.entity.TagEntity
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.EncryptedPayload
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.PrivateNote
import com.personalvault.app.domain.repository.PrivateNoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Persists private notes with AES-256-GCM field-level encryption for title and body.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PrivateNoteRepositoryImpl(
    private val dispatchers: DispatcherProvider,
    private val databaseManager: SqlCipherVaultDatabaseManager,
    private val sessionManager: VaultSessionManager,
    private val cryptoService: CryptoService,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : PrivateNoteRepository {

    override fun observeNotes(): Flow<List<PrivateNote>> {
        return sessionManager.sessionState.flatMapLatest { state ->
            val db = if (state == VaultSessionState.UNLOCKED) {
                databaseManager.requireOpenDatabase()
            } else {
                null
            }
            if (db == null) {
                flowOf(emptyList())
            } else {
                db.privateNoteDao().observeAllWithTags().map { list ->
                    val fieldKey = (sessionManager.requireFieldKey() as? AppResult.Success)?.value
                    try {
                        if (fieldKey == null) {
                            emptyList()
                        } else {
                            list.mapNotNull { it.toDomainOrNull(fieldKey) }
                        }
                    } finally {
                        fieldKey?.fill(0)
                    }
                }.flowOn(dispatchers.default)
            }
        }
    }

    override suspend fun getNoteById(noteId: String): AppResult<PrivateNote> =
        withContext(dispatchers.default) {
            val fieldKey = when (val keyResult = sessionManager.requireFieldKey()) {
                is AppResult.Success -> keyResult.value
                is AppResult.Failure -> return@withContext keyResult
            }
            try {
                val db = requireUnlockedDb()
                    ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
                val row = withContext(dispatchers.io) {
                    db.privateNoteDao().getByIdWithTags(noteId)
                } ?: return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Catatan tidak ditemukan.")
                )
                val note = row.toDomainOrNull(fieldKey)
                    ?: return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
                AppResult.Success(note)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "note_read"))
            } finally {
                fieldKey.fill(0)
            }
        }

    override suspend fun saveNote(
        noteId: String?,
        categoryId: String?,
        title: String,
        body: String,
        tags: List<String>
    ): AppResult<PrivateNote> = withContext(dispatchers.default) {
        val fieldKey = when (val keyResult = sessionManager.requireFieldKey()) {
            is AppResult.Success -> keyResult.value
            is AppResult.Failure -> return@withContext keyResult
        }

        var titleBytes: ByteArray? = null
        var bodyBytes: ByteArray? = null
        try {
            val db = requireUnlockedDb()
                ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            val id = noteId ?: UUID.randomUUID().toString()
            val now = clockMs()
            val existing = if (noteId != null) {
                withContext(dispatchers.io) { db.privateNoteDao().getByIdWithTags(noteId) }
            } else {
                null
            }

            val rawTitle = title.toByteArray(Charsets.UTF_8)
            titleBytes = rawTitle
            val encryptedTitle = cryptoService.encrypt(
                key = fieldKey,
                plaintext = rawTitle,
                associatedData = titleAad(id)
            )

            val rawBody = body.toByteArray(Charsets.UTF_8)
            bodyBytes = rawBody
            val encryptedBody = cryptoService.encrypt(
                key = fieldKey,
                plaintext = rawBody,
                associatedData = bodyAad(id)
            )

            val entity = PrivateNoteEntity(
                id = id,
                categoryId = categoryId,
                titleCiphertext = encryptedTitle.ciphertext,
                titleNonce = encryptedTitle.nonce,
                bodyCiphertext = encryptedBody.ciphertext,
                bodyNonce = encryptedBody.nonce,
                cryptoVersion = EncryptedPayload.CURRENT_CRYPTO_VERSION,
                createdAt = existing?.note?.createdAt ?: now,
                updatedAt = now
            )

            withContext(dispatchers.io) {
                db.withTransaction {
                    db.privateNoteDao().upsert(entity)
                    db.privateNoteDao().clearTagCrossRefs(id)
                    val crossRefs = mutableListOf<NoteTagCrossRef>()
                    for (tagName in tags) {
                        val normalized = tagName.trim().lowercase()
                        val existingTag = db.tagDao().findByNormalizedName(normalized)
                        val tagId = if (existingTag != null) {
                            existingTag.id
                        } else {
                            val newTag = TagEntity(
                                id = UUID.randomUUID().toString(),
                                name = tagName.trim(),
                                normalizedName = normalized,
                                createdAt = now
                            )
                            db.tagDao().insert(newTag)
                            db.tagDao().findByNormalizedName(normalized)?.id ?: newTag.id
                        }
                        crossRefs.add(NoteTagCrossRef(noteId = id, tagId = tagId))
                    }
                    if (crossRefs.isNotEmpty()) {
                        db.privateNoteDao().insertTagCrossRefs(crossRefs)
                    }
                }
            }

            AppResult.Success(
                PrivateNote(
                    id = id,
                    categoryId = categoryId,
                    title = title,
                    body = body,
                    tags = tags,
                    createdAt = entity.createdAt,
                    updatedAt = entity.updatedAt
                )
            )
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "note_save"))
        } finally {
            fieldKey.fill(0)
            titleBytes?.fill(0)
            bodyBytes?.fill(0)
        }
    }

    override suspend fun deleteNote(noteId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                db.privateNoteDao().deleteById(noteId)
                AppResult.Success(Unit)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "note_delete"))
            }
        }

    private fun PrivateNoteWithTags.toDomainOrNull(fieldKey: ByteArray): PrivateNote? {
        val titleResult = cryptoService.decrypt(
            key = fieldKey,
            payload = EncryptedPayload(
                ciphertext = note.titleCiphertext,
                nonce = note.titleNonce,
                cryptoVersion = note.cryptoVersion
            ),
            associatedData = titleAad(note.id)
        )
        val bodyResult = cryptoService.decrypt(
            key = fieldKey,
            payload = EncryptedPayload(
                ciphertext = note.bodyCiphertext,
                nonce = note.bodyNonce,
                cryptoVersion = note.cryptoVersion
            ),
            associatedData = bodyAad(note.id)
        )
        if (titleResult !is AppResult.Success || bodyResult !is AppResult.Success) {
            return null
        }

        val titleText = String(titleResult.value, Charsets.UTF_8)
        val bodyText = String(bodyResult.value, Charsets.UTF_8)
        titleResult.value.fill(0)
        bodyResult.value.fill(0)

        return PrivateNote(
            id = note.id,
            categoryId = note.categoryId,
            title = titleText,
            body = bodyText,
            tags = tags.map { it.name }.sortedBy { it.lowercase() },
            createdAt = note.createdAt,
            updatedAt = note.updatedAt
        )
    }

    private fun requireUnlockedDb() =
        if (sessionManager.sessionState.value == VaultSessionState.UNLOCKED) {
            databaseManager.requireOpenDatabase()
        } else {
            null
        }

    private fun titleAad(noteId: String): ByteArray =
        "private-note-v1:$noteId:title".toByteArray(Charsets.UTF_8)

    private fun bodyAad(noteId: String): ByteArray =
        "private-note-v1:$noteId:body".toByteArray(Charsets.UTF_8)
}
