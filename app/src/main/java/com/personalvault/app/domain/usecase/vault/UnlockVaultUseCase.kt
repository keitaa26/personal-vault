package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.UnlockRateLimiter
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import kotlinx.coroutines.withContext

/**
 * UC-02 / FL-03: Authenticates the master password, unwraps the Vault DEK, and opens the DB.
 */
class UnlockVaultUseCase(
    private val dispatchers: DispatcherProvider,
    private val keyWrapping: KeyWrapping,
    private val subkeyDeriver: HkdfSubkeyDeriver,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val databaseHandle: VaultDatabaseHandle,
    private val sessionManager: VaultSessionManager,
    private val rateLimiter: UnlockRateLimiter
) {
    suspend fun execute(masterPassword: CharArray): AppResult<Unit> = withContext(dispatchers.default) {
        var dek: ByteArray? = null
        var dbKey: ByteArray? = null
        try {
            val remainingLockout = rateLimiter.remainingLockoutMs()
            if (remainingLockout > 0L) {
                val seconds = (remainingLockout + 999L) / 1_000L
                return@withContext AppResult.Failure(VaultError.RateLimited(seconds))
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

            val unwrapResult = keyWrapping.unwrapDek(
                record = envelope.passwordWrappedDek,
                secret = masterPassword,
                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
            )
            val unwrappedDek = when (unwrapResult) {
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
            dek = unwrappedDek

            val derivedDbKey = subkeyDeriver.deriveDatabaseKey(unwrappedDek)
            dbKey = derivedDbKey

            val dbResult = withContext(dispatchers.io) {
                databaseHandle.openAndVerify(derivedDbKey)
            }
            if (dbResult is AppResult.Failure) {
                databaseHandle.close()
                return@withContext dbResult
            }

            rateLimiter.recordSuccess()
            sessionManager.openSession(unwrappedDek)
            dek = null
            AppResult.Success(Unit)
        } finally {
            masterPassword.fill('\u0000')
            dbKey?.fill(0)
            dek?.fill(0)
        }
    }
}
