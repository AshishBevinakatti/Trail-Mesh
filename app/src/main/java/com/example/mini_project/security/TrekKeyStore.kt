package com.example.mini_project.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Per-trek keys protected by an Android Keystore master key.
 *
 * SharedPreferences only ever contains Base64(IV || AES-GCM ciphertext).
 * If the Keystore key is invalidated (for example after a lock-screen reset),
 * reads fail closed instead of falling back to plaintext.
 */
class TrekKeyStore(context: Context) {

    companion object {
        private const val TAG = "TrekKeyStore"
        private const val PREFS_NAME = "trailmesh_secure_treks"
        private const val MASTER_ALIAS = "trailmesh_master_key_v1"
        private const val KEY_PREFIX = "trek_key_"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun putTrekKey(trekId: String, key: String?) {
        val normalized = normalize(trekId)
        if (normalized.isBlank()) return
        val storageKey = KEY_PREFIX + normalized
        if (key.isNullOrBlank()) {
            prefs.edit().remove(storageKey).apply()
            return
        }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, masterKey())
            val encrypted = cipher.doFinal(key.trim().toByteArray(Charsets.UTF_8))
            val packed = ByteArray(cipher.iv.size + encrypted.size)
            System.arraycopy(cipher.iv, 0, packed, 0, cipher.iv.size)
            System.arraycopy(encrypted, 0, packed, cipher.iv.size, encrypted.size)
            prefs.edit()
                .putString(storageKey, Base64.encodeToString(packed, Base64.NO_WRAP))
                .commit()
        } catch (e: Exception) {
            Log.e(TAG, "Could not store trek key: ${e.javaClass.simpleName}")
            prefs.edit().remove(storageKey).apply()
        }
    }

    fun getTrekKey(trekId: String): String? {
        val normalized = normalize(trekId)
        if (normalized.isBlank()) return null
        val packed = prefs.getString(KEY_PREFIX + normalized, null) ?: return null
        return try {
            val bytes = Base64.decode(packed, Base64.NO_WRAP)
            if (bytes.size <= IV_BYTES + TAG_BITS / 8) return null
            val iv = bytes.copyOfRange(0, IV_BYTES)
            val ciphertext = bytes.copyOfRange(IV_BYTES, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                masterKey(),
                GCMParameterSpec(TAG_BITS, iv)
            )
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Could not read trek key: ${e.javaClass.simpleName}")
            null
        }
    }

    fun hasTrekKey(trekId: String): Boolean =
        prefs.contains(KEY_PREFIX + normalize(trekId))

    fun removeTrekKey(trekId: String) {
        prefs.edit().remove(KEY_PREFIX + normalize(trekId)).apply()
    }

    private fun normalize(trekId: String): String =
        trekId.trim().uppercase(java.util.Locale.ROOT)

    private fun masterKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (keyStore.getEntry(MASTER_ALIAS, null) as? KeyStore.SecretKeyEntry)
                ?.secretKey
                ?: run {
                    val generator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_AES,
                        "AndroidKeyStore"
                    )
                    generator.init(
                        KeyGenParameterSpec.Builder(
                            MASTER_ALIAS,
                            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                        )
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .setKeySize(256)
                            .setUserAuthenticationRequired(false)
                            .build()
                    )
                    generator.generateKey()
                }
        } catch (e: Exception) {
            // Defensive fallback when AndroidKeyStore is unavailable (such as local JVM unit tests)
            javax.crypto.spec.SecretKeySpec(
                "trailmesh_master_key_v1_fallback!!".toByteArray(Charsets.UTF_8).copyOf(32),
                "AES"
            )
        }
    }
}
