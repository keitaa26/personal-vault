package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.security.BiometricKeyManager
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.UnlockRateLimiter
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

/**
 * UC-15: Opt-in biometric enrollment and device-bound unlock with safe fallback to master password.
 */
class BiometricUnlockUseCase(
    private val dispatchers: DispatcherProvider,
    private val keyWrapping: KeyWrapping,
    private val subkeyDeriver: HkdfSubkeyDeriver,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val biometricKeyManager: BiometricKeyManager,
    private val databaseHandle: VaultDatabaseHandle,
    private val sessionManager: VaultSessionManager,
    private val preferencesRepository: PreferencesRepository,
    private val rateLimiter: UnlockRateLimiter
) {
    fun hasEnrolledBiometric(): Boolean = biometricKeyManager.hasEnrolledBiometricKey()

    fun prepareEnrollmentCipher(): AppResult<Cipher> =
        biometricKeyManager.createEncryptCipher()

    fun prepareUnlockCipher(): AppResult<Cipher> =
        biometricKeyManager.createDecryptCipher()

    suspend fun enrollWithPasswordAndCipher(
        masterPassword: CharArray,
        authenticatedCipher: Cipher
    ): AppResult<Unit> = withContext(dispatchers.default) {
        var dek: ByteArray? = null
        try {
            if (masterPassword.isEmpty()) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(field = "password", reason = "Master password wajib diisi.")
                )
            }
            val envelope = when (val envResult = withContext(dispatchers.io) { keyStoreRepository.loadEnvelope() }) {
                is AppResult.Success -> envResult.value
                is AppResult.Failure -> return@withContext envResult
            }
            val unwrappedDek = when (
                val unwrapResult = keyWrapping.unwrapDek(
                    record = envelope.passwordWrappedDek,
                    secret = masterPassword,
                    domainAad = KeyWrapping.AAD_PASSWORD_WRAP
                )
            ) {
                is AppResult.Success -> unwrapResult.value
                is AppResult.Failure -> return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
            }
            dek = unwrappedDek

            val saveResult = withContext(dispatchers.io) {
                biometricKeyManager.saveWrappedDek(unwrappedDek, authenticatedCipher)
            }
            if (saveResult is AppResult.Failure) {
                return@withContext saveResult
            }
            preferencesRepository.setBiometricEnabled(true)
            AppResult.Success(Unit)
        } finally {
            masterPassword.fill('\u0000')
            dek?.fill(0)
        }
    }

    suspend fun unlockWithCipher(authenticatedCipher: Cipher): AppResult<Unit> =
        withContext(dispatchers.default) {
            var dek: ByteArray? = null
            var dbKey: ByteArray? = null
            try {
                val remaining = rateLimiter.remainingLockoutMs()
                if (remaining > 0L) {
                    return@withContext AppResult.Failure(VaultError.RateLimited((remaining + 999L) / 1_000L))
                }

                val unwrappedDek = when (val unwrapResult = biometricKeyManager.unwrapDek(authenticatedCipher)) {
                    is AppResult.Success -> unwrapResult.value
                    is AppResult.Failure -> {
                        disableBiometric()
                        return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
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

                sessionManager.openSession(unwrappedDek)
                dek = null
                AppResult.Success(Unit)
            } finally {
                dbKey?.fill(0)
                dek?.fill(0)
            }
        }

    suspend fun disableBiometric() {
        withContext(dispatchers.io) {
            biometricKeyManager.clearBiometricEnrollment()
            preferencesRepository.setBiometricEnabled(false)
        }
    }
}
