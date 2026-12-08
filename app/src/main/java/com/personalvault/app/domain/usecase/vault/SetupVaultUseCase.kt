package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.database.entity.VaultMetadataEntity
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.VaultKeyEnvelope
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * UC-01 / FL-02: Transactional first-time vault initialization.
 */
class SetupVaultUseCase(
    private val dispatchers: DispatcherProvider,
    private val randomProvider: SecureRandomProvider,
    private val keyWrapping: KeyWrapping,
    private val subkeyDeriver: HkdfSubkeyDeriver,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val databaseHandle: VaultDatabaseHandle,
    private val sessionManager: VaultSessionManager,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    fun generateRecoveryKey(): String = randomProvider.generateRecoveryKey()

    suspend fun execute(
        masterPassword: CharArray,
        confirmPassword: CharArray,
        expectedRecoveryKey: String,
        recoveryKeyConfirmation: String
    ): AppResult<Unit> = withContext(dispatchers.default) {
        var dek: ByteArray? = null
        var dbKey: ByteArray? = null
        var normalizedExpected: CharArray? = null
        var normalizedEntered: CharArray? = null

        try {
            if (keyStoreRepository.isInitialized()) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Vault sudah diinisialisasi.")
                )
            }

            PasswordPolicyValidator.validateNewPassword(masterPassword, confirmPassword)?.let {
                return@withContext AppResult.Failure(it)
            }

            normalizedExpected = randomProvider.normalizeRecoveryKey(expectedRecoveryKey)
            normalizedEntered = randomProvider.normalizeRecoveryKey(recoveryKeyConfirmation)

            if (normalizedExpected.isEmpty() || !normalizedExpected.contentEquals(normalizedEntered)) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "recoveryKey",
                        reason = "Verifikasi recovery key tidak cocok."
                    )
                )
            }

            val generatedDek = randomProvider.nextBytes(AesGcmCryptoService.KEY_SIZE_BYTES)
            dek = generatedDek

            val passwordWrapped = keyWrapping.wrapDek(
                dek = generatedDek,
                secret = masterPassword,
                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
            )
            val recoveryWrapped = keyWrapping.wrapDek(
                dek = generatedDek,
                secret = normalizedExpected,
                domainAad = KeyWrapping.AAD_RECOVERY_WRAP
            )

            val derivedDbKey = subkeyDeriver.deriveDatabaseKey(generatedDek)
            dbKey = derivedDbKey

            val now = clockMs()
            val vaultId = UUID.randomUUID().toString()

            val openResult = withContext(dispatchers.io) {
                val opened = databaseHandle.openAndVerify(derivedDbKey)
                if (opened is AppResult.Failure) {
                    return@withContext opened
                }
                val metadata = VaultMetadataEntity(
                    id = vaultId,
                    schemaVersion = VaultDatabase.SCHEMA_VERSION,
                    vaultFormatVersion = VaultKeyEnvelope.CURRENT_VAULT_FORMAT_VERSION,
                    createdAt = now,
                    updatedAt = now,
                    keyConfigVersion = VaultKeyEnvelope.CURRENT_KEY_CONFIG_VERSION
                )
                databaseHandle.upsertMetadata(metadata)
            }

            if (openResult is AppResult.Failure) {
                rollbackPartialSetup()
                return@withContext openResult
            }

            val envelope = VaultKeyEnvelope(
                vaultId = vaultId,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                passwordWrappedDek = passwordWrapped,
                recoveryWrappedDek = recoveryWrapped
            )
            val saveEnvelopeResult = withContext(dispatchers.io) {
                keyStoreRepository.saveEnvelopeAtomically(envelope)
            }
            if (saveEnvelopeResult is AppResult.Failure) {
                rollbackPartialSetup()
                return@withContext saveEnvelopeResult
            }

            sessionManager.openSession(generatedDek)
            dek = null
            AppResult.Success(Unit)
        } finally {
            masterPassword.fill('\u0000')
            confirmPassword.fill('\u0000')
            normalizedExpected?.fill('\u0000')
            normalizedEntered?.fill('\u0000')
            dbKey?.fill(0)
            dek?.fill(0)
        }
    }

    private suspend fun rollbackPartialSetup() {
        withContext(dispatchers.io) {
            databaseHandle.deleteDatabaseFiles()
            keyStoreRepository.deleteEnvelope()
        }
    }
}
