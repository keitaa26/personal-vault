package com.personalvault.app.domain.usecase.backup

import com.personalvault.app.core.backup.BackupArchiveCodec
import com.personalvault.app.core.backup.BackupSummary
import com.personalvault.app.core.backup.VaultBackupManager
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.FileVaultKeyStoreRepository
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.VaultKeyEnvelope
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.usecase.vault.PasswordPolicyValidator
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/**
 * UC-11 / FL-12: Creates a versioned, Keystore-independent encrypted backup package.
 */
class CreateEncryptedBackupUseCase(
    private val dispatchers: DispatcherProvider,
    private val sessionManager: VaultSessionManager,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val backupManager: VaultBackupManager,
    private val codec: BackupArchiveCodec,
    private val deviceKeyStorage: DeviceKeyStorage? = null,
    private val keyWrapping: KeyWrapping? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun execute(
        backupPassword: CharArray,
        confirmBackupPassword: CharArray,
        outputStream: OutputStream
    ): AppResult<BackupSummary> = withContext(dispatchers.io) {
        var snapshotDir: File? = null
        var unwrappedDek: ByteArray? = null
        try {
            if (sessionManager.sessionState.value != VaultSessionState.UNLOCKED) {
                return@withContext AppResult.Failure(VaultError.VaultLocked)
            }

            PasswordPolicyValidator.validateBackupPassword(backupPassword, confirmBackupPassword)?.let {
                return@withContext AppResult.Failure(it)
            }

            val isDeviceMode = deviceKeyStorage?.isInitialized() == true && keyWrapping != null
            val vaultId: String

            if (isDeviceMode) {
                val loaded = when (val loadResult = deviceKeyStorage!!.loadUnwrappedDek()) {
                    is AppResult.Success -> loadResult.value
                    is AppResult.Failure -> return@withContext loadResult
                }
                vaultId = loaded.first
                unwrappedDek = loaded.second

                val snapshotResult = backupManager.prepareSnapshotDir(requireEnvelope = false)
                snapshotDir = when (snapshotResult) {
                    is AppResult.Success -> snapshotResult.value
                    is AppResult.Failure -> return@withContext snapshotResult
                }

                val now = clockMs()
                val portableEnvelope = VaultKeyEnvelope(
                    vaultId = vaultId,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    passwordWrappedDek = keyWrapping!!.wrapDek(
                        dek = unwrappedDek,
                        secret = backupPassword,
                        domainAad = KeyWrapping.AAD_PASSWORD_WRAP
                    ),
                    recoveryWrappedDek = keyWrapping.wrapDek(
                        dek = unwrappedDek,
                        secret = backupPassword,
                        domainAad = KeyWrapping.AAD_RECOVERY_WRAP
                    )
                )
                val saveEnvResult = FileVaultKeyStoreRepository(snapshotDir).saveEnvelopeAtomically(portableEnvelope)
                if (saveEnvResult is AppResult.Failure) {
                    return@withContext saveEnvResult
                }
            } else {
                val envelope = when (val envResult = keyStoreRepository.loadEnvelope()) {
                    is AppResult.Success -> envResult.value
                    is AppResult.Failure -> return@withContext envResult
                }
                vaultId = envelope.vaultId

                val snapshotResult = backupManager.prepareSnapshotDir(requireEnvelope = true)
                snapshotDir = when (snapshotResult) {
                    is AppResult.Success -> snapshotResult.value
                    is AppResult.Failure -> return@withContext snapshotResult
                }
            }

            withContext(dispatchers.default) {
                codec.encodeBackup(
                    sourceDir = snapshotDir,
                    vaultId = vaultId,
                    schemaVersion = VaultDatabase.SCHEMA_VERSION,
                    backupPassword = backupPassword,
                    outputStream = outputStream
                )
            }
        } finally {
            unwrappedDek?.fill(0)
            backupPassword.fill('\u0000')
            confirmBackupPassword.fill('\u0000')
            snapshotDir?.let { backupManager.cleanupDir(it) }
        }
    }
}
