package com.personalvault.app.core.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.usecase.links.ValidateTutorialUrlUseCase

/**
 * UC-14: Validates saved URLs and delegates opening to Android's Intent system.
 */
class ExternalUrlOpener(
    private val context: Context,
    private val validateUrlUseCase: ValidateTutorialUrlUseCase
) {
    fun openUrl(rawUrl: String): AppResult<Unit> {
        val validatedUrl = when (val result = validateUrlUseCase.execute(rawUrl)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> return result
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validatedUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AppResult.Success(Unit)
        } catch (_: ActivityNotFoundException) {
            AppResult.Failure(
                VaultError.InvalidInput(
                    field = "url",
                    reason = "Tidak ada browser atau aplikasi yang dapat membuka URL ini."
                )
            )
        } catch (_: Exception) {
            AppResult.Failure(
                VaultError.InvalidInput(
                    field = "url",
                    reason = "Gagal membuka URL eksternal."
                )
            )
        }
    }
}
