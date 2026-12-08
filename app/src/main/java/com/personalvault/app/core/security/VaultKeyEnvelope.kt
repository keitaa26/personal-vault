package com.personalvault.app.core.security

/**
 * Non-secret vault key envelope stored outside the encrypted SQLCipher database
 * so the app can unwrap the DEK before opening the database.
 */
data class VaultKeyEnvelope(
    val vaultId: String,
    val vaultFormatVersion: Int = CURRENT_VAULT_FORMAT_VERSION,
    val keyConfigVersion: Int = CURRENT_KEY_CONFIG_VERSION,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val passwordWrappedDek: WrappedKeyRecord,
    val recoveryWrappedDek: WrappedKeyRecord
) {
    companion object {
        const val CURRENT_VAULT_FORMAT_VERSION = 1
        const val CURRENT_KEY_CONFIG_VERSION = 1
    }
}
