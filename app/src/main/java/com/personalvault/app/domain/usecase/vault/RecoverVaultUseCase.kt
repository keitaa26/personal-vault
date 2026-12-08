package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.UnlockRateLimiter
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import kotlinx.coroutines.withContext

/**
 * FL-15: Recovers access to the existing Vault DEK using the recovery key, sets a new
 * master password, and rotates the recovery key cleanly.
 */
class RecoverVaultUseCase(
    private val dispatchers: DispatcherProvider,
    private val randomProvider: SecureRandomProvider,
    private val keyWrapping: KeyWrapping,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val sessionManager: VaultSessionManager,
    private val rateLimiter: UnlockRateLimiter,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onCredentialsChanged: () -> Unit = {}
) {
    suspend fun execute(
        recoveryKeyInput: String,
        newMasterPassword: CharArray,
        confirmNewPassword: CharArray
    ): AppResult<String> = withContext(dispatchers.default) {
        var normalizedRecovery: CharArray? = null
        var normalizedRotatedRecovery: CharArray? = null
        var dek: ByteArray? = null
        var verifyDek: ByteArray? = null

        try {
            val remainingLockout = rateLimiter.remainingLockoutMs()
            if (remainingLockout > 0L) {
                val seconds = (remainingLockout + 999L) / 1_000L
                return@withContext AppResult.Failure(VaultError.RateLimited(seconds))
            }

            PasswordPolicyValidator.validateNewPassword(newMasterPassword, confirmNewPassword)?.let {
                return@withContext AppResult.Failure(it)
            }

            normalizedRecovery = randomProvider.normalizeRecoveryKey(recoveryKeyInput)
            if (normalizedRecovery.isEmpty()) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "recoveryKey",
                        reason = "Recovery key wajib diisi."
                    )
                )
            }

            val envelopeResult = withContext(dispatchers.io) {
                keyStoreRepository.loadEnvelope()
            }
            val envelope = when (envelopeResult) {
                is AppResult.Success -> envelopeResult.value
                is AppResult.Failure -> return@withContext envelopeResult
            }

            val unwrapResult = keyWrapping.unwrapDek(
                record = envelope.recoveryWrappedDek,
                secret = normalizedRecovery,
                domainAad = KeyWrapping.AAD_RECOVERY_WRAP
            )
            val existingDek = when (unwrapResult) {
                is AppResult.Success -> unwrapResult.value
                is AppResult.Failure -> {
                    rateLimiter.recordFailure()
                    val lockout = rateLimiter.remainingLockoutMs()
                    return@withContext if (lockout > 0L) {
                        AppResult.Failure(VaultError.RateLimited((lockout + 999L) / 1_000L))
                    } else {
                        AppResult.Failure(VaultError.AuthenticationFailed)
                    }
                }
            }
            dek = existingDek

            val newPasswordWrapped = keyWrapping.wrapDek(
                dek = existingDek,
                secret = newMasterPassword,
                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
            )

            val verifyResult = keyWrapping.unwrapDek(
                record = newPasswordWrapped,
                secret = newMasterPassword,
                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
            )
            val verifiedDek = when (verifyResult) {
                is AppResult.Success -> verifyResult.value
                is AppResult.Failure -> return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
            }
            verifyDek = verifiedDek
            if (!verifiedDek.contentEquals(existingDek)) {
                return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
            }

            val rotatedRecoveryKey = randomProvider.generateRecoveryKey()
            val rotatedChars = randomProvider.normalizeRecoveryKey(rotatedRecoveryKey)
            normalizedRotatedRecovery = rotatedChars

            val rotatedRecoveryWrapped = keyWrapping.wrapDek(
                dek = existingDek,
                secret = rotatedChars,
                domainAad = KeyWrapping.AAD_RECOVERY_WRAP
            )

            val updatedEnvelope = envelope.copy(
                updatedAtEpochMs = clockMs(),
                passwordWrappedDek = newPasswordWrapped,
                recoveryWrappedDek = rotatedRecoveryWrapped
            )
            val saveResult = withContext(dispatchers.io) {
                keyStoreRepository.saveEnvelopeAtomically(updatedEnvelope)
            }
            if (saveResult is AppResult.Failure) {
                return@withContext saveResult
            }

            rateLimiter.recordSuccess()
            onCredentialsChanged()
            sessionManager.lock()
            AppResult.Success(rotatedRecoveryKey)
        } finally {
            newMasterPassword.fill('\u0000')
            confirmNewPassword.fill('\u0000')
            normalizedRecovery?.fill('\u0000')
            normalizedRotatedRecovery?.fill('\u0000')
            dek?.fill(0)
            verifyDek?.fill(0)
        }
    }
}
