package com.personalvault.app.core.common

/**
 * Typed domain and infrastructure errors without exposing internal secrets.
 */
sealed interface VaultError {
    data class InvalidInput(val field: String? = null, val reason: String) : VaultError
    data object VaultLocked : VaultError
    data object AuthenticationFailed : VaultError
    data class RateLimited(val remainingSeconds: Long) : VaultError
    data object StorageUnavailable : VaultError
    data object DocumentTooLarge : VaultError
    data object UnsupportedFile : VaultError
    data class DatabaseFailure(val category: String) : VaultError
    data object BackupInvalid : VaultError
    data object BackupVersionUnsupported : VaultError
    data object InsufficientStorage : VaultError
    data object OperationCancelled : VaultError
}
