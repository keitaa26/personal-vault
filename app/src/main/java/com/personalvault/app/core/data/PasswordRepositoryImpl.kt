package com.personalvault.app.core.data

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.entity.PasswordEntryEntity
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.EncryptedPayload
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.PasswordEntrySecret
import com.personalvault.app.domain.model.PasswordEntrySummary
import com.personalvault.app.domain.repository.PasswordRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.util.UUID

/**
 * Persists Password Vault entries using SQLCipher plus AES-256-GCM field-level encryption
 * for passwords and notes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PasswordRepositoryImpl(
    private val dispatchers: DispatcherProvider,
    private val databaseManager: SqlCipherVaultDatabaseManager,
    private val sessionManager: VaultSessionManager,
    private val cryptoService: CryptoService,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : PasswordRepository {

    override fun observeSummaries(): Flow<List<PasswordEntrySummary>> {
        return sessionManager.sessionState.flatMapLatest { state ->
            val db = if (state == VaultSessionState.UNLOCKED) {
                databaseManager.requireOpenDatabase()
            } else {
                null
            }
            if (db == null) {
                flowOf(emptyList())
            } else {
                db.passwordEntryDao().observeAll().map { entities ->
                    entities.map { it.toSummary() }
                }
            }
        }
    }

    override suspend fun getDecryptedEntry(entryId: String): AppResult<PasswordEntrySecret> =
        withContext(dispatchers.default) {
            val keyResult = sessionManager.requireFieldKey()
            val fieldKey = when (keyResult) {
                is AppResult.Success -> keyResult.value
                is AppResult.Failure -> return@withContext keyResult
            }

            var passwordBytes: ByteArray? = null
            var notesBytes: ByteArray? = null
            try {
                val db = requireUnlockedDb()
                    ?: return@withContext AppResult.Failure(VaultError.VaultLocked)

                val entity = withContext(dispatchers.io) {
                    db.passwordEntryDao().getById(entryId)
                } ?: return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Entri password tidak ditemukan.")
                )

                val passwordResult = cryptoService.decrypt(
                    key = fieldKey,
                    payload = EncryptedPayload(
                        ciphertext = entity.passwordCiphertext,
                        nonce = entity.passwordNonce,
                        cryptoVersion = entity.passwordCryptoVersion
                    ),
                    associatedData = passwordAad(entity.id)
                )
                val decryptedPasswordBytes = when (passwordResult) {
                    is AppResult.Success -> passwordResult.value
                    is AppResult.Failure -> return@withContext passwordResult
                }
                passwordBytes = decryptedPasswordBytes

                val decryptedNotes = if (entity.notesCiphertext != null && entity.notesNonce != null) {
                    val notesResult = cryptoService.decrypt(
                        key = fieldKey,
                        payload = EncryptedPayload(
                            ciphertext = entity.notesCiphertext,
                            nonce = entity.notesNonce,
                            cryptoVersion = entity.passwordCryptoVersion
                        ),
                        associatedData = notesAad(entity.id)
                    )
                    when (notesResult) {
                        is AppResult.Success -> {
                            notesBytes = notesResult.value
                            String(notesResult.value, Charsets.UTF_8)
                        }
                        is AppResult.Failure -> return@withContext notesResult
                    }
                } else {
                    null
                }

                AppResult.Success(
                    PasswordEntrySecret(
                        summary = entity.toSummary(),
                        password = bytesToCharArray(decryptedPasswordBytes),
                        notes = decryptedNotes
                    )
                )
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "password_read"))
            } finally {
                fieldKey.fill(0)
                passwordBytes?.fill(0)
                notesBytes?.fill(0)
            }
        }

    override suspend fun saveEntry(
        entryId: String?,
        categoryId: String?,
        serviceName: String,
        username: String?,
        password: CharArray,
        loginUrl: String?,
        notes: String?
    ): AppResult<PasswordEntrySummary> = withContext(dispatchers.default) {
        val keyResult = sessionManager.requireFieldKey()
        val fieldKey = when (keyResult) {
            is AppResult.Success -> keyResult.value
            is AppResult.Failure -> {
                password.fill('\u0000')
                return@withContext keyResult
            }
        }

        var passwordBytes: ByteArray? = null
        var notesBytes: ByteArray? = null
        try {
            val db = requireUnlockedDb()
                ?: return@withContext AppResult.Failure(VaultError.VaultLocked)

            val id = entryId ?: UUID.randomUUID().toString()
            val now = clockMs()
            val existing = if (entryId != null) {
                withContext(dispatchers.io) { db.passwordEntryDao().getById(entryId) }
            } else {
                null
            }

            val encodedPassword = charArrayToUtf8Bytes(password)
            passwordBytes = encodedPassword
            val encryptedPassword = cryptoService.encrypt(
                key = fieldKey,
                plaintext = encodedPassword,
                associatedData = passwordAad(id)
            )

            val encryptedNotes = notes?.let { noteText ->
                val rawNotes = noteText.toByteArray(Charsets.UTF_8)
                notesBytes = rawNotes
                cryptoService.encrypt(
                    key = fieldKey,
                    plaintext = rawNotes,
                    associatedData = notesAad(id)
                )
            }

            val entity = PasswordEntryEntity(
                id = id,
                categoryId = categoryId,
                serviceName = serviceName,
                username = username,
                passwordCiphertext = encryptedPassword.ciphertext,
                passwordNonce = encryptedPassword.nonce,
                passwordCryptoVersion = encryptedPassword.cryptoVersion,
                loginUrl = loginUrl,
                notesCiphertext = encryptedNotes?.ciphertext,
                notesNonce = encryptedNotes?.nonce,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )

            withContext(dispatchers.io) {
                db.passwordEntryDao().upsert(entity)
            }
            AppResult.Success(entity.toSummary())
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "password_save"))
        } finally {
            fieldKey.fill(0)
            password.fill('\u0000')
            passwordBytes?.fill(0)
            notesBytes?.fill(0)
        }
    }

    override suspend fun deleteEntry(entryId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                db.passwordEntryDao().deleteById(entryId)
                AppResult.Success(Unit)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "password_delete"))
            }
        }

    private fun requireUnlockedDb() =
        if (sessionManager.sessionState.value == VaultSessionState.UNLOCKED) {
            databaseManager.requireOpenDatabase()
        } else {
            null
        }

    private fun PasswordEntryEntity.toSummary(): PasswordEntrySummary = PasswordEntrySummary(
        id = id,
        categoryId = categoryId,
        serviceName = serviceName,
        username = username,
        loginUrl = loginUrl,
        hasNotes = notesCiphertext != null && notesNonce != null,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun charArrayToUtf8Bytes(chars: CharArray): ByteArray {
        val byteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val out = ByteArray(byteBuffer.remaining())
        byteBuffer.get(out)
        if (byteBuffer.hasArray()) {
            byteBuffer.array().fill(0)
        }
        return out
    }

    private fun bytesToCharArray(bytes: ByteArray): CharArray {
        val charBuffer = Charsets.UTF_8.decode(ByteBuffer.wrap(bytes))
        val out = CharArray(charBuffer.remaining())
        charBuffer.get(out)
        if (charBuffer.hasArray()) {
            charBuffer.array().fill('\u0000')
        }
        return out
    }

    private fun passwordAad(entryId: String): ByteArray =
        "password-entry-v1:$entryId:password".toByteArray(Charsets.UTF_8)

    private fun notesAad(entryId: String): ByteArray =
        "password-entry-v1:$entryId:notes".toByteArray(Charsets.UTF_8)
}
