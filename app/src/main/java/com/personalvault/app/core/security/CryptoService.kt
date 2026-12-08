package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated ciphertext bundle with unique nonce and format version.
 */
data class EncryptedPayload(
    val ciphertext: ByteArray,
    val nonce: ByteArray,
    val cryptoVersion: Int = CURRENT_CRYPTO_VERSION
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedPayload) return false
        return cryptoVersion == other.cryptoVersion &&
            ciphertext.contentEquals(other.ciphertext) &&
            nonce.contentEquals(other.nonce)
    }

    override fun hashCode(): Int {
        var result = ciphertext.contentHashCode()
        result = 31 * result + nonce.contentHashCode()
        result = 31 * result + cryptoVersion
        return result
    }

    companion object {
        const val CURRENT_CRYPTO_VERSION = 1
    }
}

/**
 * Authenticated encryption service contract.
 */
interface CryptoService {
    fun encrypt(
        key: ByteArray,
        plaintext: ByteArray,
        associatedData: ByteArray? = null
    ): EncryptedPayload

    fun decrypt(
        key: ByteArray,
        payload: EncryptedPayload,
        associatedData: ByteArray? = null
    ): AppResult<ByteArray>
}

/**
 * AES-256-GCM authenticated encryption with fresh 96-bit CSPRNG nonces.
 */
class AesGcmCryptoService(
    private val randomProvider: SecureRandomProvider
) : CryptoService {

    override fun encrypt(
        key: ByteArray,
        plaintext: ByteArray,
        associatedData: ByteArray?
    ): EncryptedPayload {
        require(key.size == KEY_SIZE_BYTES) { "Encryption key must be 256 bits." }
        val nonce = randomProvider.nextBytes(GCM_NONCE_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(key, KEY_ALGORITHM)
        val gcmSpec = GCMParameterSpec(GCM_TAG_BITS, nonce)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(
            ciphertext = ciphertext,
            nonce = nonce,
            cryptoVersion = EncryptedPayload.CURRENT_CRYPTO_VERSION
        )
    }

    override fun decrypt(
        key: ByteArray,
        payload: EncryptedPayload,
        associatedData: ByteArray?
    ): AppResult<ByteArray> {
        if (key.size != KEY_SIZE_BYTES ||
            payload.nonce.size != GCM_NONCE_BYTES ||
            payload.cryptoVersion != EncryptedPayload.CURRENT_CRYPTO_VERSION ||
            payload.ciphertext.size < GCM_TAG_BYTES
        ) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }

        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val keySpec = SecretKeySpec(key, KEY_ALGORITHM)
            val gcmSpec = GCMParameterSpec(GCM_TAG_BITS, payload.nonce)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)
            if (associatedData != null && associatedData.isNotEmpty()) {
                cipher.updateAAD(associatedData)
            }
            AppResult.Success(cipher.doFinal(payload.ciphertext))
        } catch (_: AEADBadTagException) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        }
    }

    companion object {
        private const val KEY_ALGORITHM = "AES"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BYTES = 32
        const val GCM_NONCE_BYTES = 12
        const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    }
}
