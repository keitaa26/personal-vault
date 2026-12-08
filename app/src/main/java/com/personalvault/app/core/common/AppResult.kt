package com.personalvault.app.core.common

/**
 * Explicit outcome wrapper for domain and data operations.
 */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: VaultError) : AppResult<Nothing>
}
