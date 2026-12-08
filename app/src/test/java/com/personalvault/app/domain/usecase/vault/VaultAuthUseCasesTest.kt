package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabaseHandle
import com.personalvault.app.core.database.entity.VaultMetadataEntity
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.InMemoryVaultSessionManager
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.UnlockRateLimiter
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

@OptIn(ExperimentalCoroutinesApi::class)
class VaultAuthUseCasesTest {

    private class TestDispatcherProvider : DispatcherProvider {
        private val testDispatcher = UnconfinedTestDispatcher()
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
        override val main: CoroutineDispatcher = testDispatcher
    }

    private class FakeVaultKeyStoreRepository : VaultKeyStoreRepository {
        var storedEnvelope: VaultKeyEnvelope? = null

        override fun isInitialized(): Boolean = storedEnvelope != null

        override fun loadEnvelope(): AppResult<VaultKeyEnvelope> =
            storedEnvelope?.let { AppResult.Success(it) }
                ?: AppResult.Failure(VaultError.StorageUnavailable)

        override fun saveEnvelopeAtomically(envelope: VaultKeyEnvelope): AppResult<Unit> {
            storedEnvelope = envelope
            return AppResult.Success(Unit)
        }

        override fun deleteEnvelope(): AppResult<Unit> {
            storedEnvelope = null
            return AppResult.Success(Unit)
        }
    }

    private class FakeVaultDatabaseHandle : VaultDatabaseHandle {
        var shouldFailOpen = false
        var openedCount = 0
        var closedCount = 0
        var deletedCount = 0
        var persistedMetadata: VaultMetadataEntity? = null
        var expectedDbKey: ByteArray? = null

        override suspend fun openAndVerify(dbKey: ByteArray): AppResult<Unit> {
            if (shouldFailOpen) {
                return AppResult.Failure(VaultError.DatabaseFailure("open_failed"))
            }
            val expected = expectedDbKey
            if (expected != null && !expected.contentEquals(dbKey)) {
                return AppResult.Failure(VaultError.DatabaseFailure("wrong_db_key"))
            }
            expectedDbKey = dbKey.copyOf()
            openedCount++
            return AppResult.Success(Unit)
        }

        override suspend fun upsertMetadata(metadata: VaultMetadataEntity): AppResult<Unit> {
            persistedMetadata = metadata
            return AppResult.Success(Unit)
        }

        override fun close() {
            closedCount++
        }

        override fun deleteDatabaseFiles() {
            deletedCount++
            expectedDbKey = null
            persistedMetadata = null
        }
    }

    private fun createFixture(clock: () -> Long = { 10_000L }): TestFixture {
        val dispatchers = TestDispatcherProvider()
        val randomProvider = SecureRandomProvider()
        val keyWrapping = KeyWrapping(
            randomProvider = randomProvider,
            keyDerivation = KeyDerivation(),
            cryptoService = AesGcmCryptoService(randomProvider),
            defaultIterations = 10_000
        )
        val subkeyDeriver = HkdfSubkeyDeriver()
        val keyStore = FakeVaultKeyStoreRepository()
        val dbHandle = FakeVaultDatabaseHandle()
        val rateLimiter = UnlockRateLimiter(clockMs = clock)
        val sessionManager = InMemoryVaultSessionManager(
            initialState = VaultSessionState.NOT_INITIALIZED,
            subkeyDeriver = subkeyDeriver,
            clockMs = clock
        )
        return TestFixture(
            setupUseCase = SetupVaultUseCase(
                dispatchers, randomProvider, keyWrapping, subkeyDeriver, keyStore, dbHandle, sessionManager, clock
            ),
            unlockUseCase = UnlockVaultUseCase(
                dispatchers, keyWrapping, subkeyDeriver, keyStore, dbHandle, sessionManager, rateLimiter
            ),
            lockUseCase = LockVaultUseCase(sessionManager, dbHandle),
            changePasswordUseCase = ChangeMasterPasswordUseCase(
                dispatchers, keyWrapping, keyStore, sessionManager, clock
            ),
            recoverUseCase = RecoverVaultUseCase(
                dispatchers, randomProvider, keyWrapping, keyStore, sessionManager, rateLimiter, clock
            ),
            keyStore = keyStore,
            dbHandle = dbHandle,
            sessionManager = sessionManager
        )
    }

    private data class TestFixture(
        val setupUseCase: SetupVaultUseCase,
        val unlockUseCase: UnlockVaultUseCase,
        val lockUseCase: LockVaultUseCase,
        val changePasswordUseCase: ChangeMasterPasswordUseCase,
        val recoverUseCase: RecoverVaultUseCase,
        val keyStore: FakeVaultKeyStoreRepository,
        val dbHandle: FakeVaultDatabaseHandle,
        val sessionManager: InMemoryVaultSessionManager
    )

