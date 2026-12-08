package com.personalvault.app.core.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Protects an optional device-local copy of the Vault DEK with an Android Keystore key
 * gated by strong biometric authentication. Never included in cross-device backups.
 */
class BiometricKeyManager(
    private val vaultDir: File
) {
    private val wrappedFile: File
        get() = File(vaultDir, BIOMETRIC_DEK_FILE_NAME)

    fun hasEnrolledBiometricKey(): Boolean =
        wrappedFile.exists() && loadSecretKey() != null

    fun createEncryptCipher(): AppResult<Cipher> {
        return try {
            val key = generateFreshKeystoreKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            AppResult.Success(cipher)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        }
    }

    fun createDecryptCipher(): AppResult<Cipher> {
        return try {
            val key = loadSecretKey() ?: return AppResult.Failure(VaultError.AuthenticationFailed)
            val payload = readWrappedPayload() ?: return AppResult.Failure(VaultError.AuthenticationFailed)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, payload.second))
            AppResult.Success(cipher)
        } catch (_: KeyPermanentlyInvalidatedException) {
            clearBiometricEnrollment()
            AppResult.Failure(VaultError.AuthenticationFailed)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        }
    }

    fun saveWrappedDek(dek: ByteArray, authenticatedCipher: Cipher): AppResult<Unit> {
        return try {
            if (!vaultDir.exists() && !vaultDir.mkdirs()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
            val ciphertext = authenticatedCipher.doFinal(dek)
            val iv = authenticatedCipher.iv
            val encoder = Base64.getEncoder()
            val json = JSONObject().apply {
                put("version", 1)
                put("ciphertext_base64", encoder.encodeToString(ciphertext))
                put("iv_base64", encoder.encodeToString(iv))
            }
            wrappedFile.writeText(json.toString(), Charsets.UTF_8)
            AppResult.Success(Unit)
        } catch (_: Exception) {
            clearBiometricEnrollment()
            AppResult.Failure(VaultError.AuthenticationFailed)
        }
    }

    fun unwrapDek(authenticatedCipher: Cipher): AppResult<ByteArray> {
        return try {
            val payload = readWrappedPayload() ?: return AppResult.Failure(VaultError.AuthenticationFailed)
            val dek = authenticatedCipher.doFinal(payload.first)
            if (dek.size != AesGcmCryptoService.KEY_SIZE_BYTES) {
                dek.fill(0)
                return AppResult.Failure(VaultError.AuthenticationFailed)
            }
            AppResult.Success(dek)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        }
    }

    fun clearBiometricEnrollment() {
        runCatching {
            if (wrappedFile.exists()) {
                wrappedFile.delete()
            }
        }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun readWrappedPayload(): Pair<ByteArray, ByteArray>? {
        if (!wrappedFile.exists()) return null
        return runCatching {
            val json = JSONObject(wrappedFile.readText(Charsets.UTF_8))
            val decoder = Base64.getDecoder()
            val ciphertext = decoder.decode(json.getString("ciphertext_base64"))
            val iv = decoder.decode(json.getString("iv_base64"))
            ciphertext to iv
        }.getOrNull()
    }

    private fun loadSecretKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        }.getOrNull()
    }

    private fun generateFreshKeystoreKey(): SecretKey {
        clearBiometricEnrollment()
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "personal_vault_biometric_wrap_v1"
        private const val BIOMETRIC_DEK_FILE_NAME = "biometric_dek.json"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
