package com.personalvault.app.domain.usecase.password

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.domain.model.PasswordGeneratorConfig

/**
 * Generates high-entropy random passwords locally using SecureRandom.
 */
class GeneratePasswordUseCase(
    private val randomProvider: SecureRandomProvider
) {
    fun execute(config: PasswordGeneratorConfig = PasswordGeneratorConfig()): AppResult<CharArray> {
        if (config.length !in PasswordGeneratorConfig.MIN_LENGTH..PasswordGeneratorConfig.MAX_LENGTH) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "length",
                    reason = "Panjang password harus antara ${PasswordGeneratorConfig.MIN_LENGTH} dan ${PasswordGeneratorConfig.MAX_LENGTH} karakter."
                )
            )
        }

        val pools = buildList {
            if (config.includeUppercase) add(UPPERCASE)
            if (config.includeLowercase) add(LOWERCASE)
            if (config.includeDigits) add(DIGITS)
            if (config.includeSymbols) add(SYMBOLS)
        }

        if (pools.isEmpty()) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "characterClasses",
                    reason = "Pilih minimal satu jenis karakter."
                )
            )
        }

        val combinedPool = pools.joinToString("")
        val chars = CharArray(config.length)

        // Guarantee at least one character from each selected character class.
        var index = 0
        for (pool in pools) {
            if (index < config.length) {
                chars[index++] = pickRandomChar(pool)
            }
        }
        while (index < config.length) {
            chars[index++] = pickRandomChar(combinedPool)
        }

        // Fisher-Yates shuffle using unbiased CSPRNG indices.
        for (i in chars.lastIndex downTo 1) {
            val j = nextIntBound(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        return AppResult.Success(chars)
    }

    private fun pickRandomChar(pool: String): Char = pool[nextIntBound(pool.length)]

    private fun nextIntBound(bound: Int): Int {
        require(bound > 0)
        // Rejection sampling to avoid modulo bias on 31-bit random integers.
        val limit = Int.MAX_VALUE - (Int.MAX_VALUE % bound)
        while (true) {
            val bytes = randomProvider.nextBytes(4)
            val value = ((bytes[0].toInt() and 0x7F) shl 24) or
                ((bytes[1].toInt() and 0xFF) shl 16) or
                ((bytes[2].toInt() and 0xFF) shl 8) or
                (bytes[3].toInt() and 0xFF)
            if (value < limit) {
                return value % bound
            }
        }
    }

    companion object {
        private const val UPPERCASE = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        private const val LOWERCASE = "abcdefghijkmnopqrstuvwxyz"
        private const val DIGITS = "23456789"
        private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}:;,.?"
    }
}
