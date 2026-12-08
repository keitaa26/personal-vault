package com.personalvault.app.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class KeyDerivationTest {

    private val keyDerivation = KeyDerivation()
    private val hkdf = HkdfSubkeyDeriver()

    @Test
    fun deriveKey_sameInputsProduceDeterministicOutput() {
        val salt = ByteArray(16) { it.toByte() }
        val first = keyDerivation.deriveKey("correct-horse-battery".toCharArray(), salt, 10_000)
        val second = keyDerivation.deriveKey("correct-horse-battery".toCharArray(), salt, 10_000)

        assertEquals(32, first.size)
        assertArrayEquals(first, second)
    }

    @Test
    fun deriveKey_differentSaltsProduceDifferentKeys() {
        val salt1 = ByteArray(16) { 1 }
        val salt2 = ByteArray(16) { 2 }
        val first = keyDerivation.deriveKey("correct-horse-battery".toCharArray(), salt1, 10_000)
        val second = keyDerivation.deriveKey("correct-horse-battery".toCharArray(), salt2, 10_000)

        assertFalse(first.contentEquals(second))
    }

    @Test
    fun deriveKey_normalizesUnicodeToNfcConsistently() {
        val salt = ByteArray(16) { 7 }
        // "cafe" + combining acute accent (NFD) vs precomposed e-acute (NFC)
        val nfd = "cafe\u0301-passphrase".toCharArray()
        val nfc = "caf\u00e9-passphrase".toCharArray()

        val keyNfd = keyDerivation.deriveKey(nfd, salt, 10_000)
        val keyNfc = keyDerivation.deriveKey(nfc, salt, 10_000)

        assertArrayEquals(keyNfd, keyNfc)
    }

    @Test
    fun hkdfSubkeyDeriver_separatesDomains() {
        val dek = ByteArray(32) { (it + 1).toByte() }
        val dbKey = hkdf.deriveDatabaseKey(dek)
        val fieldKey = hkdf.deriveFieldKey(dek)
        val docKey = hkdf.deriveDocumentKey(dek)

        assertEquals(32, dbKey.size)
        assertEquals(32, fieldKey.size)
        assertEquals(32, docKey.size)
        assertFalse(dbKey.contentEquals(fieldKey))
        assertFalse(dbKey.contentEquals(docKey))
        assertFalse(fieldKey.contentEquals(docKey))
        assertFalse(dbKey.contentEquals(dek))
    }

    @Test
    fun deriveKey_rejectsIterationsBelowMinimumAndAboveMaximum() {
        val salt = ByteArray(16) { 9 }
        try {
            keyDerivation.deriveKey("correct-horse-battery".toCharArray(), salt, KeyDerivation.MIN_ITERATIONS - 1)
            fail("Expected IllegalArgumentException for iterations below minimum.")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        try {
            keyDerivation.deriveKey("correct-horse-battery".toCharArray(), salt, KeyDerivation.MAX_ITERATIONS + 1)
            fail("Expected IllegalArgumentException for iterations above maximum.")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }
}
