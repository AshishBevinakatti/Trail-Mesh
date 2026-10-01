package com.example.mini_project

import com.example.mini_project.security.CryptoManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class CryptoManagerUnitTest {

    @Test
    fun testEncryptionAndDecryptionRoundtrip() {
        val passkey = "SecretMountainPass#2026"
        val crypto = CryptoManager(passkey)
        assertTrue(crypto.isEncryptionEnabled)

        val originalText = "Meet at base camp 3 by 17:00 HRS. Ridge path blocked by landslide."
        val originalBytes = originalText.toByteArray(StandardCharsets.UTF_8)

        val encrypted = crypto.encrypt(originalBytes)

        // Ciphertext should not match plaintext
        assertFalse(originalBytes.contentEquals(encrypted))
        assertTrue(encrypted.size > originalBytes.size) // Includes 12-byte IV + 16-byte GCM tag

        val decrypted = crypto.decrypt(encrypted)
        assertNotNull(decrypted)
        assertArrayEquals(originalBytes, decrypted)
        assertEquals(originalText, String(decrypted!!, StandardCharsets.UTF_8))
    }

    @Test
    fun testDecryptionFailsWithWrongPasskey() {
        val cryptoSender = CryptoManager("CorrectPasskey123")
        val cryptoAttacker = CryptoManager("WrongPasskey456")

        val message = "Coordinates: 27.9881 N, 86.9250 E".toByteArray(StandardCharsets.UTF_8)
        val encrypted = cryptoSender.encrypt(message)

        val decrypted = cryptoAttacker.decrypt(encrypted)
        // Decryption must fail and return null due to AES-GCM tag mismatch
        assertNull(decrypted)
    }

    @Test
    fun testCiphertextTamperingDetectedByGcmTag() {
        val crypto = CryptoManager("TrekKey#99")
        val original = "Weather clear, moving to ridge".toByteArray(StandardCharsets.UTF_8)

        val encrypted = crypto.encrypt(original)

        // Tamper with a byte in the middle of ciphertext
        val tampered = encrypted.clone()
        val tamperIndex = 15 // Within ciphertext
        tampered[tamperIndex] = (tampered[tamperIndex] + 1).toByte()

        val decrypted = crypto.decrypt(tampered)
        // Must reject tampered data
        assertNull(decrypted)
    }

    @Test
    fun testIvTamperingDetected() {
        val crypto = CryptoManager("TrekKey#99")
        val original = "Beacon pulse".toByteArray(StandardCharsets.UTF_8)

        val encrypted = crypto.encrypt(original)

        // Tamper with a byte in the IV (first 12 bytes)
        val tampered = encrypted.clone()
        tampered[2] = (tampered[2] + 1).toByte()

        val decrypted = crypto.decrypt(tampered)
        assertNull(decrypted)
    }

    @Test
    fun testPasskeyNullFallbackPassthrough() {
        val crypto = CryptoManager(null)
        assertFalse(crypto.isEncryptionEnabled)

        val original = "Open communication".toByteArray(StandardCharsets.UTF_8)
        val encrypted = crypto.encrypt(original)
        assertArrayEquals(original, encrypted)

        val decrypted = crypto.decrypt(encrypted)
        assertArrayEquals(original, decrypted)
    }

    @Test
    fun testTrekAuthTokenConsistency() {
        val crypto1 = CryptoManager("SharedSecret")
        val crypto2 = CryptoManager("SharedSecret")
        val cryptoDifferent = CryptoManager("DifferentSecret")

        val token1 = crypto1.computeTrekAuthToken("TRK_EVEREST")
        val token2 = crypto2.computeTrekAuthToken("TRK_EVEREST")
        val tokenDiff = cryptoDifferent.computeTrekAuthToken("TRK_EVEREST")

        assertEquals(4, token1.size)
        assertArrayEquals(token1, token2)
        assertFalse(token1.contentEquals(tokenDiff))
    }
}
