package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoServiceTest {

    private val randomProvider = SecureRandomProvider()
    private val cryptoService = AesGcmCryptoService(randomProvider)

    @Test
    fun encryptAndDecrypt_roundTripSucceeds() {
        val key = randomProvider.nextBytes(32)
        val plaintext = "rahasia-vault-01".toByteArray(Charsets.UTF_8)
        val aad = "domain-aad".toByteArray(Charsets.UTF_8)

        val encrypted = cryptoService.encrypt(key, plaintext, aad)
        val decrypted = cryptoService.decrypt(key, encrypted, aad)

        assertTrue(decrypted is AppResult.Success)
        assertArrayEquals(plaintext, (decrypted as AppResult.Success).value)
    }

    @Test
    fun encrypt_usesUniqueNoncePerInvocation() {
        val key = randomProvider.nextBytes(32)
        val plaintext = "same-plaintext".toByteArray(Charsets.UTF_8)

        val first = cryptoService.encrypt(key, plaintext)
        val second = cryptoService.encrypt(key, plaintext)

        assertFalse(first.nonce.contentEquals(second.nonce))
        assertFalse(first.ciphertext.contentEquals(second.ciphertext))
    }

    @Test
    fun decrypt_tamperedCiphertextReturnsAuthenticationFailed() {
        val key = randomProvider.nextBytes(32)
        val encrypted = cryptoService.encrypt(key, "secret-data".toByteArray())
        val tamperedCiphertext = encrypted.ciphertext.copyOf().apply {
            this[0] = (this[0].toInt() xor 0xFF).toByte()
        }

        val result = cryptoService.decrypt(
            key = key,
            payload = encrypted.copy(ciphertext = tamperedCiphertext)
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (result as AppResult.Failure).error)
    }

    @Test
    fun decrypt_wrongAadReturnsAuthenticationFailed() {
        val key = randomProvider.nextBytes(32)
        val encrypted = cryptoService.encrypt(
            key = key,
            plaintext = "secret-data".toByteArray(),
            associatedData = "aad-a".toByteArray()
        )

        val result = cryptoService.decrypt(
            key = key,
            payload = encrypted,
            associatedData = "aad-b".toByteArray()
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (result as AppResult.Failure).error)
    }
}
