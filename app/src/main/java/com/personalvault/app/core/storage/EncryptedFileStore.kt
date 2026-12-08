package com.personalvault.app.core.storage

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.SecureRandomProvider
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedFileMetadata(
    val relativePath: String,
    val sizeBytes: Long,
    val baseNonce: ByteArray,
    val cryptoVersion: Int
)

/**
 * Streaming chunked AES-256-GCM file store in app-private storage (`vault/documents/`).
 */
class EncryptedFileStore(
    private val vaultDir: File,
    private val randomProvider: SecureRandomProvider,
    private val maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES,
    private val chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES
) {
    private val documentsDir: File
        get() = File(vaultDir, DOCUMENTS_SUBDIR)

    private val stagingDir: File
        get() = File(vaultDir, STAGING_SUBDIR)

    fun encryptStreamToPrivateFile(
        documentId: String,
        documentKey: ByteArray,
        inputStream: InputStream
    ): AppResult<EncryptedFileMetadata> {
        if (documentKey.size != AesGcmCryptoService.KEY_SIZE_BYTES) {
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }
        if (!documentsDir.exists() && !documentsDir.mkdirs()) {
            return AppResult.Failure(VaultError.StorageUnavailable)
        }
        if (!stagingDir.exists() && !stagingDir.mkdirs()) {
            return AppResult.Failure(VaultError.StorageUnavailable)
        }

        val opaqueFileName = "${UUID.randomUUID()}.bin"
        val relativePath = "$DOCUMENTS_SUBDIR/$opaqueFileName"
        val tempFile = File(stagingDir, "import-${UUID.randomUUID()}.tmp")
        val targetFile = File(vaultDir, relativePath)
        val baseNonce = randomProvider.nextBytes(AesGcmCryptoService.GCM_NONCE_BYTES)
        val readBuffer = ByteArray(chunkSizeBytes)

        return try {
            var totalBytes = 0L
            var chunkIndex = 0
            var exceededMaxSize = false
            val keySpec = SecretKeySpec(documentKey, "AES")

            DataOutputStream(BufferedOutputStream(tempFile.outputStream())).use { out ->
                out.write(MAGIC_BYTES)
                out.writeInt(CURRENT_FILE_CRYPTO_VERSION)
                out.write(baseNonce)

                val bufferedIn = BufferedInputStream(inputStream)
                var currentLen = fillBuffer(bufferedIn, readBuffer)
                if (currentLen == 0) {
                    writeEncryptedChunk(
                        out = out,
                        keySpec = keySpec,
                        documentId = documentId,
                        baseNonce = baseNonce,
                        chunkIndex = 0,
                        isFinal = true,
                        plaintext = readBuffer,
                        length = 0
                    )
                } else {
                    while (currentLen > 0) {
                        totalBytes += currentLen
                        if (totalBytes > maxFileBytes) {
                            exceededMaxSize = true
                            break
                        }

                        // Peek next byte/chunk to know deterministically whether this is the final chunk.
                        val nextBuffer = ByteArray(chunkSizeBytes)
                        val nextLen = fillBuffer(bufferedIn, nextBuffer)
                        val isFinal = nextLen == 0

                        writeEncryptedChunk(
                            out = out,
                            keySpec = keySpec,
                            documentId = documentId,
                            baseNonce = baseNonce,
                            chunkIndex = chunkIndex,
                            isFinal = isFinal,
                            plaintext = readBuffer,
                            length = currentLen
                        )

                        if (isFinal) {
                            nextBuffer.fill(0)
                            break
                        }
                        System.arraycopy(nextBuffer, 0, readBuffer, 0, nextLen)
                        nextBuffer.fill(0)
                        currentLen = nextLen
                        chunkIndex++
                    }
                }
                if (!exceededMaxSize) {
                    out.flush()
                }
            }

            if (exceededMaxSize) {
                tempFile.delete()
                return AppResult.Failure(VaultError.DocumentTooLarge)
            }

            moveAtomically(tempFile, targetFile)
            AppResult.Success(
                EncryptedFileMetadata(
                    relativePath = relativePath,
                    sizeBytes = totalBytes,
                    baseNonce = baseNonce,
                    cryptoVersion = CURRENT_FILE_CRYPTO_VERSION
                )
            )
        } catch (_: Exception) {
            tempFile.delete()
            targetFile.delete()
            AppResult.Failure(VaultError.StorageUnavailable)
        } finally {
            readBuffer.fill(0)
            documentKey.fill(0)
        }
    }

    fun decryptToTempPreviewFile(
        documentId: String,
        relativePath: String,
        expectedBaseNonce: ByteArray,
        documentKey: ByteArray
    ): AppResult<File> {
        if (!stagingDir.exists() && !stagingDir.mkdirs()) {
            documentKey.fill(0)
            return AppResult.Failure(VaultError.StorageUnavailable)
        }
        val previewFile = File(stagingDir, "preview-${UUID.randomUUID()}.tmp")
        val result = previewFile.outputStream().use { out ->
            decryptToOutputStream(
                documentId = documentId,
                relativePath = relativePath,
                expectedBaseNonce = expectedBaseNonce,
                documentKey = documentKey,
                outputStream = out
            )
        }
        return when (result) {
            is AppResult.Success -> AppResult.Success(previewFile)
            is AppResult.Failure -> {
                previewFile.delete()
                result
            }
        }
    }

    fun decryptToOutputStream(
        documentId: String,
        relativePath: String,
        expectedBaseNonce: ByteArray,
        documentKey: ByteArray,
        outputStream: OutputStream
    ): AppResult<Unit> {
        if (documentKey.size != AesGcmCryptoService.KEY_SIZE_BYTES ||
            expectedBaseNonce.size != AesGcmCryptoService.GCM_NONCE_BYTES
        ) {
            documentKey.fill(0)
            return AppResult.Failure(VaultError.AuthenticationFailed)
        }

        val sourceFile = resolveVaultFile(relativePath)
            ?: run {
                documentKey.fill(0)
                return AppResult.Failure(VaultError.StorageUnavailable)
            }
        if (!sourceFile.exists() || !sourceFile.isFile) {
            documentKey.fill(0)
            return AppResult.Failure(VaultError.StorageUnavailable)
        }

        return try {
            val keySpec = SecretKeySpec(documentKey, "AES")
            DataInputStream(BufferedInputStream(sourceFile.inputStream())).use { input ->
                val magic = ByteArray(MAGIC_BYTES.size)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC_BYTES)) {
                    return AppResult.Failure(VaultError.AuthenticationFailed)
                }

                val version = input.readInt()
                if (version != CURRENT_FILE_CRYPTO_VERSION) {
                    return AppResult.Failure(VaultError.AuthenticationFailed)
                }

                val baseNonce = ByteArray(AesGcmCryptoService.GCM_NONCE_BYTES)
                input.readFully(baseNonce)
                if (!baseNonce.contentEquals(expectedBaseNonce)) {
                    return AppResult.Failure(VaultError.AuthenticationFailed)
                }

                var expectedIndex = 0
                var seenFinal = false
                val bufferedOut = BufferedOutputStream(outputStream)

                while (!seenFinal) {
                    val chunkIndex = input.readInt()
                    if (chunkIndex != expectedIndex) {
                        return AppResult.Failure(VaultError.AuthenticationFailed)
                    }
                    val finalFlag = input.readByte()
                    if (finalFlag != 0.toByte() && finalFlag != 1.toByte()) {
                        return AppResult.Failure(VaultError.AuthenticationFailed)
                    }
                    val isFinal = finalFlag == 1.toByte()
                    val ciphertextLen = input.readInt()
                    val maxCipherLen = chunkSizeBytes + GCM_TAG_BYTES
                    if (ciphertextLen < GCM_TAG_BYTES || ciphertextLen > maxCipherLen) {
                        return AppResult.Failure(VaultError.AuthenticationFailed)
                    }

                    val ciphertext = ByteArray(ciphertextLen)
                    input.readFully(ciphertext)

                    val chunkNonce = deriveChunkNonce(baseNonce, chunkIndex)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        keySpec,
                        GCMParameterSpec(AesGcmCryptoService.GCM_TAG_BITS, chunkNonce)
                    )
                    cipher.updateAAD(chunkAad(documentId, version, chunkIndex, isFinal))
                    val plaintext = cipher.doFinal(ciphertext)
                    try {
                        bufferedOut.write(plaintext)
                    } finally {
                        plaintext.fill(0)
                    }

                    if (isFinal) {
                        seenFinal = true
                    } else {
                        expectedIndex++
                    }
                }

                // Reject unexpected trailing data after the final chunk.
                if (input.read() != -1) {
                    return AppResult.Failure(VaultError.AuthenticationFailed)
                }
                bufferedOut.flush()
            }
            AppResult.Success(Unit)
        } catch (_: AEADBadTagException) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        } catch (_: EOFException) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.AuthenticationFailed)
        } finally {
            documentKey.fill(0)
        }
    }

    fun deleteEncryptedFile(relativePath: String): Boolean {
        val file = resolveVaultFile(relativePath) ?: return false
        return if (file.exists()) file.delete() else true
    }

    fun clearPreviewTempFiles() {
        if (!stagingDir.exists()) return
        stagingDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.startsWith("preview-") || file.name.startsWith("import-"))) {
                file.delete()
            }
        }
    }

    fun reconcileOrphanFiles(validRelativePaths: Set<String>): Int {
        var deletedCount = 0
        if (documentsDir.exists() && documentsDir.isDirectory) {
            documentsDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                val relPath = "$DOCUMENTS_SUBDIR/${file.name}"
                if (relPath !in validRelativePaths && file.delete()) {
                    deletedCount++
                }
            }
        }
        clearPreviewTempFiles()
        return deletedCount
    }

    private fun resolveVaultFile(relativePath: String): File? {
        val canonicalBase = vaultDir.canonicalPath + File.separator
        val candidate = File(vaultDir, relativePath)
        return if (candidate.canonicalPath.startsWith(canonicalBase)) candidate else null
    }

    private fun writeEncryptedChunk(
        out: DataOutputStream,
        keySpec: SecretKeySpec,
        documentId: String,
        baseNonce: ByteArray,
        chunkIndex: Int,
        isFinal: Boolean,
        plaintext: ByteArray,
        length: Int
    ) {
        val chunkNonce = deriveChunkNonce(baseNonce, chunkIndex)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            keySpec,
            GCMParameterSpec(AesGcmCryptoService.GCM_TAG_BITS, chunkNonce)
        )
        cipher.updateAAD(chunkAad(documentId, CURRENT_FILE_CRYPTO_VERSION, chunkIndex, isFinal))
        val ciphertext = cipher.doFinal(plaintext, 0, length)

        out.writeInt(chunkIndex)
        out.writeByte(if (isFinal) 1 else 0)
        out.writeInt(ciphertext.size)
        out.write(ciphertext)
    }

    private fun fillBuffer(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read == -1) break
            offset += read
        }
        return offset
    }

    private fun deriveChunkNonce(baseNonce: ByteArray, chunkIndex: Int): ByteArray {
        val nonce = baseNonce.copyOf()
        nonce[8] = (nonce[8].toInt() xor ((chunkIndex ushr 24) and 0xFF)).toByte()
        nonce[9] = (nonce[9].toInt() xor ((chunkIndex ushr 16) and 0xFF)).toByte()
        nonce[10] = (nonce[10].toInt() xor ((chunkIndex ushr 8) and 0xFF)).toByte()
        nonce[11] = (nonce[11].toInt() xor (chunkIndex and 0xFF)).toByte()
        return nonce
    }

    private fun chunkAad(
        documentId: String,
        version: Int,
        chunkIndex: Int,
        isFinal: Boolean
    ): ByteArray = "$documentId|$version|$chunkIndex|$isFinal".toByteArray(Charsets.UTF_8)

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
        const val DEFAULT_MAX_FILE_BYTES = 25L * 1024L * 1024L
        const val DEFAULT_CHUNK_SIZE_BYTES = 64 * 1024
        const val CURRENT_FILE_CRYPTO_VERSION = 1
        private const val DOCUMENTS_SUBDIR = "documents"
        private const val STAGING_SUBDIR = "staging"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BYTES = AesGcmCryptoService.GCM_TAG_BITS / 8
        private val MAGIC_BYTES = byteArrayOf(
            'P'.code.toByte(),
            'V'.code.toByte(),
            'D'.code.toByte(),
            'F'.code.toByte()
        )
    }
}
