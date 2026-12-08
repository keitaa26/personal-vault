package com.personalvault.app.core.storage

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.SecureRandomProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class EncryptedFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val random = SecureRandomProvider()

    @Test
    fun encryptAndDecrypt_multiChunkRoundTripSucceedsAndZeroesKey() {
        val vaultDir = tempFolder.newFolder("vault")
        // Use small chunk size (1024 bytes) to force multi-chunk framing across 3,500 bytes.
        val store = EncryptedFileStore(
            vaultDir = vaultDir,
            randomProvider = random,
            maxFileBytes = 10_000L,
            chunkSizeBytes = 1024
        )

        val plaintext = ByteArray(3_500) { (it % 251).toByte() }
        val key = random.nextBytes(32)
        val keyCopyForEncrypt = key.copyOf()

        val metaResult = store.encryptStreamToPrivateFile(
            documentId = "doc-1",
            documentKey = keyCopyForEncrypt,
            inputStream = ByteArrayInputStream(plaintext)
        )
        assertTrue(keyCopyForEncrypt.all { it == 0.toByte() })
        assertTrue(metaResult is AppResult.Success)
        val meta = (metaResult as AppResult.Success).value
        assertEquals(3_500L, meta.sizeBytes)
        assertTrue(File(vaultDir, meta.relativePath).exists())

        val out = ByteArrayOutputStream()
        val decryptResult = store.decryptToOutputStream(
            documentId = "doc-1",
            relativePath = meta.relativePath,
            expectedBaseNonce = meta.baseNonce,
            documentKey = key.copyOf(),
            outputStream = out
        )
        assertTrue(decryptResult is AppResult.Success)
        assertArrayEquals(plaintext, out.toByteArray())
    }

    @Test
    fun encryptStream_rejectsOversizeFileAndCleansUpTemp() {
        val vaultDir = tempFolder.newFolder("vault-oversize")
        val store = EncryptedFileStore(
            vaultDir = vaultDir,
            randomProvider = random,
            maxFileBytes = 100L,
            chunkSizeBytes = 64
        )
        val oversized = ByteArray(150) { 1 }
        val result = store.encryptStreamToPrivateFile(
            documentId = "doc-big",
            documentKey = random.nextBytes(32),
            inputStream = ByteArrayInputStream(oversized)
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.DocumentTooLarge, (result as AppResult.Failure).error)
        assertEquals(0, File(vaultDir, "documents").listFiles()?.size ?: 0)
        assertEquals(0, File(vaultDir, "staging").listFiles()?.size ?: 0)
    }

    @Test
    fun decrypt_rejectsTamperedOrTruncatedFileAndRemovesPreviewTemp() {
        val vaultDir = tempFolder.newFolder("vault-tamper")
        val store = EncryptedFileStore(
            vaultDir = vaultDir,
            randomProvider = random,
            maxFileBytes = 10_000L,
            chunkSizeBytes = 512
        )
        val key = random.nextBytes(32)
        val meta = (store.encryptStreamToPrivateFile(
            documentId = "doc-t",
            documentKey = key.copyOf(),
            inputStream = ByteArrayInputStream(ByteArray(1_200) { 7 })
        ) as AppResult.Success).value

        val file = File(vaultDir, meta.relativePath)
        val bytes = file.readBytes()
        // Tamper the last byte (GCM tag of final chunk)
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
        file.writeBytes(bytes)

        val previewResult = store.decryptToTempPreviewFile(
            documentId = "doc-t",
            relativePath = meta.relativePath,
            expectedBaseNonce = meta.baseNonce,
            documentKey = key.copyOf()
        )
        assertTrue(previewResult is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (previewResult as AppResult.Failure).error)
        assertEquals(0, File(vaultDir, "staging").listFiles()?.size ?: 0)

        // Truncate file -> also fails authentication
        file.writeBytes(bytes.copyOf(bytes.size - 20))
        val truncatedResult = store.decryptToTempPreviewFile(
            documentId = "doc-t",
            relativePath = meta.relativePath,
            expectedBaseNonce = meta.baseNonce,
            documentKey = key.copyOf()
        )
        assertTrue(truncatedResult is AppResult.Failure)
    }

    @Test
    fun reconcileOrphanFiles_deletesUnreferencedBinsAndStagingTemps() {
        val vaultDir = tempFolder.newFolder("vault-orphan")
        val store = EncryptedFileStore(vaultDir, random)
        val docsDir = File(vaultDir, "documents").apply { mkdirs() }
        val stagingDir = File(vaultDir, "staging").apply { mkdirs() }

        val validFile = File(docsDir, "valid.bin").apply { writeBytes(byteArrayOf(1)) }
        val orphanFile = File(docsDir, "orphan.bin").apply { writeBytes(byteArrayOf(2)) }
        val staleTemp = File(stagingDir, "preview-123.tmp").apply { writeBytes(byteArrayOf(3)) }

        val removed = store.reconcileOrphanFiles(setOf("documents/valid.bin"))
        assertEquals(1, removed)
        assertTrue(validFile.exists())
        assertFalse(orphanFile.exists())
        assertFalse(staleTemp.exists())
    }
}
