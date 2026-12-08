package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import kotlinx.coroutines.withContext

/**
 * FL-14: Re-wraps the existing Vault DEK with a new master password without losing data.
 */
class ChangeMasterPasswordUseCase(
    private val dispatchers: DispatcherProvider,
    private val keyWrapping: KeyWrapping,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val sessionManager: VaultSessionManager,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onCredentialsChanged: () -> Unit = {}
) {
    suspend fun execute(
        currentPassword: CharArray,
        newPassword: CharArray,
        confirmNewPassword: CharArray
    ): AppResult<Unit> = withContext(dispatchers.default) {
        var dek: ByteArray? = null
        var verifyDek: ByteArray? = null
        try {
            if (currentPassword.isEmpty()) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "currentPassword",
                        reason = "Master password saat ini wajib diisi."
                    )
                )
            }

            PasswordPolicyValidator.validateNewPassword(newPassword, confirmNewPassword)?.let {
                return@withContext AppResult.Failure(it)
            }

            val envelopeResult = withContext(dispatchers.io) {
                keyStoreRepository.loadEnvelope()
            }
            val envelope = when (envelopeResult) {
                is AppResult.Success -> envelopeResult.value
                is AppResult.Failure -> return@withContext envelopeResult
            }

            val unwrapResult = keyWrapping.unwrapDek(
                record = envelope.passwordWrappedDek,
                secret = currentPassword,
                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
            )
            val existingDek = when (unwrapResult) {
                is AppResult.Success -> unwrapResult.value
                is AppResult.Failure -> return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
            }
            dek = existingDek

            val newPasswordWrapped = keyWrapping.wrapDek(
                dek = existingDek,
                secret = newPassword,
                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
            )

            // Verify the newly wrapped record unwraps to the exact same DEK before committing.
            val verifyResult = keyWrapping.unwrapDek(
                record = newPasswordWrapped,
                secret = newPassword,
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

            val updatedEnvelope = envelope.copy(
                updatedAtEpochMs = clockMs(),
                passwordWrappedDek = newPasswordWrapped
            )
            val saveResult = withContext(dispatchers.io) {
                keyStoreRepository.saveEnvelopeAtomically(updatedEnvelope)
            }
            if (saveResult is AppResult.Failure) {
                return@withContext saveResult
            }

            onCredentialsChanged()
            sessionManager.lock()
            AppResult.Success(Unit)
        } finally {
            currentPassword.fill('\u0000')
            newPassword.fill('\u0000')
            confirmNewPassword.fill('\u0000')
            dek?.fill(0)
            verifyDek?.fill(0)
        }
    }
}
