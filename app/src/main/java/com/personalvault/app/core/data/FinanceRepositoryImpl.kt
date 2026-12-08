package com.personalvault.app.core.data

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.entity.FinanceTransactionEntity
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.EncryptedPayload
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.FinanceTransaction
import com.personalvault.app.domain.model.FinanceTransactionType
import com.personalvault.app.domain.repository.FinanceRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Persists manual financial transactions inside SQLCipher with optional AES-256-GCM encrypted notes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FinanceRepositoryImpl(
    private val dispatchers: DispatcherProvider,
    private val databaseManager: SqlCipherVaultDatabaseManager,
    private val sessionManager: VaultSessionManager,
    private val cryptoService: CryptoService,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : FinanceRepository {

    override fun observeTransactions(): Flow<List<FinanceTransaction>> {
        return sessionManager.sessionState.flatMapLatest { state ->
            val db = if (state == VaultSessionState.UNLOCKED) {
                databaseManager.requireOpenDatabase()
            } else {
                null
            }
            if (db == null) {
                flowOf(emptyList())
            } else {
                db.financeTransactionDao().observeAll().map { entities ->
                    val fieldKey = (sessionManager.requireFieldKey() as? AppResult.Success)?.value
                    try {
                        entities.map { it.toDomain(fieldKey) }
                    } finally {
                        fieldKey?.fill(0)
                    }
                }.flowOn(dispatchers.default)
            }
        }
    }

    override suspend fun getTransactionById(transactionId: String): AppResult<FinanceTransaction> =
        withContext(dispatchers.default) {
            val fieldKey = when (val keyResult = sessionManager.requireFieldKey()) {
                is AppResult.Success -> keyResult.value
                is AppResult.Failure -> return@withContext keyResult
            }
            try {
                val db = requireUnlockedDb()
                    ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
                val entity = withContext(dispatchers.io) {
                    db.financeTransactionDao().getById(transactionId)
                } ?: return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Transaksi tidak ditemukan.")
                )
                AppResult.Success(entity.toDomain(fieldKey))
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "finance_read"))
            } finally {
                fieldKey.fill(0)
            }
        }

    override suspend fun saveTransaction(
        transactionId: String?,
        categoryId: String?,
        type: FinanceTransactionType,
        amountMinor: Long,
        currencyCode: String,
        transactionDateEpochMs: Long,
        description: String?,
        notes: String?
    ): AppResult<FinanceTransaction> = withContext(dispatchers.default) {
        val fieldKey = when (val keyResult = sessionManager.requireFieldKey()) {
            is AppResult.Success -> keyResult.value
            is AppResult.Failure -> return@withContext keyResult
        }

        var notesBytes: ByteArray? = null
        try {
            val db = requireUnlockedDb()
                ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            val id = transactionId ?: UUID.randomUUID().toString()
            val now = clockMs()
            val existing = if (transactionId != null) {
                withContext(dispatchers.io) { db.financeTransactionDao().getById(transactionId) }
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

            val entity = FinanceTransactionEntity(
                id = id,
                categoryId = categoryId,
                transactionType = type.name,
                amountMinor = amountMinor,
                currencyCode = currencyCode,
                transactionDate = transactionDateEpochMs,
                description = description,
                notesCiphertext = encryptedNotes?.ciphertext,
                notesNonce = encryptedNotes?.nonce,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )

            withContext(dispatchers.io) {
                db.financeTransactionDao().upsert(entity)
            }

            AppResult.Success(
                FinanceTransaction(
                    id = id,
                    categoryId = categoryId,
                    type = type,
                    amountMinor = amountMinor,
                    currencyCode = currencyCode,
                    transactionDateEpochMs = transactionDateEpochMs,
                    description = description,
                    notes = notes,
                    createdAt = entity.createdAt,
                    updatedAt = entity.updatedAt
                )
            )
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "finance_save"))
        } finally {
            fieldKey.fill(0)
            notesBytes?.fill(0)
        }
    }

    override suspend fun deleteTransaction(transactionId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                db.financeTransactionDao().deleteById(transactionId)
                AppResult.Success(Unit)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "finance_delete"))
            }
        }

    private fun FinanceTransactionEntity.toDomain(fieldKey: ByteArray?): FinanceTransaction {
        val decryptedNotes = if (
            fieldKey != null &&
            notesCiphertext != null &&
            notesNonce != null
        ) {
            val result = cryptoService.decrypt(
                key = fieldKey,
                payload = EncryptedPayload(ciphertext = notesCiphertext, nonce = notesNonce),
                associatedData = notesAad(id)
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

        val resolvedType = FinanceTransactionType.entries.firstOrNull { it.name == transactionType }
            ?: FinanceTransactionType.EXPENSE

        return FinanceTransaction(
            id = id,
            categoryId = categoryId,
            type = resolvedType,
            amountMinor = amountMinor,
            currencyCode = currencyCode,
            transactionDateEpochMs = transactionDate,
            description = description,
            notes = decryptedNotes,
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

    private fun notesAad(txId: String): ByteArray =
        "finance-tx-v1:$txId:notes".toByteArray(Charsets.UTF_8)
}
