package com.example.mini_project.security

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * CryptoManager provides end-to-end payload encryption and integrity authentication
 * for the TrailMesh network using AES-GCM (Galois/Counter Mode).
 *
 * Keys are deterministically derived from the trek-specific passkey using SHA-256,
 * ensuring that only trekkers with the shared trek passkey can read message payloads.
 *
 * Format of encrypted payload:
 * [12-byte IV/Nonce] + [Ciphertext + 16-byte GCM Authentication Tag]
 */
class CryptoManager(private val trekPasskey: String? = null) {

    companion object {
        private const val ALGORITHM = "AES"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12 // 96-bit IV recommended for GCM
        private const val GCM_TAG_LENGTH = 128 // 128-bit authentication tag

        /**
         * Derive a 128-bit or 256-bit AES key from a human-readable trek passkey.
         */
        fun deriveKey(passkey: String): SecretKeySpec {
            val digest = MessageDigest.getInstance("SHA-256")
            val keyBytes = digest.digest(passkey.toByteArray(Charsets.UTF_8))
            return SecretKeySpec(keyBytes, 0, 16, ALGORITHM) // 128-bit AES key
        }
    }

    private val secureRandom = SecureRandom()
    private val secretKey: SecretKeySpec? = if (!trekPasskey.isNullOrBlank()) {
        deriveKey(trekPasskey)
    } else {
        null
    }

    val isEncryptionEnabled: Boolean get() = secretKey != null

    /**
     * Encrypt a plaintext byte array using AES-128-GCM.
     * If no trek passkey is set, returns the plaintext unmodified.
     */
    fun encrypt(plaintext: ByteArray): ByteArray {
        val key = secretKey ?: return plaintext

        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.ENCRYPT_MODE, key, spec)

        val ciphertext = cipher.doFinal(plaintext)

        // Prepend IV to ciphertext
        val byteBuffer = ByteBuffer.allocate(iv.size + ciphertext.size)
        byteBuffer.put(iv)
        byteBuffer.put(ciphertext)
        return byteBuffer.array()
    }

    /**
     * Decrypt a ciphertext byte array using AES-128-GCM.
     * Extracts the IV from the first 12 bytes and validates the GCM authentication tag.
     * Throws an exception or returns null if tag verification fails or passkey is invalid.
     */
    fun decrypt(encryptedData: ByteArray): ByteArray? {
        val key = secretKey ?: return encryptedData
        if (encryptedData.size < GCM_IV_LENGTH + 16) {
            return null // Insufficient length for IV + GCM tag
        }

        return try {
            val iv = ByteArray(GCM_IV_LENGTH)
            System.arraycopy(encryptedData, 0, iv, 0, GCM_IV_LENGTH)

            val ciphertextLength = encryptedData.size - GCM_IV_LENGTH
            val ciphertext = ByteArray(ciphertextLength)
            System.arraycopy(encryptedData, GCM_IV_LENGTH, ciphertext, 0, ciphertextLength)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)

            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            // Authentication failure or wrong key
            null
        }
    }

    /**
     * Compute a compact 4-byte authentication token for verifying trek membership.
     */
    fun computeTrekAuthToken(trekId: String): ByteArray {
        val input = "$trekId:${trekPasskey ?: "DEFAULT"}"
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(input.toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)
    }
}
