package com.personalvault.app.domain.usecase.password

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import kotlinx.coroutines.withContext

/**
 * Re-authenticates the user's master password before sensitive actions such as revealing or copying a password.
 */
class VerifyReauthUseCase(
    private val dispatchers: DispatcherProvider,
    private val keyWrapping: KeyWrapping,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val sessionManager: VaultSessionManager
) {
    suspend fun execute(masterPassword: CharArray): AppResult<Unit> = withContext(dispatchers.default) {
        var unwrappedDek: ByteArray? = null
        try {
            if (sessionManager.sessionState.value != VaultSessionState.UNLOCKED) {
                return@withContext AppResult.Failure(VaultError.VaultLocked)
            }
            if (masterPassword.isEmpty()) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "password",
                        reason = "Master password wajib diisi."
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

            return@withContext when (
                val unwrapResult = keyWrapping.unwrapDek(
                    record = envelope.passwordWrappedDek,
                    secret = masterPassword,
                    domainAad = KeyWrapping.AAD_PASSWORD_WRAP
                )
            ) {
                is AppResult.Success -> {
                    unwrappedDek = unwrapResult.value
                    sessionManager.onUserInteraction()
                    AppResult.Success(Unit)
                }
                is AppResult.Failure -> AppResult.Failure(VaultError.AuthenticationFailed)
            }
        } finally {
            masterPassword.fill('\u0000')
            unwrappedDek?.fill(0)
        }
    }
}
