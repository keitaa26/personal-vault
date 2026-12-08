package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Persistence contract for the non-secret wrapped-key envelope.
 */
interface VaultKeyStoreRepository {
    fun isInitialized(): Boolean
    fun loadEnvelope(): AppResult<VaultKeyEnvelope>
    fun saveEnvelopeAtomically(envelope: VaultKeyEnvelope): AppResult<Unit>
    fun deleteEnvelope(): AppResult<Unit>
}

/**
 * Stores `key_envelope.json` inside app-private storage using atomic temp-file replacement.
 */
class FileVaultKeyStoreRepository(
    private val vaultDir: File
) : VaultKeyStoreRepository {

    private val envelopeFile: File
        get() = File(vaultDir, ENVELOPE_FILE_NAME)

    override fun isInitialized(): Boolean =
        envelopeFile.exists() && envelopeFile.length() > 0L

    override fun loadEnvelope(): AppResult<VaultKeyEnvelope> {
        if (!isInitialized()) {
            return AppResult.Failure(VaultError.StorageUnavailable)
        }
        return try {
            val raw = envelopeFile.readText(Charsets.UTF_8)
            val json = JSONObject(raw)
            val envelope = VaultKeyEnvelope(
                vaultId = json.getString("vault_id"),
                vaultFormatVersion = json.getInt("vault_format_version"),
                keyConfigVersion = json.getInt("key_config_version"),
                createdAtEpochMs = json.getLong("created_at_epoch_ms"),
                updatedAtEpochMs = json.getLong("updated_at_epoch_ms"),
                passwordWrappedDek = readWrappedRecord(json.getJSONObject("password_wrapped_dek")),
                recoveryWrappedDek = readWrappedRecord(json.getJSONObject("recovery_wrapped_dek"))
            )
            AppResult.Success(envelope)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    override fun saveEnvelopeAtomically(envelope: VaultKeyEnvelope): AppResult<Unit> {
        return try {
            if (!vaultDir.exists() && !vaultDir.mkdirs()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
            val json = JSONObject().apply {
                put("vault_id", envelope.vaultId)
                put("vault_format_version", envelope.vaultFormatVersion)
                put("key_config_version", envelope.keyConfigVersion)
                put("created_at_epoch_ms", envelope.createdAtEpochMs)
                put("updated_at_epoch_ms", envelope.updatedAtEpochMs)
                put("password_wrapped_dek", writeWrappedRecord(envelope.passwordWrappedDek))
                put("recovery_wrapped_dek", writeWrappedRecord(envelope.recoveryWrappedDek))
            }

            val tempFile = File(vaultDir, "$ENVELOPE_FILE_NAME.tmp")
            tempFile.writeText(json.toString(2), Charsets.UTF_8)
            try {
                Files.move(
                    tempFile.toPath(),
                    envelopeFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Exception) {
                Files.move(
                    tempFile.toPath(),
                    envelopeFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            AppResult.Success(Unit)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    override fun deleteEnvelope(): AppResult<Unit> {
        return try {
            val tempFile = File(vaultDir, "$ENVELOPE_FILE_NAME.tmp")
            if (tempFile.exists()) tempFile.delete()
            if (envelopeFile.exists() && !envelopeFile.delete()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
            AppResult.Success(Unit)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.StorageUnavailable)
        }
    }

    private fun writeWrappedRecord(record: WrappedKeyRecord): JSONObject =
        JSONObject().apply {
            put("wrapped_key_base64", record.wrappedKeyBase64)
            put("nonce_base64", record.nonceBase64)
            put("crypto_version", record.cryptoVersion)
            put(
                "kdf_params",
                JSONObject().apply {
                    put("kdf_id", record.kdfParams.kdfId)
                    put("version", record.kdfParams.version)
                    put("iterations", record.kdfParams.iterations)
                    put("salt_base64", record.kdfParams.saltBase64)
                    put("key_length_bits", record.kdfParams.keyLengthBits)
                }
            )
        }

    private fun readWrappedRecord(json: JSONObject): WrappedKeyRecord {
        val kdfJson = json.getJSONObject("kdf_params")
        return WrappedKeyRecord(
            wrappedKeyBase64 = json.getString("wrapped_key_base64"),
            nonceBase64 = json.getString("nonce_base64"),
            cryptoVersion = json.getInt("crypto_version"),
            kdfParams = KdfParams(
                kdfId = kdfJson.getString("kdf_id"),
                version = kdfJson.getInt("version"),
                iterations = kdfJson.getInt("iterations"),
                saltBase64 = kdfJson.getString("salt_base64"),
                keyLengthBits = kdfJson.getInt("key_length_bits")
            )
        )
    }

    companion object {
        private const val ENVELOPE_FILE_NAME = "key_envelope.json"
    }
}
