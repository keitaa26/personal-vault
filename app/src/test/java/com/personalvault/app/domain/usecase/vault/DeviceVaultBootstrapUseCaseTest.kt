package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.database.entity.VaultMetadataEntity
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.InMemoryVaultSessionManager
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.VaultKeyEnvelope
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceVaultBootstrapUseCaseTest {

    private class TestDispatcherProvider : DispatcherProvider {
        private val d = UnconfinedTestDispatcher()
        override val io: CoroutineDispatcher = d
        override val default: CoroutineDispatcher = d
        override val main: CoroutineDispatcher = d
    }

    private class FakeDeviceKeyStorage : DeviceKeyStorage {
        var storedVaultId: String? = null
        var storedDek: ByteArray? = null

        override fun isInitialized(): Boolean = storedVaultId != null && storedDek != null
        override fun getVaultId(): String? = storedVaultId

        override fun saveWrappedDek(vaultId: String, dek: ByteArray): AppResult<Unit> {
            this.storedVaultId = vaultId
            this.storedDek = dek.copyOf()
            return AppResult.Success(Unit)
        }

        override fun saveWrappedDekToFile(targetFile: File, vaultId: String, dek: ByteArray): AppResult<Unit> {
            targetFile.parentFile?.mkdirs()
            targetFile.writeText(vaultId)
            return AppResult.Success(Unit)
        }

        override fun loadUnwrappedDek(): AppResult<Pair<String, ByteArray>> {
            val id = storedVaultId
            val dek = storedDek
            return if (id != null && dek != null) {
                AppResult.Success(id to dek.copyOf())
            } else {
                AppResult.Failure(VaultError.StorageUnavailable)
            }
        }

        override fun clear(): AppResult<Unit> {
            storedVaultId = null
            storedDek?.fill(0)
            storedDek = null
            return AppResult.Success(Unit)
        }
    }

    private class FakeKeyStoreRepository : VaultKeyStoreRepository {
        var envelope: VaultKeyEnvelope? = null
        override fun isInitialized(): Boolean = envelope != null
        override fun loadEnvelope(): AppResult<VaultKeyEnvelope> =
            envelope?.let { AppResult.Success(it) } ?: AppResult.Failure(VaultError.StorageUnavailable)

        override fun saveEnvelopeAtomically(envelope: VaultKeyEnvelope): AppResult<Unit> {
            this.envelope = envelope
            return AppResult.Success(Unit)
        }

        override fun deleteEnvelope(): AppResult<Unit> {
            envelope = null
            return AppResult.Success(Unit)
        }
    }

    private class FakeDatabaseHandle : VaultDatabaseHandle {
        var expectedDbKey: ByteArray? = null
        var metadata: VaultMetadataEntity? = null
        var deletedCount = 0

        override suspend fun openAndVerify(dbKey: ByteArray): AppResult<Unit> {
            val expected = expectedDbKey
            if (expected != null && !expected.contentEquals(dbKey)) {
                return AppResult.Failure(VaultError.DatabaseFailure("wrong_key"))
            }
            expectedDbKey = dbKey.copyOf()
            return AppResult.Success(Unit)
        }

        override suspend fun upsertMetadata(metadata: VaultMetadataEntity): AppResult<Unit> {
            this.metadata = metadata
            return AppResult.Success(Unit)
        }

        override fun close() {}

        override fun deleteDatabaseFiles() {
            deletedCount++
            expectedDbKey = null
            metadata = null
        }
    }

    @Test
    fun freshInstall_autoInitializesAndReopensWithSameDbKey() = runTest {
        val dispatchers = TestDispatcherProvider()
        val random = SecureRandomProvider()
        val subkeyDeriver = HkdfSubkeyDeriver()
        val keyWrapping = KeyWrapping(random, KeyDerivation(), AesGcmCryptoService(random), defaultIterations = 10_000)
        val deviceStorage = FakeDeviceKeyStorage()
        val keyStore = FakeKeyStoreRepository()
        val dbHandle = FakeDatabaseHandle()
        val sessionManager = InMemoryVaultSessionManager(
            initialState = VaultSessionState.LOCKED,
            subkeyDeriver = subkeyDeriver
        )
        val useCase = DeviceVaultBootstrapUseCase(
            dispatchers = dispatchers,
            randomProvider = random,
            subkeyDeriver = subkeyDeriver,
            keyWrapping = keyWrapping,
            deviceKeyStorage = deviceStorage,
            keyStoreRepository = keyStore,
            databaseHandle = dbHandle,
            sessionManager = sessionManager
        )

        assertFalse(useCase.hasLegacyPasswordOnlyVault())
        val firstOpen = useCase.unlockOrInitializeDeviceVault()
        assertTrue(firstOpen is AppResult.Success)
        assertTrue(deviceStorage.isInitialized())
        assertEquals(VaultSessionState.UNLOCKED, sessionManager.sessionState.value)
        val firstDbKey = (sessionManager.requireDatabaseKey() as AppResult.Success).value

        sessionManager.lock()
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)

        val secondOpen = useCase.unlockOrInitializeDeviceVault()
        assertTrue(secondOpen is AppResult.Success)
        assertEquals(VaultSessionState.UNLOCKED, sessionManager.sessionState.value)
        val secondDbKey = (sessionManager.requireDatabaseKey() as AppResult.Success).value
        assertArrayEquals(firstDbKey, secondDbKey)
    }

    @Test
    fun legacyPasswordVault_migratesOrResetsCleanly() = runTest {
        val dispatchers = TestDispatcherProvider()
        val random = SecureRandomProvider()
        val subkeyDeriver = HkdfSubkeyDeriver()
        val keyWrapping = KeyWrapping(random, KeyDerivation(), AesGcmCryptoService(random), defaultIterations = 10_000)
        val deviceStorage = FakeDeviceKeyStorage()
        val keyStore = FakeKeyStoreRepository()
        val dbHandle = FakeDatabaseHandle()
        val sessionManager = InMemoryVaultSessionManager(
            initialState = VaultSessionState.LOCKED,
            subkeyDeriver = subkeyDeriver
        )

        val legacyDek = random.nextBytes(32)
        dbHandle.expectedDbKey = subkeyDeriver.deriveDatabaseKey(legacyDek)
        keyStore.saveEnvelopeAtomically(
            VaultKeyEnvelope(
                vaultId = "legacy-vault-id",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
                passwordWrappedDek = keyWrapping.wrapDek(legacyDek, "old-master-pw".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
                recoveryWrappedDek = keyWrapping.wrapDek(legacyDek, "OLD-REC-KEY".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
            )
        )

        val useCase = DeviceVaultBootstrapUseCase(
            dispatchers = dispatchers,
            randomProvider = random,
            subkeyDeriver = subkeyDeriver,
            keyWrapping = keyWrapping,
            deviceKeyStorage = deviceStorage,
            keyStoreRepository = keyStore,
            databaseHandle = dbHandle,
            sessionManager = sessionManager
        )

        assertTrue(useCase.hasLegacyPasswordOnlyVault())
        assertTrue(useCase.unlockOrInitializeDeviceVault() is AppResult.Failure)

        val wrongPw = useCase.migrateLegacyPasswordVault("wrong".toCharArray())
        assertTrue(wrongPw is AppResult.Failure)

        val migrated = useCase.migrateLegacyPasswordVault("old-master-pw".toCharArray())
        assertTrue(migrated is AppResult.Success)
        assertFalse(useCase.hasLegacyPasswordOnlyVault())
        assertTrue(deviceStorage.isInitialized())
        assertFalse(keyStore.isInitialized())
        assertArrayEquals(
            subkeyDeriver.deriveDatabaseKey(legacyDek),
            (sessionManager.requireDatabaseKey() as AppResult.Success).value
        )

        // Reset path wipes old vault and starts fresh with a different vaultId and DEK
        sessionManager.lock()
        deviceStorage.clear()
        keyStore.saveEnvelopeAtomically(
            VaultKeyEnvelope(
                vaultId = "legacy-vault-id",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
                passwordWrappedDek = keyWrapping.wrapDek(legacyDek, "old-master-pw".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
                recoveryWrappedDek = keyWrapping.wrapDek(legacyDek, "OLD-REC-KEY".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
            )
        )
        val reset = useCase.resetLegacyVaultAndStartFresh()
        assertTrue(reset is AppResult.Success)
        assertTrue(dbHandle.deletedCount > 0)
        assertNotEquals("legacy-vault-id", deviceStorage.getVaultId())
        assertEquals(VaultSessionState.UNLOCKED, sessionManager.sessionState.value)
    }
}
