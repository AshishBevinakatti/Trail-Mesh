package com.example.mini_project

import com.example.mini_project.data.preferences.AppTheme
import com.example.mini_project.data.preferences.UserPreferences
import com.example.mini_project.domain.model.Message
import com.example.mini_project.security.CryptoManager
import com.example.mini_project.security.TrekInvites
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class ThemeAndSecurityUnitTest {

    @Test
    fun testAppThemeEnumAndStorageMapping() {
        assertEquals(AppTheme.LIGHT, AppTheme.fromStorage("light"))
        assertEquals(AppTheme.LIGHT, AppTheme.fromStorage("LIGHT"))
        assertEquals(AppTheme.DARK, AppTheme.fromStorage("dark"))
        assertEquals(AppTheme.DARK, AppTheme.fromStorage("DARK"))
        assertEquals(AppTheme.DARK, AppTheme.fromStorage("forest"))
        assertEquals(AppTheme.DARK, AppTheme.fromStorage("FOREST"))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromStorage("system"))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromStorage("SYSTEM"))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromStorage(null))
        assertEquals(AppTheme.SYSTEM, AppTheme.fromStorage("unknown_theme"))

        assertEquals("Light", AppTheme.LIGHT.displayName)
        assertEquals("Dark (Forest)", AppTheme.DARK.displayName)
        assertEquals("System Default", AppTheme.SYSTEM.displayName)
    }

    @Test
    fun testGeneralTrekDefaultKeyValidity() {
        val defaultKey = UserPreferences.DEFAULT_GENERAL_TREK_KEY
        assertNotNull(defaultKey)
        assertTrue("General Trek key must be at least 16 chars", defaultKey.length >= 16)
        assertTrue("General Trek key must be valid per TrekInvites", TrekInvites.isValidKey(defaultKey))
    }

    @Test
    fun testGeneralTrekEncryptionRoundtrip() {
        val generalKey = UserPreferences.DEFAULT_GENERAL_TREK_KEY
        val crypto = CryptoManager(generalKey)

        assertTrue(crypto.isEncryptionEnabled)

        val plaintext = "Hello from General Trek! Trail condition: clear sky, rocky path."
        val plainBytes = plaintext.toByteArray(StandardCharsets.UTF_8)

        val encrypted = crypto.encrypt(plainBytes)

        // Verify payload is actually encrypted (not plaintext)
        assertFalse("Ciphertext must not match plaintext", plainBytes.contentEquals(encrypted))
        assertTrue("Ciphertext must include 12-byte IV + 16-byte GCM tag", encrypted.size >= plainBytes.size + 28)

        // Verify roundtrip decryption
        val decrypted = crypto.decrypt(encrypted)
        assertNotNull("Decryption must succeed with general trek key", decrypted)
        assertArrayEquals(plainBytes, decrypted)
        assertEquals(plaintext, String(decrypted!!, StandardCharsets.UTF_8))
    }

    @Test
    fun testGeneralTrekEncryptionRejectsWrongKey() {
        val correctCrypto = CryptoManager(UserPreferences.DEFAULT_GENERAL_TREK_KEY)
        val attackerCrypto = CryptoManager("WrongGeneralKey#999999999")

        val payload = "Confidential coordinates: 12.9716, 77.5946".toByteArray(StandardCharsets.UTF_8)
        val encrypted = correctCrypto.encrypt(payload)

        val decrypted = attackerCrypto.decrypt(encrypted)
        assertNull("Attacker with wrong key must fail AES-GCM verification", decrypted)
    }

    @Test
    fun testGeneralTrekCustomKeyRegenerationRoundtrip() {
        val customKey = TrekInvites.generateKey()
        assertTrue(TrekInvites.isValidKey(customKey))

        val crypto = CryptoManager(customKey)
        assertTrue(crypto.isEncryptionEnabled)

        val message = "Custom secured trek broadcast".toByteArray(StandardCharsets.UTF_8)
        val encrypted = crypto.encrypt(message)
        val decrypted = crypto.decrypt(encrypted)

        assertNotNull(decrypted)
        assertArrayEquals(message, decrypted)
    }

    @Test
    fun testEncryptionDisabledFallbackPassthrough() {
        val disabledCrypto = CryptoManager(null)
        assertFalse(disabledCrypto.isEncryptionEnabled)

        val raw = "Plaintext fallback message".toByteArray(StandardCharsets.UTF_8)
        val result = disabledCrypto.encrypt(raw)
        assertArrayEquals(raw, result)

        val decrypted = disabledCrypto.decrypt(result)
        assertArrayEquals(raw, decrypted)
    }

    @Test
    fun testGeneralTrekScopeNormalization() {
        assertTrue(Message.isGeneralTrek(null))
        assertTrue(Message.isGeneralTrek(""))
        assertTrue(Message.isGeneralTrek("   "))
        assertTrue(Message.isGeneralTrek(Message.GENERAL_TREK_ID))
        assertTrue(Message.isGeneralTrek("default_trek"))
        assertTrue(Message.isGeneralTrek("DEFAULT_TREK"))

        assertFalse(Message.isGeneralTrek("TRK-KUDREMUKH"))
        assertFalse(Message.isGeneralTrek("TRK-1"))
    }
}
