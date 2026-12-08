package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.database.entity.VaultMetadataEntity
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.VaultKeyEnvelope
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Initializes or opens the encrypted local vault transparently using [DeviceKeyStorage],
 * and provides seamless one-time migration or reset for legacy password-envelope installs.
 */
class DeviceVaultBootstrapUseCase(
    private val dispatchers: DispatcherProvider,
    private val randomProvider: SecureRandomProvider,
    private val subkeyDeriver: HkdfSubkeyDeriver,
    private val keyWrapping: KeyWrapping,
    private val deviceKeyStorage: DeviceKeyStorage,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val databaseHandle: VaultDatabaseHandle,
    private val sessionManager: VaultSessionManager,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    fun hasLegacyPasswordOnlyVault(): Boolean =
        !deviceKeyStorage.isInitialized() && keyStoreRepository.isInitialized()

    suspend fun unlockOrInitializeDeviceVault(): AppResult<Unit> = withContext(dispatchers.default) {
        if (sessionManager.sessionState.value == VaultSessionState.UNLOCKED) {
            return@withContext AppResult.Success(Unit)
        }

        var dek: ByteArray? = null
        var dbKey: ByteArray? = null
        try {
            when {
                deviceKeyStorage.isInitialized() -> {
                    val loaded = withContext(dispatchers.io) { deviceKeyStorage.loadUnwrappedDek() }
                    val unwrappedDek = when (loaded) {
                        is AppResult.Success -> loaded.value.second
                        is AppResult.Failure -> return@withContext loaded
                    }
                    dek = unwrappedDek

                    val derivedDbKey = subkeyDeriver.deriveDatabaseKey(unwrappedDek)
                    dbKey = derivedDbKey

                    val openResult = withContext(dispatchers.io) {
                        databaseHandle.openAndVerify(derivedDbKey)
                    }
                    if (openResult is AppResult.Failure) {
                        databaseHandle.close()
                        return@withContext openResult
                    }

                    sessionManager.openSession(unwrappedDek)
                    dek = null
                    AppResult.Success(Unit)
                }

                !keyStoreRepository.isInitialized() -> {
                    val generatedDek = randomProvider.nextBytes(AesGcmCryptoService.KEY_SIZE_BYTES)
                    dek = generatedDek
                    val vaultId = UUID.randomUUID().toString()
                    val now = clockMs()
                    val derivedDbKey = subkeyDeriver.deriveDatabaseKey(generatedDek)
                    dbKey = derivedDbKey

                    val dbOpenResult = withContext(dispatchers.io) {
                        val opened = databaseHandle.openAndVerify(derivedDbKey)
                        if (opened is AppResult.Failure) {
                            return@withContext opened
                        }
                        databaseHandle.upsertMetadata(
                            VaultMetadataEntity(
                                id = vaultId,
                                schemaVersion = VaultDatabase.SCHEMA_VERSION,
                                vaultFormatVersion = VaultKeyEnvelope.CURRENT_VAULT_FORMAT_VERSION,
                                createdAt = now,
                                updatedAt = now,
                                keyConfigVersion = VaultKeyEnvelope.CURRENT_KEY_CONFIG_VERSION
                            )
                        )
                    }
                    if (dbOpenResult is AppResult.Failure) {
                        withContext(dispatchers.io) { databaseHandle.deleteDatabaseFiles() }
                        return@withContext dbOpenResult
                    }

                    val saveResult = withContext(dispatchers.io) {
                        deviceKeyStorage.saveWrappedDek(vaultId, generatedDek)
                    }
                    if (saveResult is AppResult.Failure) {
                        withContext(dispatchers.io) {
                            databaseHandle.deleteDatabaseFiles()
                            deviceKeyStorage.clear()
                        }
                        return@withContext saveResult
                    }

                    sessionManager.openSession(generatedDek)
                    dek = null
                    AppResult.Success(Unit)
                }

                else -> AppResult.Failure(VaultError.AuthenticationFailed)
            }
        } finally {
            dbKey?.fill(0)
            dek?.fill(0)
        }
    }

    suspend fun migrateLegacyPasswordVault(legacyPassword: CharArray): AppResult<Unit> =
        withContext(dispatchers.default) {
            var dek: ByteArray? = null
            var dbKey: ByteArray? = null
            try {
                if (legacyPassword.isEmpty()) {
                    return@withContext AppResult.Failure(
                        VaultError.InvalidInput(field = "password", reason = "Password lama wajib diisi.")
                    )
                }
                val envelope = when (val envResult = withContext(dispatchers.io) { keyStoreRepository.loadEnvelope() }) {
                    is AppResult.Success -> envResult.value
                    is AppResult.Failure -> return@withContext envResult
                }
                val unwrappedDek = when (
                    val unwrapResult = keyWrapping.unwrapDek(
                        record = envelope.passwordWrappedDek,
                        secret = legacyPassword,
                        domainAad = KeyWrapping.AAD_PASSWORD_WRAP
                    )
                ) {
                    is AppResult.Success -> unwrapResult.value
                    is AppResult.Failure -> return@withContext AppResult.Failure(VaultError.AuthenticationFailed)
                }
                dek = unwrappedDek

                val derivedDbKey = subkeyDeriver.deriveDatabaseKey(unwrappedDek)
                dbKey = derivedDbKey

                val openResult = withContext(dispatchers.io) {
                    databaseHandle.openAndVerify(derivedDbKey)
                }
                if (openResult is AppResult.Failure) {
                    databaseHandle.close()
                    return@withContext openResult
                }

                val saveResult = withContext(dispatchers.io) {
                    deviceKeyStorage.saveWrappedDek(envelope.vaultId, unwrappedDek)
                }
                if (saveResult is AppResult.Failure) {
                    databaseHandle.close()
                    return@withContext saveResult
                }

                withContext(dispatchers.io) {
                    keyStoreRepository.deleteEnvelope()
                }
                sessionManager.openSession(unwrappedDek)
                dek = null
                AppResult.Success(Unit)
            } finally {
                legacyPassword.fill('\u0000')
                dbKey?.fill(0)
                dek?.fill(0)
            }
        }

    suspend fun resetLegacyVaultAndStartFresh(): AppResult<Unit> {
        withContext(dispatchers.io) {
            databaseHandle.deleteDatabaseFiles()
            keyStoreRepository.deleteEnvelope()
            deviceKeyStorage.clear()
        }
        return unlockOrInitializeDeviceVault()
    }
}
