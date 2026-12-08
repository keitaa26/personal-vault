package com.personalvault.app.domain.usecase.vault

import com.personalvault.app.core.common.VaultError

/**
 * Validates master password length and confirmation without trimming or mutating characters.
 */
object PasswordPolicyValidator {
    const val MIN_PASSWORD_LENGTH = 10
    const val MIN_BACKUP_PASSWORD_LENGTH = 4

    fun validateNewPassword(
        password: CharArray,
        confirmPassword: CharArray
    ): VaultError.InvalidInput? = validateWithMinLength(
        password = password,
        confirmPassword = confirmPassword,
        minLength = MIN_PASSWORD_LENGTH,
        subject = "Master password"
    )

    fun validateBackupPassword(
        password: CharArray,
        confirmPassword: CharArray
    ): VaultError.InvalidInput? = validateWithMinLength(
        password = password,
        confirmPassword = confirmPassword,
        minLength = MIN_BACKUP_PASSWORD_LENGTH,
        subject = "Password backup"
    )

    private fun validateWithMinLength(
        password: CharArray,
        confirmPassword: CharArray,
        minLength: Int,
        subject: String
    ): VaultError.InvalidInput? {
        if (password.size < minLength) {
            return VaultError.InvalidInput(
                field = "password",
                reason = "$subject minimal $minLength karakter."
            )
        }
        if (password.all { it.isWhitespace() }) {
            return VaultError.InvalidInput(
                field = "password",
                reason = "$subject tidak boleh hanya berisi spasi."
            )
        }
        if (!password.contentEquals(confirmPassword)) {
            return VaultError.InvalidInput(
                field = "confirmPassword",
                reason = "Konfirmasi password tidak cocok."
            )
        }
        return null
    }
}
