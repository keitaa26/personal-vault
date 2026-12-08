package com.personalvault.app.core.security

import java.security.SecureRandom

/**
 * Cryptographically strong random generator for salts, nonces, DEKs, and recovery keys.
 */
class SecureRandomProvider(
    private val secureRandom: SecureRandom = SecureRandom()
) {
    fun nextBytes(size: Int): ByteArray {
        require(size > 0) { "Random byte count must be positive." }
        return ByteArray(size).also { secureRandom.nextBytes(it) }
    }

    /**
     * Generates a 160-bit (20-byte) recovery key formatted as 8 Base32 groups of 4 characters.
     */
    fun generateRecoveryKey(): String {
        val raw = nextBytes(RECOVERY_KEY_BYTES)
        return try {
            val encoded = encodeBase32(raw)
            encoded.chunked(4).joinToString("-")
        } finally {
            raw.fill(0)
        }
    }

    /**
     * Normalizes user-entered recovery keys by stripping separators/whitespace and uppercasing.
     */
    fun normalizeRecoveryKey(input: String): CharArray {
        val normalized = buildString(input.length) {
            for (ch in input) {
                if (!ch.isWhitespace() && ch != '-') {
                    append(ch.uppercaseChar())
                }
            }
        }
        return normalized.toCharArray()
    }

    private fun encodeBase32(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer shr (bitsLeft - 5)) and 0x1F
                out.append(BASE32_ALPHABET[index])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            out.append(BASE32_ALPHABET[index])
        }
        return out.toString()
    }

    companion object {
        const val RECOVERY_KEY_BYTES = 20
        private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    }
}
