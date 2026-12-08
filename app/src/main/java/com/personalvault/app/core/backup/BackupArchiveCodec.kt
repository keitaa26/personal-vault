package com.personalvault.app.core.backup

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.CryptoService
import com.personalvault.app.core.security.EncryptedPayload
import com.personalvault.app.core.security.KdfParams
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.WrappedKeyRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Versioned encrypted backup archive codec (`v1`).
 * Independent from Android Keystore so backups can be restored on any device.
 */
class BackupArchiveCodec(
    private val randomProvider: SecureRandomProvider,
    private val keyWrapping: KeyWrapping,
    private val cryptoService: CryptoService,
    private val maxExtractedBytes: Long = DEFAULT_MAX_EXTRACTED_BYTES,
    private val maxZipEntries: Int = DEFAULT_MAX_ZIP_ENTRIES
) {

    fun encodeBackup(
        sourceDir: File,
        vaultId: String,
        schemaVersion: Int,
        backupPassword: CharArray,
        outputStream: OutputStream,
        createdAtMs: Long = System.currentTimeMillis()
    ): AppResult<BackupSummary> {
        var backupKey: ByteArray? = null
        var zipBytes: ByteArray? = null
        try {
            val files = collectRelativeFiles(sourceDir)
            if (files.none { it == "key_envelope.json" } ||
                files.none { it == "database/${VaultDatabase.DATABASE_FILE_NAME}" }
            ) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }

            val manifestJson = buildManifest(
                sourceDir = sourceDir,
                relativePaths = files,
                vaultId = vaultId,
                schemaVersion = schemaVersion,
                createdAtMs = createdAtMs
            )

            val rawZip = createZipArchive(sourceDir, files, manifestJson)
            zipBytes = rawZip

            val generatedKey = randomProvider.nextBytes(AesGcmCryptoService.KEY_SIZE_BYTES)
            backupKey = generatedKey

            val wrappedBackupKey = keyWrapping.wrapDek(
                dek = generatedKey,
                secret = backupPassword,
                domainAad = AAD_BACKUP_KEY_WRAP
            )

            // Reserve nonce in header before computing payload ciphertext with header AAD.
            val headerDraft = buildHeaderJson(
                vaultId = vaultId,
                schemaVersion = schemaVersion,
                createdAtMs = createdAtMs,
                wrappedKey = wrappedBackupKey,
                payloadNonceBase64 = "",
                payloadCryptoVersion = EncryptedPayload.CURRENT_CRYPTO_VERSION
            )
            // Encrypt once to produce payload + nonce, then embed payload nonce into final authenticated header?
            // To bind the header bytes as AAD, compute the header JSON with the real nonce first?
            // Wait: AesGcmCryptoService generates the nonce internally. Instead, let's include a fixed-schema header
            // without duplicating encryption by encrypting a headerless stream? No, we need header in AAD!
            // Look: if we bind header metadata (without payload_nonce) as AAD, OR store payload_nonce in binary framing
            // right after headerLen! Let's check: putting payload_nonce right in the binary frame (12 bytes) or
            // encrypting with headerJson (which contains wrappedKey + vaultId + schemaVersion + createdAt) as AAD
            // authenticates BOTH the header and the payload!
            val headerBytes = headerDraft.toString().toByteArray(Charsets.UTF_8)
            val encryptedPayload = cryptoService.encrypt(
                key = generatedKey,
                plaintext = rawZip,
                associatedData = headerBytes
            )

            val dataOut = DataOutputStream(outputStream)
            dataOut.write(MAGIC_BYTES)
            dataOut.writeInt(CURRENT_FORMAT_VERSION)
            dataOut.writeInt(headerBytes.size)
            dataOut.write(headerBytes)
            dataOut.writeInt(encryptedPayload.cryptoVersion)
            dataOut.writeInt(encryptedPayload.nonce.size)
            dataOut.write(encryptedPayload.nonce)
            dataOut.writeInt(encryptedPayload.ciphertext.size)
            dataOut.write(encryptedPayload.ciphertext)
            dataOut.flush()

            val docCount = files.count { it.startsWith("documents/") }
            val totalSize = files.sumOf { File(sourceDir, it).length() }
            return AppResult.Success(
                BackupSummary(
                    formatVersion = CURRENT_FORMAT_VERSION,
                    vaultId = vaultId,
                    schemaVersion = schemaVersion,
                    createdAtEpochMs = createdAtMs,
                    fileCount = files.size,
                    documentCount = docCount,
                    totalPayloadBytes = totalSize
                )
            )
        } catch (_: Exception) {
            return AppResult.Failure(VaultError.StorageUnavailable)
        } finally {
            backupPassword.fill('\u0000')
            backupKey?.fill(0)
            zipBytes?.fill(0)
        }
    }

    fun decodeAndVerifyBackup(
        inputStream: InputStream,
        backupPassword: CharArray,
        destinationStagingDir: File
    ): AppResult<BackupSummary> {
        var backupKey: ByteArray? = null
        var decryptedZip: ByteArray? = null
        try {
            val dataIn = DataInputStream(inputStream)
            val magic = ByteArray(MAGIC_BYTES.size)
            dataIn.readFully(magic)
            if (!magic.contentEquals(MAGIC_BYTES)) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }

            val formatVersion = dataIn.readInt()
            if (formatVersion != CURRENT_FORMAT_VERSION) {
                return AppResult.Failure(VaultError.BackupVersionUnsupported)
            }

            val headerLen = dataIn.readInt()
            if (headerLen <= 0 || headerLen > MAX_HEADER_BYTES) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }
            val headerBytes = ByteArray(headerLen)
            dataIn.readFully(headerBytes)

            val payloadCryptoVersion = dataIn.readInt()
            val nonceLen = dataIn.readInt()
            if (nonceLen != AesGcmCryptoService.GCM_NONCE_BYTES) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }
            val nonce = ByteArray(nonceLen)
            dataIn.readFully(nonce)

            val ciphertextLen = dataIn.readInt()
            if (ciphertextLen <= 0 || ciphertextLen > MAX_BACKUP_PAYLOAD_BYTES) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }
            val ciphertext = ByteArray(ciphertextLen)
            dataIn.readFully(ciphertext)

            val headerJson = JSONObject(String(headerBytes, Charsets.UTF_8))
            val schemaVersion = headerJson.getInt("schema_version")
            if (schemaVersion < 1 || schemaVersion > VaultDatabase.SCHEMA_VERSION) {
                return AppResult.Failure(VaultError.BackupVersionUnsupported)
            }
            val wrappedKeyRecord = readWrappedRecord(headerJson.getJSONObject("wrapped_backup_key"))
            if (wrappedKeyRecord.kdfParams.iterations !in KeyDerivation.MIN_ITERATIONS..KeyDerivation.MAX_ITERATIONS) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }

            val unwrapResult = keyWrapping.unwrapDek(
                record = wrappedKeyRecord,
                secret = backupPassword,
                domainAad = AAD_BACKUP_KEY_WRAP
            )
            val unwrappedKey = when (unwrapResult) {
                is AppResult.Success -> unwrapResult.value
                is AppResult.Failure -> return AppResult.Failure(VaultError.AuthenticationFailed)
            }
            backupKey = unwrappedKey

            val decryptResult = cryptoService.decrypt(
                key = unwrappedKey,
                payload = EncryptedPayload(
                    ciphertext = ciphertext,
                    nonce = nonce,
                    cryptoVersion = payloadCryptoVersion
                ),
                associatedData = headerBytes
            )
            val zipBytes = when (decryptResult) {
                is AppResult.Success -> decryptResult.value
                is AppResult.Failure -> return AppResult.Failure(VaultError.BackupInvalid)
            }
            decryptedZip = zipBytes

            if (!destinationStagingDir.exists() && !destinationStagingDir.mkdirs()) {
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
            val extractedNames = extractZipSafely(zipBytes, destinationStagingDir)
                ?: return AppResult.Failure(VaultError.BackupInvalid)

            return verifyExtractedManifest(
                stagingDir = destinationStagingDir,
                extractedNames = extractedNames,
                expectedFormatVersion = formatVersion,
                expectedVaultId = headerJson.getString("vault_id"),
                expectedSchemaVersion = schemaVersion,
                expectedCreatedAt = headerJson.getLong("created_at_epoch_ms")
            )
        } catch (_: Exception) {
            return AppResult.Failure(VaultError.BackupInvalid)
        } finally {
            backupPassword.fill('\u0000')
            backupKey?.fill(0)
            decryptedZip?.fill(0)
        }
    }

    private fun collectRelativeFiles(sourceDir: File): List<String> {
        val basePath = sourceDir.canonicalPath + File.separator
        val result = mutableListOf<String>()
        sourceDir.walkTopDown()
            .filter { it.isFile }
            .forEach { file ->
                val rel = file.canonicalPath.removePrefix(basePath).replace(File.separatorChar, '/')
                if (rel != MANIFEST_FILE_NAME) {
                    result.add(rel)
                }
            }
        return result.sorted()
    }

    private fun buildManifest(
        sourceDir: File,
        relativePaths: List<String>,
        vaultId: String,
        schemaVersion: Int,
        createdAtMs: Long
    ): JSONObject {
        val filesArray = JSONArray()
        for (relPath in relativePaths) {
            val file = File(sourceDir, relPath)
            filesArray.put(
                JSONObject().apply {
                    put("path", relPath)
                    put("size_bytes", file.length())
                    put("sha256", sha256Hex(file.readBytes()))
                }
            )
        }
        return JSONObject().apply {
            put("format_version", CURRENT_FORMAT_VERSION)
            put("vault_id", vaultId)
            put("schema_version", schemaVersion)
            put("created_at_epoch_ms", createdAtMs)
            put("files", filesArray)
        }
    }

    private fun createZipArchive(
        sourceDir: File,
        relativePaths: List<String>,
        manifestJson: JSONObject
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val manifestBytes = manifestJson.toString(2).toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry(MANIFEST_FILE_NAME))
            zip.write(manifestBytes)
            zip.closeEntry()

            for (relPath in relativePaths) {
                val file = File(sourceDir, relPath)
                zip.putNextEntry(ZipEntry(relPath))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun extractZipSafely(zipBytes: ByteArray, destinationDir: File): Set<String>? {
        val canonicalBase = destinationDir.canonicalPath + File.separator
        val extracted = linkedSetOf<String>()
        var totalExtractedBytes = 0L
        var entryCount = 0
        val buffer = ByteArray(8 * 1024)
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxZipEntries) {
                    return null
                }
                val normalizedName = entry.name.replace('\\', '/')
                val targetFile = File(destinationDir, normalizedName)
                if (!targetFile.canonicalPath.startsWith(canonicalBase)) {
                    return null // Zip-Slip attempt
                }
                if (!entry.isDirectory) {
                    if (!extracted.add(normalizedName)) {
                        return null // Duplicate ZIP entry
                    }
                    targetFile.parentFile?.mkdirs()
                    var exceededQuota = false
                    targetFile.outputStream().use { fos ->
                        var read = zis.read(buffer)
                        while (read >= 0) {
                            totalExtractedBytes += read
                            if (totalExtractedBytes > maxExtractedBytes) {
                                exceededQuota = true
                                break
                            }
                            if (read > 0) {
                                fos.write(buffer, 0, read)
                            }
                            read = zis.read(buffer)
                        }
                    }
                    if (exceededQuota) {
                        targetFile.delete()
                        return null
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return extracted
    }

    private fun verifyExtractedManifest(
        stagingDir: File,
        extractedNames: Set<String>,
        expectedFormatVersion: Int,
        expectedVaultId: String,
        expectedSchemaVersion: Int,
        expectedCreatedAt: Long
    ): AppResult<BackupSummary> {
        val manifestFile = File(stagingDir, MANIFEST_FILE_NAME)
        if (!manifestFile.exists()) return AppResult.Failure(VaultError.BackupInvalid)

        val manifest = JSONObject(manifestFile.readText(Charsets.UTF_8))
        if (manifest.getInt("format_version") != expectedFormatVersion ||
            manifest.getString("vault_id") != expectedVaultId ||
            manifest.getInt("schema_version") != expectedSchemaVersion ||
            manifest.getLong("created_at_epoch_ms") != expectedCreatedAt
        ) {
            return AppResult.Failure(VaultError.BackupInvalid)
        }

        val filesArray = manifest.getJSONArray("files")
        val manifestPaths = linkedSetOf<String>()
        var totalSize = 0L
        var docCount = 0

        for (i in 0 until filesArray.length()) {
            val item = filesArray.getJSONObject(i)
            val path = item.getString("path")
            val expectedSize = item.getLong("size_bytes")
            val expectedSha = item.getString("sha256")
            if (!manifestPaths.add(path)) return AppResult.Failure(VaultError.BackupInvalid)

            val file = File(stagingDir, path)
            if (!file.exists() || !file.isFile || file.length() != expectedSize) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }
            val actualSha = sha256Hex(file.readBytes())
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                return AppResult.Failure(VaultError.BackupInvalid)
            }
            totalSize += expectedSize
            if (path.startsWith("documents/")) {
                docCount++
            }
        }

        // Reject unexpected files not listed in manifest (other than manifest.json itself).
        if (extractedNames != manifestPaths + MANIFEST_FILE_NAME) {
            return AppResult.Failure(VaultError.BackupInvalid)
        }

        val hasEnvelope = File(stagingDir, "key_envelope.json").let { it.exists() && it.length() > 0 }
        val hasDb = File(stagingDir, "database/${VaultDatabase.DATABASE_FILE_NAME}")
            .let { it.exists() && it.length() > 0 }
        if (!hasEnvelope || !hasDb) {
            return AppResult.Failure(VaultError.BackupInvalid)
        }

        return AppResult.Success(
            BackupSummary(
                formatVersion = expectedFormatVersion,
                vaultId = expectedVaultId,
                schemaVersion = expectedSchemaVersion,
                createdAtEpochMs = expectedCreatedAt,
                fileCount = manifestPaths.size,
                documentCount = docCount,
                totalPayloadBytes = totalSize
            )
        )
    }

    private fun buildHeaderJson(
        vaultId: String,
        schemaVersion: Int,
        createdAtMs: Long,
        wrappedKey: WrappedKeyRecord,
        payloadNonceBase64: String,
        payloadCryptoVersion: Int
    ): JSONObject = JSONObject().apply {
        put("format_version", CURRENT_FORMAT_VERSION)
        put("vault_id", vaultId)
        put("schema_version", schemaVersion)
        put("created_at_epoch_ms", createdAtMs)
        put("payload_nonce_base64", payloadNonceBase64)
        put("payload_crypto_version", payloadCryptoVersion)
        put("wrapped_backup_key", writeWrappedRecord(wrappedKey))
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

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
        const val DEFAULT_MAX_EXTRACTED_BYTES = 256L * 1024L * 1024L
        const val DEFAULT_MAX_ZIP_ENTRIES = 2_000
        private const val MANIFEST_FILE_NAME = "manifest.json"
        private const val MAX_HEADER_BYTES = 64 * 1024
        private const val MAX_BACKUP_PAYLOAD_BYTES = 256 * 1024 * 1024
        private val MAGIC_BYTES = byteArrayOf(
            'P'.code.toByte(),
            'V'.code.toByte(),
            'B'.code.toByte(),
            'K'.code.toByte()
        )
        val AAD_BACKUP_KEY_WRAP: ByteArray = "personal-vault-backup-key-v1".toByteArray(Charsets.UTF_8)
    }
}