    @Test
    fun setup_and_unlock_and_lock_lifecycle() = runTest {
        val f = createFixture()
        val recovery = f.setupUseCase.generateRecoveryKey()

        val setupResult = f.setupUseCase.execute(
            masterPassword = "my-strong-master-pw".toCharArray(),
            confirmPassword = "my-strong-master-pw".toCharArray(),
            expectedRecoveryKey = recovery,
            recoveryKeyConfirmation = recovery.lowercase().replace("-", " ")
        )

        assertTrue(setupResult is AppResult.Success)
        assertTrue(f.keyStore.isInitialized())
        assertEquals(VaultSessionState.UNLOCKED, f.sessionManager.sessionState.value)

        val initialDbKey = (f.sessionManager.requireDatabaseKey() as AppResult.Success).value
        f.lockUseCase.execute()
        assertEquals(VaultSessionState.LOCKED, f.sessionManager.sessionState.value)

        val wrongUnlock = f.unlockUseCase.execute("wrong-password-123".toCharArray())
        assertTrue(wrongUnlock is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (wrongUnlock as AppResult.Failure).error)

        val rightUnlock = f.unlockUseCase.execute("my-strong-master-pw".toCharArray())
        assertTrue(rightUnlock is AppResult.Success)
        assertEquals(VaultSessionState.UNLOCKED, f.sessionManager.sessionState.value)
        val unlockedDbKey = (f.sessionManager.requireDatabaseKey() as AppResult.Success).value
        assertArrayEquals(initialDbKey, unlockedDbKey)
    }

    @Test
    fun setup_rollsBackEnvelopeAndDatabaseOnDatabaseFailure() = runTest {
        val f = createFixture()
        f.dbHandle.shouldFailOpen = true
        val recovery = f.setupUseCase.generateRecoveryKey()

        val result = f.setupUseCase.execute(
            masterPassword = "my-strong-master-pw".toCharArray(),
            confirmPassword = "my-strong-master-pw".toCharArray(),
            expectedRecoveryKey = recovery,
            recoveryKeyConfirmation = recovery
        )

        assertTrue(result is AppResult.Failure)
        assertFalse(f.keyStore.isInitialized())
        assertTrue(f.dbHandle.deletedCount > 0)
        assertEquals(VaultSessionState.NOT_INITIALIZED, f.sessionManager.sessionState.value)
    }

    @Test
    fun changeMasterPassword_preservesDekAndInvalidatesOldPassword() = runTest {
        val f = createFixture()
        val recovery = f.setupUseCase.generateRecoveryKey()
        f.setupUseCase.execute(
            masterPassword = "initial-password-1".toCharArray(),
            confirmPassword = "initial-password-1".toCharArray(),
            expectedRecoveryKey = recovery,
            recoveryKeyConfirmation = recovery
        )
        val originalDbKey = (f.sessionManager.requireDatabaseKey() as AppResult.Success).value

        val changeResult = f.changePasswordUseCase.execute(
            currentPassword = "initial-password-1".toCharArray(),
            newPassword = "updated-password-2".toCharArray(),
            confirmNewPassword = "updated-password-2".toCharArray()
        )
        assertTrue(changeResult is AppResult.Success)
        assertEquals(VaultSessionState.LOCKED, f.sessionManager.sessionState.value)

        val oldPwUnlock = f.unlockUseCase.execute("initial-password-1".toCharArray())
        assertTrue(oldPwUnlock is AppResult.Failure)

        val newPwUnlock = f.unlockUseCase.execute("updated-password-2".toCharArray())
        assertTrue(newPwUnlock is AppResult.Success)
        val newDbKey = (f.sessionManager.requireDatabaseKey() as AppResult.Success).value
        assertArrayEquals(originalDbKey, newDbKey)
    }

    @Test
    fun recoverVault_unwrapsExistingDekAndRotatesRecoveryKey() = runTest {
        val f = createFixture()
        val recovery = f.setupUseCase.generateRecoveryKey()
        f.setupUseCase.execute(
            masterPassword = "initial-password-1".toCharArray(),
            confirmPassword = "initial-password-1".toCharArray(),
            expectedRecoveryKey = recovery,
            recoveryKeyConfirmation = recovery
        )
        val originalDbKey = (f.sessionManager.requireDatabaseKey() as AppResult.Success).value
        f.lockUseCase.execute()

        val wrongRecovery = f.recoverUseCase.execute(
            recoveryKeyInput = "AAAA-BBBB-CCCC-DDDD",
            newMasterPassword = "recovered-password-1".toCharArray(),
            confirmNewPassword = "recovered-password-1".toCharArray()
        )
        assertTrue(wrongRecovery is AppResult.Failure)

        val recoverResult = f.recoverUseCase.execute(
            recoveryKeyInput = recovery,
            newMasterPassword = "recovered-password-1".toCharArray(),
            confirmNewPassword = "recovered-password-1".toCharArray()
        )
        assertTrue(recoverResult is AppResult.Success)
        val rotatedRecovery = (recoverResult as AppResult.Success).value
        assertNotEquals(recovery, rotatedRecovery)

        val unlockWithNewPw = f.unlockUseCase.execute("recovered-password-1".toCharArray())
        assertTrue(unlockWithNewPw is AppResult.Success)
        val recoveredDbKey = (f.sessionManager.requireDatabaseKey() as AppResult.Success).value
        assertArrayEquals(originalDbKey, recoveredDbKey)
    }
}
