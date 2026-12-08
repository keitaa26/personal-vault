package com.personalvault.app.core.security

import java.text.Normalizer
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Versioned key-derivation metadata stored alongside wrapped keys (non-secret).
 */
data class KdfParams(
    val kdfId: String = DEFAULT_KDF_ID,
    val version: Int = CURRENT_VERSION,
    val iterations: Int = KeyDerivation.DEFAULT_ITERATIONS,
    val saltBase64: String,
    val keyLengthBits: Int = DEFAULT_KEY_LENGTH_BITS
) {
    fun decodeSalt(): ByteArray = Base64.getDecoder().decode(saltBase64)

    companion object {
        const val DEFAULT_KDF_ID = "PBKDF2-HMAC-SHA256"
        const val CURRENT_VERSION = 1
        const val DEFAULT_KEY_LENGTH_BITS = 256
    }
}

/**
 * Password-based key derivation using PBKDF2-HMAC-SHA-256 with NFC Unicode normalization.
 */
class KeyDerivation {

    fun deriveKey(
        secret: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int = KdfParams.DEFAULT_KEY_LENGTH_BITS
    ): ByteArray {
        require(secret.isNotEmpty()) { "Secret must not be empty." }
        require(salt.size >= SALT_SIZE_BYTES) { "Salt must be at least $SALT_SIZE_BYTES bytes." }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Iterations out of supported range ($MIN_ITERATIONS..$MAX_ITERATIONS)."
        }
        require(keyLengthBits == 256) { "Key length must be 256 bits." }

        val normalizedChars = normalizeNfc(secret)
        val spec = PBEKeySpec(normalizedChars, salt, iterations, keyLengthBits)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            normalizedChars.fill('\u0000')
        }
    }

    private fun normalizeNfc(input: CharArray): CharArray {
        val raw = String(input)
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFC)
        return normalized.toCharArray()
    }

    companion object {
        const val ALGORITHM = "PBKDF2WithHmacSHA256"
        const val DEFAULT_ITERATIONS = 310_000
        const val MIN_ITERATIONS = 10_000
        const val MAX_ITERATIONS = 2_000_000
        const val SALT_SIZE_BYTES = 16
    }
}

/**
 * RFC 5869 HKDF-SHA-256 subkey derivation so the raw Vault DEK is never reused across domains.
 */
class HkdfSubkeyDeriver {

    fun deriveDatabaseKey(dek: ByteArray): ByteArray =
        deriveSubkey(dek, INFO_DB_KEY)

    fun deriveFieldKey(dek: ByteArray): ByteArray =
        deriveSubkey(dek, INFO_FIELD_KEY)

    fun deriveDocumentKey(dek: ByteArray): ByteArray =
        deriveSubkey(dek, INFO_DOCUMENT_KEY)

    fun deriveSubkey(ikm: ByteArray, info: ByteArray, lengthBytes: Int = 32): ByteArray {
        require(ikm.size == 32) { "Vault DEK must be 32 bytes." }
        require(lengthBytes in 16..64) { "Unsupported subkey length." }

        val zeroSalt = ByteArray(HASH_LEN)
        val prk = hmacSha256(key = zeroSalt, data = ikm)
        return try {
            expand(prk = prk, info = info, lengthBytes = lengthBytes)
        } finally {
            prk.fill(0)
        }
    }

    private fun expand(prk: ByteArray, info: ByteArray, lengthBytes: Int): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(prk, HMAC_ALGORITHM))

        val output = ByteArray(lengthBytes)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        try {
            while (offset < lengthBytes) {
                mac.reset()
                if (t.isNotEmpty()) {
                    mac.update(t)
                }
                mac.update(info)
                mac.update(counter.toByte())
                val nextT = mac.doFinal()
                t.fill(0)
                t = nextT

                val toCopy = minOf(t.size, lengthBytes - offset)
                System.arraycopy(t, 0, output, offset, toCopy)
                offset += toCopy
                counter++
            }
            return output
        } finally {
            t.fill(0)
        }
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(key, HMAC_ALGORITHM))
        return mac.doFinal(data)
    }

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val HASH_LEN = 32
        private val INFO_DB_KEY = "personal-vault/v1/db-key".toByteArray(Charsets.UTF_8)
        private val INFO_FIELD_KEY = "personal-vault/v1/field-key".toByteArray(Charsets.UTF_8)
        private val INFO_DOCUMENT_KEY = "personal-vault/v1/document-key".toByteArray(Charsets.UTF_8)
    }
}
