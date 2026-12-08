package com.personalvault.app.core.backup

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.security.AndroidDeviceKeyStorage
import com.personalvault.app.core.security.DeviceKeyStorage
import com.personalvault.app.core.security.VaultKeyStoreRepository
import java.io.File
import java.util.UUID

/**
 * Coordinates snapshot preparation and atomic staged restore with rollback on failure.
 */
class VaultBackupManager(
    private val vaultDir: File,
    private val keyStoreRepository: VaultKeyStoreRepository,
    private val databaseManager: SqlCipherVaultDatabaseManager? = null,
    private val onClearBiometricKey: () -> Unit = {},
    private val deviceKeyStorage: DeviceKeyStorage? = null
) {
    private val stagingRoot = File(vaultDir, "staging")

    fun prepareSnapshotDir(requireEnvelope: Boolean = true): AppResult<File> {
        return try {
            databaseManager?.requireOpenDatabase()?.let { db ->
                db.openHelper.writableDatabase
                    .query("PRAGMA wal_checkpoint(TRUNCATE)")
                    .use { it.moveToFirst() }
            }

            val snapshotDir = File(stagingRoot, "backup-${UUID.randomUUID()}")
            if (!snapshotDir.mkdirs()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }

            val envelopeFile = File(vaultDir, "key_envelope.json")
            val dbFile = File(vaultDir, "database/${VaultDatabase.DATABASE_FILE_NAME}")
            if (!dbFile.exists() || (requireEnvelope && !envelopeFile.exists())) {
                cleanupDir(snapshotDir)
                return AppResult.Failure(VaultError.StorageUnavailable)
            }

            if (envelopeFile.exists()) {
                envelopeFile.copyTo(File(snapshotDir, "key_envelope.json"), overwrite = true)
            }
            val targetDbFile = File(snapshotDir, "database/${VaultDatabase.DATABASE_FILE_NAME}")
            targetDbFile.parentFile?.mkdirs()
            dbFile.copyTo(targetDbFile, overwrite = true)

            val documentsDir = File(vaultDir, "documents")
            if (documentsDir.exists() && documentsDir.isDirectory) {
                val targetDocsDir = File(snapshotDir, "documents")
                documentsDir.listFiles()?.filter { it.isFile }?.forEach { docFile ->
                    targetDocsDir.mkdirs()
                    docFile.copyTo(File(targetDocsDir, docFile.name), overwrite = true)
                }
            }

            AppResult.Success(snapshotDir)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    fun createRestoreStagingDir(): Pair<String, File> {
        val stagingId = UUID.randomUUID().toString()
        val dir = File(stagingRoot, "restore-$stagingId")
        dir.mkdirs()
        return stagingId to dir
    }

    fun getRestoreStagingDir(stagingId: String): File = File(stagingRoot, "restore-$stagingId")

    fun commitStagedRestore(stagingId: String): AppResult<Unit> {
        val stagedDir = getRestoreStagingDir(stagingId)
        val stagedEnvelope = File(stagedDir, "key_envelope.json")
        val stagedDeviceDek = File(stagedDir, AndroidDeviceKeyStorage.DEVICE_DEK_FILE_NAME)
        val stagedDbDir = File(stagedDir, "database")
        val stagedDbFile = File(stagedDbDir, VaultDatabase.DATABASE_FILE_NAME)

        if (!stagedDir.exists() || (!stagedEnvelope.exists() && !stagedDeviceDek.exists()) || !stagedDbFile.exists()) {
            return AppResult.Failure(VaultError.BackupInvalid)
        }

        val rollbackDir = File(stagingRoot, "rollback-${UUID.randomUUID()}")
        if (!rollbackDir.mkdirs()) {
            return AppResult.Failure(VaultError.StorageUnavailable)
        }

        val activeEnvelope = File(vaultDir, "key_envelope.json")
        val activeDeviceDek = File(vaultDir, AndroidDeviceKeyStorage.DEVICE_DEK_FILE_NAME)
        val activeDbDir = File(vaultDir, "database")
        val activeDocsDir = File(vaultDir, "documents")

        return try {
            databaseManager?.close()

            // Move existing active vault into rollback directory.
            if (activeEnvelope.exists()) {
                activeEnvelope.copyTo(File(rollbackDir, "key_envelope.json"), overwrite = true)
                activeEnvelope.delete()
            }
            if (activeDeviceDek.exists()) {
                activeDeviceDek.copyTo(
                    File(rollbackDir, AndroidDeviceKeyStorage.DEVICE_DEK_FILE_NAME),
                    overwrite = true
                )
                activeDeviceDek.delete()
            }
            if (activeDbDir.exists()) {
                activeDbDir.copyRecursively(File(rollbackDir, "database"), overwrite = true)
                activeDbDir.deleteRecursively()
            }
            if (activeDocsDir.exists()) {
                activeDocsDir.copyRecursively(File(rollbackDir, "documents"), overwrite = true)
                activeDocsDir.deleteRecursively()
            }

            // Promote staged files into active vault directory.
            if (stagedDeviceDek.exists()) {
                stagedDeviceDek.copyTo(activeDeviceDek, overwrite = true)
            } else if (stagedEnvelope.exists()) {
                stagedEnvelope.copyTo(activeEnvelope, overwrite = true)
            }
            activeDbDir.mkdirs()
            stagedDbFile.copyTo(
                File(activeDbDir, VaultDatabase.DATABASE_FILE_NAME),
                overwrite = true
            )
            val stagedDocsDir = File(stagedDir, "documents")
            if (stagedDocsDir.exists() && stagedDocsDir.isDirectory) {
                stagedDocsDir.copyRecursively(activeDocsDir, overwrite = true)
            }

            // Validate key readability before finalizing commit.
            val keyValid = if (stagedDeviceDek.exists() && deviceKeyStorage != null) {
                when (val loaded = deviceKeyStorage.loadUnwrappedDek()) {
                    is AppResult.Success -> {
                        loaded.value.second.fill(0)
                        true
                    }
                    is AppResult.Failure -> false
                }
            } else {
                keyStoreRepository.loadEnvelope() is AppResult.Success
            }
            if (!keyValid) {
                rollbackActiveVault(rollbackDir, activeEnvelope, activeDeviceDek, activeDbDir, activeDocsDir)
                return AppResult.Failure(VaultError.BackupInvalid)
            }

            runCatching { onClearBiometricKey() }
            cleanupDir(rollbackDir)
            cleanupDir(stagedDir)
            AppResult.Success(Unit)
        } catch (_: Exception) {
            rollbackActiveVault(rollbackDir, activeEnvelope, activeDeviceDek, activeDbDir, activeDocsDir)
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    fun discardStagedRestore(stagingId: String) {
        cleanupDir(getRestoreStagingDir(stagingId))
    }

    fun cleanupDir(dir: File) {
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun rollbackActiveVault(
        rollbackDir: File,
        activeEnvelope: File,
        activeDeviceDek: File,
        activeDbDir: File,
        activeDocsDir: File
    ) {
        runCatching {
            if (activeEnvelope.exists()) activeEnvelope.delete()
            if (activeDeviceDek.exists()) activeDeviceDek.delete()
            if (activeDbDir.exists()) activeDbDir.deleteRecursively()
            if (activeDocsDir.exists()) activeDocsDir.deleteRecursively()

            val oldEnvelope = File(rollbackDir, "key_envelope.json")
            if (oldEnvelope.exists()) {
                oldEnvelope.copyTo(activeEnvelope, overwrite = true)
            }
            val oldDeviceDek = File(rollbackDir, AndroidDeviceKeyStorage.DEVICE_DEK_FILE_NAME)
            if (oldDeviceDek.exists()) {
                oldDeviceDek.copyTo(activeDeviceDek, overwrite = true)
            }
            val oldDbDir = File(rollbackDir, "database")
            if (oldDbDir.exists()) {
                oldDbDir.copyRecursively(activeDbDir, overwrite = true)
            }
            val oldDocsDir = File(rollbackDir, "documents")
            if (oldDocsDir.exists()) {
                oldDocsDir.copyRecursively(activeDocsDir, overwrite = true)
            }
            cleanupDir(rollbackDir)
        }
    }
}
