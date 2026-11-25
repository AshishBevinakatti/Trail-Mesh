package com.example.mini_project.security

import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

/**
 * Pure invite-code codec. The key is generated locally and carried inside the
 * invite string; nothing secret is ever written to logs or the treks table.
 *
 * Format: TM1|<TREK_ID>|<BASE64URL_KEY>
 */
object TrekInvites {

    const val PREFIX = "TM1"
    private const val SEPARATOR = "|"
    private const val KEY_BYTES = 24
    private const val MIN_KEY_LENGTH = 16
    private const val MAX_KEY_LENGTH = 128
    private const val MAX_TREK_ID_LENGTH = 12
    private const val LEGACY_PLACEHOLDER = "INVITE"

    private val random = SecureRandom()
    private val trekIdPattern = Regex("^[A-Z0-9][A-Z0-9-]{2,11}$")

    data class ParsedInvite(val trekId: String, val key: String)

    /** Cryptographically strong, URL-safe key (32 characters for 24 bytes). */
    fun generateKey(): String {
        val bytes = ByteArray(KEY_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun createInvite(trekId: String, key: String): String {
        val id = normalizeTrekId(trekId)
        val cleanKey = key.trim()
        require(isValidTrekId(id)) { "Invalid trek ID" }
        require(isValidKey(cleanKey)) { "Invalid trek key" }
        return "$PREFIX$SEPARATOR$id$SEPARATOR$cleanKey"
    }

    /**
     * Accepts a full invite or a bare Trek ID. A bare ID is only valid for an
     * open trek; callers are responsible for rejecting it when a key is
     * required. The literal legacy placeholder "INVITE" is never a key.
     */
    fun parse(raw: String): ParsedInvite? {
        val value = raw.trim()
        if (value.isBlank()) return null

        val parts = value.split(SEPARATOR)
        if (parts.size == 3 && parts[0].equals(PREFIX, ignoreCase = true)) {
            val trekId = normalizeTrekId(parts[1])
            val key = parts[2].trim()
            if (!isValidTrekId(trekId) || !isValidKey(key)) return null
            return ParsedInvite(trekId, key)
        }

        val trekId = normalizeTrekId(value)
        if (!isValidTrekId(trekId)) return null
        return ParsedInvite(trekId, "")
    }

    fun parseInvite(raw: String): ParsedInvite? {
        val parsed = parse(raw) ?: return null
        return parsed.takeIf { it.key.isNotBlank() }
    }

    fun normalizeTrekId(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).take(MAX_TREK_ID_LENGTH)

    fun isValidTrekId(trekId: String): Boolean =
        trekId.isNotBlank() &&
            trekId.length <= MAX_TREK_ID_LENGTH &&
            trekIdPattern.matches(trekId)

    fun isValidKey(key: String): Boolean {
        val clean = key.trim()
        if (clean.length !in MIN_KEY_LENGTH..MAX_KEY_LENGTH) return false
        if (clean.equals(LEGACY_PLACEHOLDER, ignoreCase = true)) return false
        return clean.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '+' || it == '/' || it == '=' }
    }

    fun isLegacyPlaceholder(key: String?): Boolean =
        key?.trim()?.equals(LEGACY_PLACEHOLDER, ignoreCase = true) == true
}
