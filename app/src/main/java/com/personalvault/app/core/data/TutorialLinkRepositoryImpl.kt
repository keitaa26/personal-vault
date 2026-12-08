package com.personalvault.app.core.data

import androidx.room.withTransaction
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.dao.TutorialLinkWithTags
import com.personalvault.app.core.database.entity.TagEntity
import com.personalvault.app.core.database.entity.TutorialLinkEntity
import com.personalvault.app.core.database.entity.TutorialLinkTagCrossRef
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.EncryptedPayload
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType
import com.personalvault.app.domain.repository.TutorialLinkRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Persists tutorial links, tags, and encrypted optional private notes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TutorialLinkRepositoryImpl(
    private val dispatchers: DispatcherProvider,
    private val databaseManager: SqlCipherVaultDatabaseManager,
    private val sessionManager: VaultSessionManager,
    private val cryptoService: CryptoService,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : TutorialLinkRepository {

    override fun observeLinks(): Flow<List<TutorialLink>> {
        return sessionManager.sessionState.flatMapLatest { state ->
            val db = if (state == VaultSessionState.UNLOCKED) {
                databaseManager.requireOpenDatabase()
            } else {
                null
            }
            if (db == null) {
                flowOf(emptyList())
            } else {
                db.tutorialLinkDao().observeAllWithTags().map { list ->
                    val keyResult = sessionManager.requireFieldKey()
                    val fieldKey = (keyResult as? AppResult.Success)?.value
                    try {
                        list.map { item -> item.toDomain(fieldKey) }
                    } finally {
                        fieldKey?.fill(0)
                    }
                }.flowOn(dispatchers.default)
            }
        }
    }

    override suspend fun getLinkById(linkId: String): AppResult<TutorialLink> =
        withContext(dispatchers.default) {
            val keyResult = sessionManager.requireFieldKey()
            val fieldKey = when (keyResult) {
                is AppResult.Success -> keyResult.value
                is AppResult.Failure -> return@withContext keyResult
            }
            try {
                val db = requireUnlockedDb()
                    ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
                val row = withContext(dispatchers.io) {
                    db.tutorialLinkDao().getByIdWithTags(linkId)
                } ?: return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Link tutorial tidak ditemukan.")
                )
                AppResult.Success(row.toDomain(fieldKey))
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "tutorial_read"))
            } finally {
                fieldKey.fill(0)
            }
        }

    override suspend fun saveLink(
        linkId: String?,
        categoryId: String?,
        title: String,
        url: String,
        sourceType: TutorialSourceType,
        description: String?,
        notes: String?,
        tags: List<String>
    ): AppResult<TutorialLink> = withContext(dispatchers.default) {
        val keyResult = sessionManager.requireFieldKey()
        val fieldKey = when (keyResult) {
            is AppResult.Success -> keyResult.value
            is AppResult.Failure -> return@withContext keyResult
        }

        var notesBytes: ByteArray? = null
        try {
            val db = requireUnlockedDb()
                ?: return@withContext AppResult.Failure(VaultError.VaultLocked)

            val id = linkId ?: UUID.randomUUID().toString()
            val now = clockMs()
            val existing = if (linkId != null) {
                withContext(dispatchers.io) { db.tutorialLinkDao().getByIdWithTags(linkId) }
            } else {
                null
            }

            val encryptedNotes = notes?.let { text ->
                val raw = text.toByteArray(Charsets.UTF_8)
                notesBytes = raw
                cryptoService.encrypt(
                    key = fieldKey,
                    plaintext = raw,
                    associatedData = notesAad(id)
                )
            }

            val entity = TutorialLinkEntity(
                id = id,
                categoryId = categoryId,
                title = title,
                url = url,
                sourceType = sourceType.name,
                description = description,
                notesCiphertext = encryptedNotes?.ciphertext,
                notesNonce = encryptedNotes?.nonce,
                createdAt = existing?.link?.createdAt ?: now,
                updatedAt = now
            )

            withContext(dispatchers.io) {
                db.withTransaction {
                    db.tutorialLinkDao().upsert(entity)
                    db.tutorialLinkDao().clearTagCrossRefs(id)
                    val crossRefs = mutableListOf<TutorialLinkTagCrossRef>()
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
                        crossRefs.add(
                            TutorialLinkTagCrossRef(
                                tutorialLinkId = id,
                                tagId = tagId
                            )
                        )
                    }
                    if (crossRefs.isNotEmpty()) {
                        db.tutorialLinkDao().insertTagCrossRefs(crossRefs)
                    }
                }
            }

            AppResult.Success(
                TutorialLink(
                    id = id,
                    categoryId = categoryId,
                    title = title,
                    url = url,
                    sourceType = sourceType,
                    description = description,
                    notes = notes,
                    tags = tags,
                    createdAt = entity.createdAt,
                    updatedAt = entity.updatedAt
                )
            )
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "tutorial_save"))
        } finally {
            fieldKey.fill(0)
            notesBytes?.fill(0)
        }
    }

    override suspend fun deleteLink(linkId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                db.tutorialLinkDao().deleteById(linkId)
                AppResult.Success(Unit)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "tutorial_delete"))
            }
        }

    private fun TutorialLinkWithTags.toDomain(fieldKey: ByteArray?): TutorialLink {
        val decryptedNotes = if (
            fieldKey != null &&
            link.notesCiphertext != null &&
            link.notesNonce != null
        ) {
            val result = cryptoService.decrypt(
                key = fieldKey,
                payload = EncryptedPayload(
                    ciphertext = link.notesCiphertext,
                    nonce = link.notesNonce
                ),
                associatedData = notesAad(link.id)
            )
            when (result) {
                is AppResult.Success -> {
                    val text = String(result.value, Charsets.UTF_8)
                    result.value.fill(0)
                    text
                }
                is AppResult.Failure -> null
            }
        } else {
            null
        }

        val resolvedSource = link.sourceType?.let { raw ->
            TutorialSourceType.entries.firstOrNull { it.name == raw }
        } ?: TutorialSourceType.OTHER

        return TutorialLink(
            id = link.id,
            categoryId = link.categoryId,
            title = link.title,
            url = link.url,
            sourceType = resolvedSource,
            description = link.description,
            notes = decryptedNotes,
            tags = tags.map { it.name }.sortedBy { it.lowercase() },
            createdAt = link.createdAt,
            updatedAt = link.updatedAt
        )
    }

    private fun requireUnlockedDb() =
        if (sessionManager.sessionState.value == VaultSessionState.UNLOCKED) {
            databaseManager.requireOpenDatabase()
        } else {
            null
        }

    private fun notesAad(linkId: String): ByteArray =
        "tutorial-link-v1:$linkId:notes".toByteArray(Charsets.UTF_8)
}
