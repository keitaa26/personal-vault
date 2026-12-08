package com.personalvault.app.domain.usecase.backup

import com.personalvault.app.core.backup.BackupArchiveCodec
import com.personalvault.app.core.backup.VaultBackupManager
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.FileVaultKeyStoreRepository
import com.personalvault.app.core.security.AndroidDeviceKeyStorage
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.InMemoryVaultSessionManager
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.VaultKeyEnvelope
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.AppThemeMode
import com.personalvault.app.domain.model.SecurityPreferences
import com.personalvault.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class BackupRestoreUseCasesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestDispatcherProvider : DispatcherProvider {
        private val d = UnconfinedTestDispatcher()
        override val io: CoroutineDispatcher = d
        override val default: CoroutineDispatcher = d
        override val main: CoroutineDispatcher = d
    }

    private class FakePreferencesRepository : PreferencesRepository {
        val state = MutableStateFlow(SecurityPreferences(biometricEnabled = true))
        override val preferences: Flow<SecurityPreferences> = state
        override suspend fun setThemeMode(mode: AppThemeMode) { state.value = state.value.copy(themeMode = mode) }
        override suspend fun setAutoLockTimeoutSeconds(seconds: Long) {}
        override suspend fun setBackgroundLockTimeoutSeconds(seconds: Long) {}
        override suspend fun setClipboardClearTimeoutSeconds(seconds: Long) {}
        override suspend fun setProtectRecentApps(enabled: Boolean) {}
        override suspend fun setBiometricEnabled(enabled: Boolean) { state.value = state.value.copy(biometricEnabled = enabled) }
        override suspend fun setAppLockEnabled(enabled: Boolean) { state.value = state.value.copy(appLockEnabled = enabled) }
    }

    private class FakeDeviceKeyStorage(
        private val vaultDir: File
    ) : DeviceKeyStorage {
        private val file: File
            get() = File(vaultDir, AndroidDeviceKeyStorage.DEVICE_DEK_FILE_NAME)

        override fun isInitialized(): Boolean = file.exists() && file.length() > 0L

        override fun getVaultId(): String? = if (isInitialized()) {
            file.readText().substringBefore(":")
        } else {
            null
        }

        override fun saveWrappedDek(vaultId: String, dek: ByteArray): AppResult<Unit> =
            saveWrappedDekToFile(file, vaultId, dek)

        override fun saveWrappedDekToFile(targetFile: File, vaultId: String, dek: ByteArray): AppResult<Unit> {
            targetFile.parentFile?.mkdirs()
            val hex = dek.joinToString("") { "%02x".format(it) }
            targetFile.writeText("$vaultId:$hex")
            return AppResult.Success(Unit)
        }

        override fun loadUnwrappedDek(): AppResult<Pair<String, ByteArray>> {
            val parts = file.readText().split(":")
            val id = parts[0]
            val hex = parts[1]
            val dek = ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return AppResult.Success(id to dek)
        }

        override fun clear(): AppResult<Unit> {
            file.delete()
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun backupAndStagedRestore_worksAcrossDevicesAndExcludesBiometricKey() = runTest {
        val dispatchers = TestDispatcherProvider()
        val random = SecureRandomProvider()
        val crypto = AesGcmCryptoService(random)
        val keyWrapping = KeyWrapping(random, KeyDerivation(), crypto, defaultIterations = 10_000)
        val codec = BackupArchiveCodec(random, keyWrapping, crypto)

        // Device A setup
        val deviceAVaultDir = tempFolder.newFolder("deviceA")
        val deviceAKeyStore = FileVaultKeyStoreRepository(deviceAVaultDir)
        val dek = random.nextBytes(32)
        deviceAKeyStore.saveEnvelopeAtomically(
            VaultKeyEnvelope(
                vaultId = "vault-device-a",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
                passwordWrappedDek = keyWrapping.wrapDek(dek, "master-a-123".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
                recoveryWrappedDek = keyWrapping.wrapDek(dek, "RECOVERY-A".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
            )
        )
        File(deviceAVaultDir, "database").mkdirs()
        val expectedDbBytes = byteArrayOf(10, 20, 30, 40)
        File(deviceAVaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(expectedDbBytes)
        File(deviceAVaultDir, "biometric_dek.json").writeText("device-local-only")

        val deviceASession = InMemoryVaultSessionManager(subkeyDeriver = HkdfSubkeyDeriver())
        deviceASession.openSession(dek.copyOf())
        val deviceABackupManager = VaultBackupManager(deviceAVaultDir, deviceAKeyStore)
        val createBackup = CreateEncryptedBackupUseCase(
            dispatchers, deviceASession, deviceAKeyStore, deviceABackupManager, codec
        )

        val backupOut = ByteArrayOutputStream()
        val backupResult = createBackup.execute(
            backupPassword = "backup-secret-123".toCharArray(),
            confirmBackupPassword = "backup-secret-123".toCharArray(),
            outputStream = backupOut
        )
        assertTrue(backupResult is AppResult.Success)
        assertEquals(2, (backupResult as AppResult.Success).value.fileCount)

        // Device B clean install restore
        val deviceBVaultDir = tempFolder.newFolder("deviceB")
        val deviceBKeyStore = FileVaultKeyStoreRepository(deviceBVaultDir)
        val deviceBSession = InMemoryVaultSessionManager(
            initialState = VaultSessionState.NOT_INITIALIZED,
            subkeyDeriver = HkdfSubkeyDeriver()
        )
        val deviceBPrefs = FakePreferencesRepository()
        val deviceBBackupManager = VaultBackupManager(deviceBVaultDir, deviceBKeyStore)
        val restoreUseCase = RestoreEncryptedBackupUseCase(
            dispatchers, deviceBKeyStore, deviceBSession, deviceBPrefs, deviceBBackupManager, codec
        )

        val staged = restoreUseCase.stageBackup(
            inputStream = ByteArrayInputStream(backupOut.toByteArray()),
            backupPassword = "backup-secret-123".toCharArray()
        )
        assertTrue(staged is AppResult.Success)
        val preview = (staged as AppResult.Success).value
        assertFalse(preview.willOverwriteActiveVault)
        assertFalse(deviceBKeyStore.isInitialized()) // Active vault untouched before commit

        val commit = restoreUseCase.commitRestore(preview.stagingId)
        assertTrue(commit is AppResult.Success)
        assertTrue(deviceBKeyStore.isInitialized())
        assertEquals(VaultSessionState.LOCKED, deviceBSession.sessionState.value)
        assertFalse(deviceBPrefs.state.value.biometricEnabled)
        assertFalse(File(deviceBVaultDir, "biometric_dek.json").exists())
        assertArrayEquals(
            expectedDbBytes,
            File(deviceBVaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes()
        )
    }

    @Test
    fun failedOrDiscardedRestore_leavesActiveVaultUntouched() = runTest {
        val dispatchers = TestDispatcherProvider()
        val random = SecureRandomProvider()
        val crypto = AesGcmCryptoService(random)
        val keyWrapping = KeyWrapping(random, KeyDerivation(), crypto, defaultIterations = 10_000)
        val codec = BackupArchiveCodec(random, keyWrapping, crypto)

        val vaultDir = tempFolder.newFolder("activeVault")
        val keyStore = FileVaultKeyStoreRepository(vaultDir)
        val dek = random.nextBytes(32)
        keyStore.saveEnvelopeAtomically(
            VaultKeyEnvelope(
                vaultId = "active-vault",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
                passwordWrappedDek = keyWrapping.wrapDek(dek, "active-pw-123".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
                recoveryWrappedDek = keyWrapping.wrapDek(dek, "ACTIVE-REC".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
            )
        )
        File(vaultDir, "database").mkdirs()
        val activeDbBytes = byteArrayOf(77, 88, 99)
        File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(activeDbBytes)

        val session = InMemoryVaultSessionManager(subkeyDeriver = HkdfSubkeyDeriver())
        session.openSession(dek.copyOf())
        val prefs = FakePreferencesRepository()
        val backupManager = VaultBackupManager(vaultDir, keyStore)
        val createBackup = CreateEncryptedBackupUseCase(dispatchers, session, keyStore, backupManager, codec)
        val restore = RestoreEncryptedBackupUseCase(dispatchers, keyStore, session, prefs, backupManager, codec)

        val backupOut = ByteArrayOutputStream()
        createBackup.execute("backup-pw-1234".toCharArray(), "backup-pw-1234".toCharArray(), backupOut)

        // Wrong backup password leaves active vault untouched and cleans staging
        val wrongStage = restore.stageBackup(
            inputStream = ByteArrayInputStream(backupOut.toByteArray()),
            backupPassword = "wrong-password".toCharArray()
        )
        assertTrue(wrongStage is AppResult.Failure)
        assertArrayEquals(activeDbBytes, File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes())
        assertEquals(0, File(vaultDir, "staging").listFiles()?.size ?: 0)

        // Discarding valid staging leaves active vault untouched and cleans staging
        val validStage = restore.stageBackup(
            inputStream = ByteArrayInputStream(backupOut.toByteArray()),
            backupPassword = "backup-pw-1234".toCharArray()
        )
        assertTrue(validStage is AppResult.Success)
        val preview = (validStage as AppResult.Success).value
        assertTrue(preview.willOverwriteActiveVault)
        restore.discardRestore(preview.stagingId)
        assertEquals(0, File(vaultDir, "staging").listFiles()?.size ?: 0)
        assertArrayEquals(activeDbBytes, File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes())
    }

    @Test
    fun commitStagedRestore_doesNotClearBiometricKeyWhenEnvelopeValidationFails() {
        val random = SecureRandomProvider()
        val crypto = AesGcmCryptoService(random)
        val keyWrapping = KeyWrapping(random, KeyDerivation(), crypto, defaultIterations = 10_000)

        val vaultDir = tempFolder.newFolder("vault-biometric-rollback")
        val keyStore = FileVaultKeyStoreRepository(vaultDir)
        val dek = random.nextBytes(32)
        keyStore.saveEnvelopeAtomically(
            VaultKeyEnvelope(
                vaultId = "active-vault",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
                passwordWrappedDek = keyWrapping.wrapDek(dek, "active-pw-123".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
                recoveryWrappedDek = keyWrapping.wrapDek(dek, "ACTIVE-REC".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
            )
        )
        File(vaultDir, "database").mkdirs()
        val activeDbBytes = byteArrayOf(11, 22, 33)
        File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(activeDbBytes)

        var clearedCount = 0
        val backupManager = VaultBackupManager(
            vaultDir = vaultDir,
            keyStoreRepository = keyStore,
            onClearBiometricKey = { clearedCount++ }
        )

        val (badStagingId, badDir) = backupManager.createRestoreStagingDir()
        File(badDir, "key_envelope.json").writeText("{corrupt-json")
        File(badDir, "database").mkdirs()
        File(badDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(byteArrayOf(99))

        val badCommit = backupManager.commitStagedRestore(badStagingId)
        assertTrue(badCommit is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (badCommit as AppResult.Failure).error)
        assertEquals(0, clearedCount)
        assertArrayEquals(activeDbBytes, File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes())
        assertTrue(keyStore.loadEnvelope() is AppResult.Success)

        val (goodStagingId, goodDir) = backupManager.createRestoreStagingDir()
        val stagedKeyStore = FileVaultKeyStoreRepository(goodDir)
        stagedKeyStore.saveEnvelopeAtomically(
            VaultKeyEnvelope(
                vaultId = "restored-vault",
                createdAtEpochMs = 2L,
                updatedAtEpochMs = 2L,
                passwordWrappedDek = keyWrapping.wrapDek(dek, "restored-pw-123".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
                recoveryWrappedDek = keyWrapping.wrapDek(dek, "RESTORED-REC".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
            )
        )
        val expectedRestoredDb = byteArrayOf(44, 55, 66)
        File(goodDir, "database").mkdirs()
        File(goodDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(expectedRestoredDb)

        val goodCommit = backupManager.commitStagedRestore(goodStagingId)
        assertTrue(goodCommit is AppResult.Success)
        assertEquals(1, clearedCount)
        assertArrayEquals(expectedRestoredDb, File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes())
    }

    @Test
    fun deviceKeystoreBackupAndRestore_supportsFourCharBackupPassword() = runTest {
        val dispatchers = TestDispatcherProvider()
        val random = SecureRandomProvider()
        val crypto = AesGcmCryptoService(random)
        val keyWrapping = KeyWrapping(random, KeyDerivation(), crypto, defaultIterations = 10_000)
        val codec = BackupArchiveCodec(random, keyWrapping, crypto)

        val deviceAVaultDir = tempFolder.newFolder("deviceA-nokey")
        val deviceAKeyStore = FileVaultKeyStoreRepository(deviceAVaultDir)
        val deviceADeviceStorage = FakeDeviceKeyStorage(deviceAVaultDir)
        val dek = random.nextBytes(32)
        deviceADeviceStorage.saveWrappedDek("device-a-vault", dek)
        File(deviceAVaultDir, "database").mkdirs()
        val expectedDbBytes = byteArrayOf(5, 6, 7, 8)
        File(deviceAVaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(expectedDbBytes)

        val deviceASession = InMemoryVaultSessionManager(subkeyDeriver = HkdfSubkeyDeriver())
        deviceASession.openSession(dek.copyOf())
        val deviceABackupManager = VaultBackupManager(
            vaultDir = deviceAVaultDir,
            keyStoreRepository = deviceAKeyStore,
            deviceKeyStorage = deviceADeviceStorage
        )
        val createBackup = CreateEncryptedBackupUseCase(
            dispatchers = dispatchers,
            sessionManager = deviceASession,
            keyStoreRepository = deviceAKeyStore,
            backupManager = deviceABackupManager,
            codec = codec,
            deviceKeyStorage = deviceADeviceStorage,
            keyWrapping = keyWrapping
        )

        val out = ByteArrayOutputStream()
        val backupResult = createBackup.execute("1234".toCharArray(), "1234".toCharArray(), out)
        assertTrue(backupResult is AppResult.Success)

        val deviceBVaultDir = tempFolder.newFolder("deviceB-nokey")
        val deviceBKeyStore = FileVaultKeyStoreRepository(deviceBVaultDir)
        val deviceBDeviceStorage = FakeDeviceKeyStorage(deviceBVaultDir)
        val deviceBSession = InMemoryVaultSessionManager(subkeyDeriver = HkdfSubkeyDeriver())
        val deviceBPrefs = FakePreferencesRepository()
        val deviceBBackupManager = VaultBackupManager(
            vaultDir = deviceBVaultDir,
            keyStoreRepository = deviceBKeyStore,
            deviceKeyStorage = deviceBDeviceStorage
        )
        val restoreUseCase = RestoreEncryptedBackupUseCase(
            dispatchers = dispatchers,
            keyStoreRepository = deviceBKeyStore,
            sessionManager = deviceBSession,
            preferencesRepository = deviceBPrefs,
            backupManager = deviceBBackupManager,
            codec = codec,
            deviceKeyStorage = deviceBDeviceStorage,
            keyWrapping = keyWrapping
        )

        val staged = restoreUseCase.stageBackup(ByteArrayInputStream(out.toByteArray()), "1234".toCharArray())
        assertTrue(staged is AppResult.Success)
        val commit = restoreUseCase.commitRestore((staged as AppResult.Success).value.stagingId)
        assertTrue(commit is AppResult.Success)
        assertTrue(deviceBDeviceStorage.isInitialized())
        assertArrayEquals(dek, (deviceBDeviceStorage.loadUnwrappedDek() as AppResult.Success).value.second)
        assertArrayEquals(
            expectedDbBytes,
            File(deviceBVaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes()
        )
    }
}
