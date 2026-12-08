package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class KeyWrappingTest {

    private val randomProvider = SecureRandomProvider()
    private val keyWrapping = KeyWrapping(
        randomProvider = randomProvider,
        keyDerivation = KeyDerivation(),
        cryptoService = AesGcmCryptoService(randomProvider),
        defaultIterations = 10_000
    )

    @Test
    fun wrapAndUnwrapDek_withCorrectSecretSucceeds() {
        val dek = randomProvider.nextBytes(32)
        val wrapped = keyWrapping.wrapDek(
            dek = dek,
            secret = "master-passphrase-123".toCharArray(),
            domainAad = KeyWrapping.AAD_PASSWORD_WRAP
        )

        val unwrapped = keyWrapping.unwrapDek(
            record = wrapped,
            secret = "master-passphrase-123".toCharArray(),
            domainAad = KeyWrapping.AAD_PASSWORD_WRAP
        )

        assertTrue(unwrapped is AppResult.Success)
        assertArrayEquals(dek, (unwrapped as AppResult.Success).value)
    }

    @Test
    fun unwrapDek_withWrongSecretFails() {
        val dek = randomProvider.nextBytes(32)
        val wrapped = keyWrapping.wrapDek(
            dek = dek,
            secret = "master-passphrase-123".toCharArray(),
            domainAad = KeyWrapping.AAD_PASSWORD_WRAP
        )

        val unwrapped = keyWrapping.unwrapDek(
            record = wrapped,
            secret = "wrong-passphrase-999".toCharArray(),
            domainAad = KeyWrapping.AAD_PASSWORD_WRAP
        )

        assertTrue(unwrapped is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (unwrapped as AppResult.Failure).error)
    }

    @Test
    fun unwrapDek_withWrongDomainAadFails() {
        val dek = randomProvider.nextBytes(32)
        val wrapped = keyWrapping.wrapDek(
            dek = dek,
            secret = "master-passphrase-123".toCharArray(),
            domainAad = KeyWrapping.AAD_PASSWORD_WRAP
        )

        val unwrapped = keyWrapping.unwrapDek(
            record = wrapped,
            secret = "master-passphrase-123".toCharArray(),
            domainAad = KeyWrapping.AAD_RECOVERY_WRAP
        )

        assertTrue(unwrapped is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (unwrapped as AppResult.Failure).error)
    }

    @Test
    fun unwrapDek_withInvalidPlaintextLengthFails() {
        val secret = "master-passphrase-123".toCharArray()
        val salt = randomProvider.nextBytes(KeyDerivation.SALT_SIZE_BYTES)
        val wrappingKey = KeyDerivation().deriveKey(
            secret = secret,
            salt = salt,
            iterations = 10_000
        )
        val crypto = AesGcmCryptoService(randomProvider)
        val invalidDekPayload = crypto.encrypt(
            key = wrappingKey,
            plaintext = ByteArray(16) { 5 },
            associatedData = KeyWrapping.AAD_PASSWORD_WRAP
        )
        val encoder = Base64.getEncoder()
        val forgedRecord = WrappedKeyRecord(
            wrappedKeyBase64 = encoder.encodeToString(invalidDekPayload.ciphertext),
            nonceBase64 = encoder.encodeToString(invalidDekPayload.nonce),
            kdfParams = KdfParams(
                iterations = 10_000,
                saltBase64 = encoder.encodeToString(salt)
            ),
            cryptoVersion = invalidDekPayload.cryptoVersion
        )

        val unwrapped = keyWrapping.unwrapDek(
            record = forgedRecord,
            secret = secret,
            domainAad = KeyWrapping.AAD_PASSWORD_WRAP
        )

        assertTrue(unwrapped is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (unwrapped as AppResult.Failure).error)
    }
}
