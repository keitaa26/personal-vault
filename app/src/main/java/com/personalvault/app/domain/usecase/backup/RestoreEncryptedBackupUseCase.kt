package com.personalvault.app.domain.usecase.backup

import com.personalvault.app.core.backup.BackupArchiveCodec
import com.personalvault.app.core.backup.StagedRestorePreview
import com.personalvault.app.core.backup.VaultBackupManager
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.AndroidDeviceKeyStorage
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.FileVaultKeyStoreRepository
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * UC-12 / FL-13: Stages, verifies, and atomically commits an encrypted backup restore.
 */
class RestoreEncryptedBackupUseCase(
    private val dispatchers: DispatcherProvider,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val sessionManager: VaultSessionManager,
    private val preferencesRepository: PreferencesRepository,
    private val backupManager: VaultBackupManager,
    private val codec: BackupArchiveCodec,
    private val deviceKeyStorage: DeviceKeyStorage? = null,
    private val keyWrapping: KeyWrapping? = null
) {
    suspend fun stageBackup(
        inputStream: InputStream,
        backupPassword: CharArray
    ): AppResult<StagedRestorePreview> = withContext(dispatchers.io) {
        val (stagingId, stagingDir) = backupManager.createRestoreStagingDir()
        var passwordCopy: CharArray? = null
        var unwrappedDek: ByteArray? = null
        try {
            if (backupPassword.isEmpty()) {
                backupManager.cleanupDir(stagingDir)
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "backupPassword",
                        reason = "Password backup wajib diisi."
                    )
                )
            }

            if (deviceKeyStorage != null && keyWrapping != null) {
                passwordCopy = backupPassword.copyOf()
            }

            val result = withContext(dispatchers.default) {
                codec.decodeAndVerifyBackup(
                    inputStream = inputStream,
                    backupPassword = backupPassword,
                    destinationStagingDir = stagingDir
                )
            }
            when (result) {
                is AppResult.Success -> {
                    val pw = passwordCopy
                    if (deviceKeyStorage != null && keyWrapping != null && pw != null) {
                        val envResult = FileVaultKeyStoreRepository(stagingDir).loadEnvelope()
                        if (envResult is AppResult.Success) {
                            val unwrapResult = keyWrapping.unwrapDek(
                                record = envResult.value.passwordWrappedDek,
                                secret = pw,
                                domainAad = KeyWrapping.AAD_PASSWORD_WRAP
                            )
                            if (unwrapResult is AppResult.Success) {
                                unwrappedDek = unwrapResult.value
                                val saveResult = deviceKeyStorage.saveWrappedDekToFile(
                                    targetFile = File(stagingDir, AndroidDeviceKeyStorage.DEVICE_DEK_FILE_NAME),
                                    vaultId = envResult.value.vaultId,
                                    dek = unwrapResult.value
                                )
                                if (saveResult is AppResult.Failure) {
                                    backupManager.cleanupDir(stagingDir)
                                    return@withContext saveResult
                                }
                            }
                        }
                    }
                    AppResult.Success(
                        StagedRestorePreview(
                            stagingId = stagingId,
                            summary = result.value,
                            willOverwriteActiveVault = (deviceKeyStorage?.isInitialized() == true) ||
                                keyStoreRepository.isInitialized()
                        )
                    )
                }
                is AppResult.Failure -> {
                    backupManager.cleanupDir(stagingDir)
                    result
                }
            }
        } finally {
            unwrappedDek?.fill(0)
            passwordCopy?.fill('\u0000')
            backupPassword.fill('\u0000')
        }
    }

    suspend fun commitRestore(stagingId: String): AppResult<Unit> = withContext(dispatchers.io) {
        val commitResult = backupManager.commitStagedRestore(stagingId)
        if (commitResult is AppResult.Success) {
            preferencesRepository.setBiometricEnabled(false)
            sessionManager.markInitializedLocked()
        }
        commitResult
    }

    suspend fun discardRestore(stagingId: String) = withContext(dispatchers.io) {
        backupManager.discardStagedRestore(stagingId)
    }
}
