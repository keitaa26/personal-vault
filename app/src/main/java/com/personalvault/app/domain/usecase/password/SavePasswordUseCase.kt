package com.personalvault.app.domain.usecase.password

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.PasswordEntrySummary
import com.personalvault.app.domain.repository.PasswordRepository
import java.net.URI

/**
 * Validates and persists a Password Vault entry through the repository.
 */
class SavePasswordUseCase(
    private val passwordRepository: PasswordRepository
) {
    suspend fun execute(
        entryId: String?,
        categoryId: String?,
        serviceName: String,
        username: String?,
        password: CharArray,
        loginUrl: String?,
        notes: String?
    ): AppResult<PasswordEntrySummary> {
        return try {
            val trimmedService = serviceName.trim()
            if (trimmedService.isEmpty()) {
                return AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "serviceName",
                        reason = "Nama layanan wajib diisi."
                    )
                )
            }
            if (password.isEmpty()) {
                return AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "password",
                        reason = "Password wajib diisi."
                    )
                )
            }

            val normalizedUrl = loginUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (normalizedUrl != null && !isValidHttpUrl(normalizedUrl)) {
                return AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "loginUrl",
                        reason = "URL login harus menggunakan skema https:// atau http:// yang valid."
                    )
                )
            }

            passwordRepository.saveEntry(
                entryId = entryId,
                categoryId = categoryId?.takeIf { it.isNotBlank() },
                serviceName = trimmedService,
                username = username?.trim()?.takeIf { it.isNotEmpty() },
                password = password,
                loginUrl = normalizedUrl,
                notes = notes?.takeIf { it.isNotBlank() }
            )
        } finally {
            password.fill('\u0000')
        }
    }

    private fun isValidHttpUrl(rawUrl: String): Boolean {
        return try {
            val uri = URI(rawUrl)
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}
