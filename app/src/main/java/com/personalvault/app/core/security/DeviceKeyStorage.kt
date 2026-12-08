package com.personalvault.app.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persistence contract for the device-bound wrapped Vault DEK (`device_dek.json`).
 */
interface DeviceKeyStorage {
    fun isInitialized(): Boolean
    fun getVaultId(): String?
    fun saveWrappedDek(vaultId: String, dek: ByteArray): AppResult<Unit>
    fun saveWrappedDekToFile(targetFile: File, vaultId: String, dek: ByteArray): AppResult<Unit>
    fun loadUnwrappedDek(): AppResult<Pair<String, ByteArray>>
    fun clear(): AppResult<Unit>
}

/**
 * Wraps the Vault DEK using an app-private Android Keystore AES-256-GCM key (`setUserAuthenticationRequired(false)`)
 * so local SQLCipher encryption works seamlessly both with and without phone screen lock.
 */
class AndroidDeviceKeyStorage(
    private val vaultDir: File
) : DeviceKeyStorage {

    private val deviceDekFile: File
        get() = File(vaultDir, DEVICE_DEK_FILE_NAME)

    override fun isInitialized(): Boolean =
        deviceDekFile.exists() && deviceDekFile.length() > 0L

    override fun getVaultId(): String? {
        if (!isInitialized()) return null
        return runCatching {
            val json = JSONObject(deviceDekFile.readText(Charsets.UTF_8))
            json.optString("vault_id").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    override fun saveWrappedDek(vaultId: String, dek: ByteArray): AppResult<Unit> =
        saveWrappedDekToFile(deviceDekFile, vaultId, dek)

    override fun saveWrappedDekToFile(targetFile: File, vaultId: String, dek: ByteArray): AppResult<Unit> {
        if (vaultId.isBlank() || dek.size != AesGcmCryptoService.KEY_SIZE_BYTES) {
            return AppResult.Failure(VaultError.InvalidInput(reason = "Kunci perangkat tidak valid."))
        }
        return try {
            val parent = targetFile.parentFile
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val ciphertext = cipher.doFinal(dek)
            val iv = cipher.iv
            val encoder = Base64.getEncoder()
            val json = JSONObject().apply {
                put("version", CURRENT_VERSION)
                put("vault_id", vaultId)
                put("ciphertext_base64", encoder.encodeToString(ciphertext))
                put("iv_base64", encoder.encodeToString(iv))
            }
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            tempFile.writeText(json.toString(2), Charsets.UTF_8)
            moveAtomically(tempFile, targetFile)
            AppResult.Success(Unit)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    override fun loadUnwrappedDek(): AppResult<Pair<String, ByteArray>> {
        if (!isInitialized()) {
            return AppResult.Failure(VaultError.StorageUnavailable)
        }
        return try {
            val json = JSONObject(deviceDekFile.readText(Charsets.UTF_8))
            val vaultId = json.getString("vault_id")
            if (vaultId.isBlank()) {
                return AppResult.Failure(VaultError.AuthenticationFailed)
            }
            val decoder = Base64.getDecoder()
            val ciphertext = decoder.decode(json.getString("ciphertext_base64"))
            val iv = decoder.decode(json.getString("iv_base64"))
            val key = loadSecretKey() ?: return AppResult.Failure(VaultError.AuthenticationFailed)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val dek = cipher.doFinal(ciphertext)
            if (dek.size != AesGcmCryptoService.KEY_SIZE_BYTES) {
                dek.fill(0)
                return AppResult.Failure(VaultError.AuthenticationFailed)
            }
            AppResult.Success(vaultId to dek)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        }
    }

    override fun clear(): AppResult<Unit> {
        return try {
            val tempFile = File(vaultDir, "$DEVICE_DEK_FILE_NAME.tmp")
            if (tempFile.exists()) tempFile.delete()
            if (deviceDekFile.exists() && !deviceDekFile.delete()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
            AppResult.Success(Unit)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        loadSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun loadSecretKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    }.getOrNull()

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    companion object {
        const val DEVICE_DEK_FILE_NAME = "device_dek.json"
        private const val CURRENT_VERSION = 1
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "personal_vault_device_dek_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
