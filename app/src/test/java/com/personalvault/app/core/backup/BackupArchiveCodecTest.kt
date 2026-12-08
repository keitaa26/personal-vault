package com.personalvault.app.core.backup

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.VaultDatabase
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val random = SecureRandomProvider()
    private val crypto = AesGcmCryptoService(random)
    private val keyWrapping = KeyWrapping(random, KeyDerivation(), crypto, defaultIterations = 10_000)
    private val codec = BackupArchiveCodec(random, keyWrapping, crypto)

    @Test
    fun encodeAndDecode_roundTripPreservesDatabaseEnvelopeAndDocuments() {
        val sourceDir = createValidSourceSnapshot()
        val out = ByteArrayOutputStream()

        val encodeResult = codec.encodeBackup(
            sourceDir = sourceDir,
            vaultId = "vault-123",
            schemaVersion = VaultDatabase.SCHEMA_VERSION,
            backupPassword = "backup-passphrase-123".toCharArray(),
            outputStream = out,
            createdAtMs = 1_700_000_000L
        )
        assertTrue(encodeResult is AppResult.Success)
        val encodedSummary = (encodeResult as AppResult.Success).value
        assertEquals(3, encodedSummary.fileCount)
        assertEquals(1, encodedSummary.documentCount)

        val stagingDir = tempFolder.newFolder("staging")
        val decodeResult = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(out.toByteArray()),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(decodeResult is AppResult.Success)
        val decodedSummary = (decodeResult as AppResult.Success).value
        assertEquals(encodedSummary, decodedSummary)
        assertArrayEquals(
            File(sourceDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes(),
            File(stagingDir, "database/${VaultDatabase.DATABASE_FILE_NAME}").readBytes()
        )
        assertArrayEquals(
            File(sourceDir, "documents/doc-1.bin").readBytes(),
            File(stagingDir, "documents/doc-1.bin").readBytes()
        )
    }

    @Test
    fun decode_withWrongPasswordReturnsAuthenticationFailed() {
        val bytes = encodeDefaultSnapshotBytes()
        val stagingDir = tempFolder.newFolder("staging-wrong-pw")

        val result = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(bytes),
            backupPassword = "wrong-backup-password".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (result as AppResult.Failure).error)
    }

    @Test
    fun decode_withTamperedCiphertextReturnsBackupInvalid() {
        val bytes = encodeDefaultSnapshotBytes().copyOf()
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
        val stagingDir = tempFolder.newFolder("staging-tampered")

        val result = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(bytes),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (result as AppResult.Failure).error)
    }

    @Test
    fun decode_withTamperedHeaderReturnsBackupInvalidDueToAadMismatch() {
        val bytes = encodeDefaultSnapshotBytes()
        val dataIn = DataInputStream(ByteArrayInputStream(bytes))
        val magic = ByteArray(4).also { dataIn.readFully(it) }
        val version = dataIn.readInt()
        val headerLen = dataIn.readInt()
        val headerBytes = ByteArray(headerLen).also { dataIn.readFully(it) }
        val rest = dataIn.readBytes()

        val modifiedHeader = String(headerBytes, Charsets.UTF_8)
            .replace("vault-123", "vault-999")
            .toByteArray(Charsets.UTF_8)

        val tampered = ByteArrayOutputStream().apply {
            val out = DataOutputStream(this)
            out.write(magic)
            out.writeInt(version)
            out.writeInt(modifiedHeader.size)
            out.write(modifiedHeader)
            out.write(rest)
            out.flush()
        }.toByteArray()

        val stagingDir = tempFolder.newFolder("staging-header")
        val result = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(tampered),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (result as AppResult.Failure).error)
    }

    @Test
    fun decode_withUnsupportedVersionReturnsBackupVersionUnsupported() {
        val bytes = encodeDefaultSnapshotBytes().copyOf()
        // Bytes 4..7 hold big-endian int version; set to 99.
        bytes[4] = 0
        bytes[5] = 0
        bytes[6] = 0
        bytes[7] = 99
        val stagingDir = tempFolder.newFolder("staging-version")

        val result = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(bytes),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupVersionUnsupported, (result as AppResult.Failure).error)
    }

    @Test
    fun decode_rejectsZipSlipTraversalEntry() {
        val maliciousZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                zip.putNextEntry(ZipEntry("../escaped.txt"))
                zip.write("evil".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()

        val backupKey = random.nextBytes(32)
        val wrapped = keyWrapping.wrapDek(
            dek = backupKey,
            secret = "backup-passphrase-123".toCharArray(),
            domainAad = BackupArchiveCodec.AAD_BACKUP_KEY_WRAP
        )
        val headerBytes = JSONObject().apply {
            put("format_version", 1)
            put("vault_id", "vault-123")
            put("schema_version", 1)
            put("created_at_epoch_ms", 1_000L)
            put("payload_nonce_base64", "")
            put("payload_crypto_version", 1)
            put(
                "wrapped_backup_key",
                JSONObject().apply {
                    put("wrapped_key_base64", wrapped.wrappedKeyBase64)
                    put("nonce_base64", wrapped.nonceBase64)
                    put("crypto_version", wrapped.cryptoVersion)
                    put(
                        "kdf_params",
                        JSONObject().apply {
                            put("kdf_id", wrapped.kdfParams.kdfId)
                            put("version", wrapped.kdfParams.version)
                            put("iterations", wrapped.kdfParams.iterations)
                            put("salt_base64", wrapped.kdfParams.saltBase64)
                            put("key_length_bits", wrapped.kdfParams.keyLengthBits)
                        }
                    )
                }
            )
        }.toString().toByteArray(Charsets.UTF_8)

        val encrypted = crypto.encrypt(backupKey, maliciousZip, headerBytes)
        val archiveBytes = ByteArrayOutputStream().apply {
            val out = DataOutputStream(this)
            out.writeBytes("PVBK")
            out.writeInt(1)
            out.writeInt(headerBytes.size)
            out.write(headerBytes)
            out.writeInt(encrypted.cryptoVersion)
            out.writeInt(encrypted.nonce.size)
            out.write(encrypted.nonce)
            out.writeInt(encrypted.ciphertext.size)
            out.write(encrypted.ciphertext)
            out.flush()
        }.toByteArray()

        val parentDir = tempFolder.newFolder("sandbox")
        val stagingDir = File(parentDir, "staging").apply { mkdirs() }
        val result = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(archiveBytes),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (result as AppResult.Failure).error)
        assertFalse(File(parentDir, "escaped.txt").exists())
    }

    @Test
    fun decode_rejectsExcessiveKdfIterations() {
        val zipBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                zip.putNextEntry(ZipEntry("dummy.txt"))
                zip.write("ok".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val archiveBytes = buildCustomArchive(
            zipBytes = zipBytes,
            iterationsOverride = KeyDerivation.MAX_ITERATIONS + 1
        )
        val stagingDir = tempFolder.newFolder("staging-excess-kdf")

        val result = codec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(archiveBytes),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (result as AppResult.Failure).error)
    }

    @Test
    fun decode_rejectsZipBombExceedingExtractionByteQuota() {
        val largeZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                zip.putNextEntry(ZipEntry("bomb.bin"))
                zip.write(ByteArray(4_096))
                zip.closeEntry()
            }
        }.toByteArray()
        val archiveBytes = buildCustomArchive(zipBytes = largeZip)
        val strictCodec = BackupArchiveCodec(
            randomProvider = random,
            keyWrapping = keyWrapping,
            cryptoService = crypto,
            maxExtractedBytes = 1_024L
        )
        val stagingDir = tempFolder.newFolder("staging-quota")

        val result = strictCodec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(archiveBytes),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (result as AppResult.Failure).error)
        assertFalse(File(stagingDir, "bomb.bin").exists())
    }

    @Test
    fun decode_rejectsArchiveExceedingMaxEntryCount() {
        val manyEntriesZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                for (i in 1..5) {
                    zip.putNextEntry(ZipEntry("file-$i.txt"))
                    zip.write("x".toByteArray())
                    zip.closeEntry()
                }
            }
        }.toByteArray()
        val archiveBytes = buildCustomArchive(zipBytes = manyEntriesZip)
        val strictCodec = BackupArchiveCodec(
            randomProvider = random,
            keyWrapping = keyWrapping,
            cryptoService = crypto,
            maxZipEntries = 3
        )
        val stagingDir = tempFolder.newFolder("staging-entries")

        val result = strictCodec.decodeAndVerifyBackup(
            inputStream = ByteArrayInputStream(archiveBytes),
            backupPassword = "backup-passphrase-123".toCharArray(),
            destinationStagingDir = stagingDir
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.BackupInvalid, (result as AppResult.Failure).error)
    }

    private fun buildCustomArchive(
        zipBytes: ByteArray,
        iterationsOverride: Int? = null
    ): ByteArray {
        val backupKey = random.nextBytes(32)
        val wrapped = keyWrapping.wrapDek(
            dek = backupKey,
            secret = "backup-passphrase-123".toCharArray(),
            domainAad = BackupArchiveCodec.AAD_BACKUP_KEY_WRAP
        )
        val headerBytes = JSONObject().apply {
            put("format_version", 1)
            put("vault_id", "vault-123")
            put("schema_version", 1)
            put("created_at_epoch_ms", 1_000L)
            put("payload_nonce_base64", "")
            put("payload_crypto_version", 1)
            put(
                "wrapped_backup_key",
                JSONObject().apply {
                    put("wrapped_key_base64", wrapped.wrappedKeyBase64)
                    put("nonce_base64", wrapped.nonceBase64)
                    put("crypto_version", wrapped.cryptoVersion)
                    put(
                        "kdf_params",
                        JSONObject().apply {
                            put("kdf_id", wrapped.kdfParams.kdfId)
                            put("version", wrapped.kdfParams.version)
                            put("iterations", iterationsOverride ?: wrapped.kdfParams.iterations)
                            put("salt_base64", wrapped.kdfParams.saltBase64)
                            put("key_length_bits", wrapped.kdfParams.keyLengthBits)
                        }
                    )
                }
            )
        }.toString().toByteArray(Charsets.UTF_8)

        val encrypted = crypto.encrypt(backupKey, zipBytes, headerBytes)
        return ByteArrayOutputStream().apply {
            val out = DataOutputStream(this)
            out.writeBytes("PVBK")
            out.writeInt(1)
            out.writeInt(headerBytes.size)
            out.write(headerBytes)
            out.writeInt(encrypted.cryptoVersion)
            out.writeInt(encrypted.nonce.size)
            out.write(encrypted.nonce)
            out.writeInt(encrypted.ciphertext.size)
            out.write(encrypted.ciphertext)
            out.flush()
        }.toByteArray()
    }

    private fun encodeDefaultSnapshotBytes(): ByteArray {
        val sourceDir = createValidSourceSnapshot()
        val out = ByteArrayOutputStream()
        codec.encodeBackup(
            sourceDir = sourceDir,
            vaultId = "vault-123",
            schemaVersion = VaultDatabase.SCHEMA_VERSION,
            backupPassword = "backup-passphrase-123".toCharArray(),
            outputStream = out,
            createdAtMs = 1_700_000_000L
        )
        return out.toByteArray()
    }

    private fun createValidSourceSnapshot(): File {
        val dir = tempFolder.newFolder("source")
        File(dir, "key_envelope.json").writeText("""{"vault_id":"vault-123"}""")
        File(dir, "database").mkdirs()
        File(dir, "database/${VaultDatabase.DATABASE_FILE_NAME}").writeBytes(byteArrayOf(1, 2, 3, 4))
        File(dir, "documents").mkdirs()
        File(dir, "documents/doc-1.bin").writeBytes(byteArrayOf(9, 8, 7))
        return dir
    }
}
