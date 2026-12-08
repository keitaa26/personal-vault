package com.personalvault.app.domain.usecase.links

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import java.net.URI

/**
 * Validates tutorial URLs strictly (https/http with valid host; rejects unsafe schemes).
 */
class ValidateTutorialUrlUseCase {
    fun execute(rawUrl: String): AppResult<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Failure(
                VaultError.InvalidInput(field = "url", reason = "URL wajib diisi.")
            )
        }
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            if ((scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()) {
                AppResult.Success(trimmed)
            } else {
                AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "url",
                        reason = "URL harus menggunakan skema https:// atau http:// yang valid."
                    )
                )
            }
        } catch (_: Exception) {
            AppResult.Failure(
                VaultError.InvalidInput(field = "url", reason = "Format URL tidak valid.")
            )
        }
    }
}
