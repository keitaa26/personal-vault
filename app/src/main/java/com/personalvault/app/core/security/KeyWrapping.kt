package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import java.util.Base64

/**
 * Serialized wrapped Vault DEK with its non-secret KDF and nonce metadata.
 */
data class WrappedKeyRecord(
    val wrappedKeyBase64: String,
    val nonceBase64: String,
    val kdfParams: KdfParams,
    val cryptoVersion: Int = EncryptedPayload.CURRENT_CRYPTO_VERSION
)

/**
 * Wraps and unwraps the Vault DEK using derived wrapping keys and domain-separated AAD.
 */
class KeyWrapping(
    private val randomProvider: SecureRandomProvider,
    private val keyDerivation: KeyDerivation,
    private val cryptoService: CryptoService,
    private val defaultIterations: Int = KeyDerivation.DEFAULT_ITERATIONS
) {

    fun wrapDek(
        dek: ByteArray,
        secret: CharArray,
        domainAad: ByteArray
    ): WrappedKeyRecord {
        require(dek.size == AesGcmCryptoService.KEY_SIZE_BYTES) { "DEK must be 256 bits." }
        val salt = randomProvider.nextBytes(KeyDerivation.SALT_SIZE_BYTES)
        val wrappingKey = keyDerivation.deriveKey(
            secret = secret,
            salt = salt,
            iterations = defaultIterations
        )
        return try {
            val payload = cryptoService.encrypt(
                key = wrappingKey,
                plaintext = dek,
                associatedData = domainAad
            )
            val encoder = Base64.getEncoder()
            WrappedKeyRecord(
                wrappedKeyBase64 = encoder.encodeToString(payload.ciphertext),
                nonceBase64 = encoder.encodeToString(payload.nonce),
                kdfParams = KdfParams(
                    iterations = defaultIterations,
                    saltBase64 = encoder.encodeToString(salt)
                ),
                cryptoVersion = payload.cryptoVersion
            )
        } finally {
            wrappingKey.fill(0)
        }
    }

    fun unwrapDek(
        record: WrappedKeyRecord,
        secret: CharArray,
        domainAad: ByteArray
    ): AppResult<ByteArray> {
        if (secret.isEmpty() || record.kdfParams.kdfId != KdfParams.DEFAULT_KDF_ID) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }
        val salt = try {
            record.kdfParams.decodeSalt()
        } catch (_: IllegalArgumentException) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }
        val decoder = Base64.getDecoder()
        val ciphertext = try {
            decoder.decode(record.wrappedKeyBase64)
        } catch (_: IllegalArgumentException) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }
        val nonce = try {
            decoder.decode(record.nonceBase64)
        } catch (_: IllegalArgumentException) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }

        val wrappingKey = try {
            keyDerivation.deriveKey(
                secret = secret,
                salt = salt,
                iterations = record.kdfParams.iterations,
                keyLengthBits = record.kdfParams.keyLengthBits
            )
        } catch (_: IllegalArgumentException) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }

        return try {
            val result = cryptoService.decrypt(
                key = wrappingKey,
                payload = EncryptedPayload(
                    ciphertext = ciphertext,
                    nonce = nonce,
                    cryptoVersion = record.cryptoVersion
                ),
                associatedData = domainAad
            )
            if (result is AppResult.Success && result.value.size != AesGcmCryptoService.KEY_SIZE_BYTES) {
                result.value.fill(0)
                AppResult.Failure(VaultError.AuthenticationFailed)
            } else {
                result
            }
        } finally {
            wrappingKey.fill(0)
        }
    }

    companion object {
        val AAD_PASSWORD_WRAP: ByteArray = "vault-dek-password-v1".toByteArray(Charsets.UTF_8)
        val AAD_RECOVERY_WRAP: ByteArray = "vault-dek-recovery-v1".toByteArray(Charsets.UTF_8)
    }
}
