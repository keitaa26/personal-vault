package com.personalvault.app.core.backup

/**
 * Non-secret metadata summarizing an encrypted backup package.
 */
data class BackupSummary(
    val formatVersion: Int,
    val vaultId: String,
    val schemaVersion: Int,
    val createdAtEpochMs: Long,
    val fileCount: Int,
    val documentCount: Int,
    val totalPayloadBytes: Long
)

/**
 * Result of staging and verifying a backup archive before committing over the active vault.
 */
data class StagedRestorePreview(
    val stagingId: String,
    val summary: BackupSummary,
    val willOverwriteActiveVault: Boolean
)
