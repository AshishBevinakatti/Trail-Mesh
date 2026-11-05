package com.example.mini_project.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.mini_project.domain.model.SosIncident
import com.example.mini_project.security.TrekInvites
import com.example.mini_project.security.TrekKeyStore
import com.example.mini_project.domain.model.Message
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class AppTheme(val storageKey: String, val displayName: String) {
    SYSTEM("system", "System Default"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark (Forest)");

    companion object {
        fun fromStorage(value: String?): AppTheme = when (value?.lowercase()) {
            "dark", "forest" -> DARK
            "light" -> LIGHT
            "system" -> SYSTEM
            else -> SYSTEM
        }
    }
}

class UserPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val trekKeys = TrekKeyStore(context)

    private val _nodeIdFlow = MutableStateFlow(getNodeId())
    val nodeIdFlow: StateFlow<String> = _nodeIdFlow.asStateFlow()

    private val _displayNameFlow = MutableStateFlow(getDisplayName())
    val displayNameFlow: StateFlow<String> = _displayNameFlow.asStateFlow()

    private val _activeTrekIdFlow = MutableStateFlow(getActiveTrekId())
    val activeTrekIdFlow: StateFlow<String?> = _activeTrekIdFlow.asStateFlow()

    private val _activeTrekNameFlow = MutableStateFlow(getActiveTrekName())
    val activeTrekNameFlow: StateFlow<String?> = _activeTrekNameFlow.asStateFlow()

    private val _sosAckTimeoutFlow = MutableStateFlow(getSosAckTimeoutMs())
    val sosAckTimeoutFlow: StateFlow<Long> = _sosAckTimeoutFlow.asStateFlow()

    private val _appThemeFlow = MutableStateFlow(getAppTheme())
    val appThemeFlow: StateFlow<AppTheme> = _appThemeFlow.asStateFlow()

    private val _encryptionEnabledFlow = MutableStateFlow(isEncryptionEnabled())
    val encryptionEnabledFlow: StateFlow<Boolean> = _encryptionEnabledFlow.asStateFlow()

    companion object {
        private const val PREFS_NAME = "trailmesh_prefs"
        private const val KEY_NODE_ID = "key_node_id"
        private const val KEY_DISPLAY_NAME = "key_display_name"
        private const val KEY_ACTIVE_TREK_ID = "key_active_trek_id"
        private const val KEY_ACTIVE_TREK_NAME = "key_active_trek_name"
        private const val KEY_IS_SOS_ACTIVE = "key_is_sos_active"
        private const val KEY_TREK_PASSKEY = "key_trek_passkey"
        private const val KEY_SOS_ACK_TIMEOUT = "key_sos_ack_timeout_ms"
        private const val KEY_APP_THEME = "key_app_theme"
        private const val KEY_SECURITY_ENCRYPTION_ENABLED = "key_security_encryption_enabled"

        const val DEFAULT_GENERAL_TREK_KEY = "TrailMesh-General-Default-Passkey-2026"
    }

    fun getNodeId(): String {
        var id = prefs.getString(KEY_NODE_ID, null)
        if (id.isNullOrBlank()) {
            // Generate a compact 6-character hex ID: "TM-" + 3 hex chars e.g. "TM-A4F"
            val randomUuid = UUID.randomUUID().toString().replace("-", "").take(3).uppercase()
            id = "TM-$randomUuid"
            prefs.edit().putString(KEY_NODE_ID, id).apply()
        } else if (id.length > 6) {
            // Normalize legacy 11-char IDs to 6 chars for complete parity with BLE beacon payload
            id = id.take(6)
            prefs.edit().putString(KEY_NODE_ID, id).apply()
        }
        return id
    }

    fun getDisplayName(): String {
        val suffix = getNodeId().removePrefix("TM-").takeLast(3)
        return prefs.getString(KEY_DISPLAY_NAME, "Trekker-$suffix") ?: "Trekker"
    }

    fun setDisplayName(name: String) {
        prefs.edit().putString(KEY_DISPLAY_NAME, name.trim()).apply()
        _displayNameFlow.value = name.trim()
    }

    fun getActiveTrekId(): String? {
        return prefs.getString(KEY_ACTIVE_TREK_ID, null)
    }

    fun getActiveTrekName(): String? {
        return prefs.getString(KEY_ACTIVE_TREK_NAME, null)
    }

    fun setActiveTrek(trekId: String?, trekName: String?) {
        prefs.edit()
            .putString(KEY_ACTIVE_TREK_ID, trekId)
            .putString(KEY_ACTIVE_TREK_NAME, trekName)
            .apply()
        _activeTrekIdFlow.value = trekId
        _activeTrekNameFlow.value = trekName
    }

    /**
     * Leaving keeps the per-trek key so old trek messages remain readable when
     * the archived trek is reopened. History is never erased here.
     */
    fun clearActiveTrek() {
        setActiveTrek(null, null)
    }

    /** Key for the active trek. Kept for legacy call sites. */
    fun getTrekPasskey(): String? = getTrekPasskey(getActiveTrekId())

    fun getTrekPasskey(trekId: String?): String? {
        val id = if (trekId.isNullOrBlank() || Message.isGeneralTrek(trekId)) {
            Message.GENERAL_TREK_ID
        } else {
            trekId.trim()
        }
        val stored = trekKeys.getTrekKey(id)
        if (!stored.isNullOrBlank()) {
            return stored
        }
        // General Trek encryption keys are guaranteed to be present so encryption never fails silently
        if (id == Message.GENERAL_TREK_ID) {
            val key = DEFAULT_GENERAL_TREK_KEY
            trekKeys.putTrekKey(id, key)
            return key
        }
        return migrateLegacyPasskey(id)
    }

    fun setTrekPasskey(passkey: String?) {
        setTrekPasskey(passkey, getActiveTrekId())
    }

    fun setTrekPasskey(passkey: String?, trekId: String?) {
        val id = if (trekId.isNullOrBlank() || Message.isGeneralTrek(trekId)) {
            Message.GENERAL_TREK_ID
        } else {
            trekId.trim()
        }
        if (passkey.isNullOrBlank() || TrekInvites.isLegacyPlaceholder(passkey)) {
            trekKeys.removeTrekKey(id)
        } else {
            trekKeys.putTrekKey(id, passkey)
        }
        // The plaintext prefs copy is never left behind after a migration.
        prefs.edit().remove(KEY_TREK_PASSKEY).apply()
    }

    fun hasTrekKey(trekId: String): Boolean {
        val id = if (Message.isGeneralTrek(trekId)) Message.GENERAL_TREK_ID else trekId.trim()
        return trekKeys.hasTrekKey(id)
    }

    fun clearTrekKey(trekId: String) {
        val id = if (Message.isGeneralTrek(trekId)) Message.GENERAL_TREK_ID else trekId.trim()
        trekKeys.removeTrekKey(id)
    }

    /** One-time migration of the legacy plaintext key to Keystore storage. */
    private fun migrateLegacyPasskey(trekId: String?): String? {
        val legacy = prefs.getString(KEY_TREK_PASSKEY, null)
        if (legacy.isNullOrBlank() || TrekInvites.isLegacyPlaceholder(legacy)) {
            prefs.edit().remove(KEY_TREK_PASSKEY).apply()
            return null
        }
        val targetId = if (trekId.isNullOrBlank() || Message.isGeneralTrek(trekId)) {
            Message.GENERAL_TREK_ID
        } else {
            trekId.trim()
        }
        trekKeys.putTrekKey(targetId, legacy)
        prefs.edit().remove(KEY_TREK_PASSKEY).apply()
        return legacy
    }

    fun getAppTheme(): AppTheme {
        val value = prefs.getString(KEY_APP_THEME, AppTheme.SYSTEM.storageKey)
        return AppTheme.fromStorage(value)
    }

    fun setAppTheme(theme: AppTheme) {
        prefs.edit().putString(KEY_APP_THEME, theme.storageKey).apply()
        _appThemeFlow.value = theme
    }

    fun isEncryptionEnabled(): Boolean {
        return prefs.getBoolean(KEY_SECURITY_ENCRYPTION_ENABLED, true)
    }

    fun setEncryptionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SECURITY_ENCRYPTION_ENABLED, enabled).apply()
        _encryptionEnabledFlow.value = enabled
    }

    fun isSosActive(): Boolean {
        return prefs.getBoolean(KEY_IS_SOS_ACTIVE, false)
    }

    fun setSosActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_IS_SOS_ACTIVE, active).apply()
    }

    fun getSosAckTimeoutMs(): Long {
        val stored = prefs.getLong(KEY_SOS_ACK_TIMEOUT, SosIncident.DEFAULT_ACK_TIMEOUT_MS)
        return stored.coerceIn(SosIncident.MIN_ACK_TIMEOUT_MS, SosIncident.MAX_ACK_TIMEOUT_MS)
    }

    fun setSosAckTimeoutMs(timeoutMs: Long) {
        val clamped = timeoutMs.coerceIn(
            SosIncident.MIN_ACK_TIMEOUT_MS,
            SosIncident.MAX_ACK_TIMEOUT_MS
        )
        prefs.edit().putLong(KEY_SOS_ACK_TIMEOUT, clamped).apply()
        _sosAckTimeoutFlow.value = clamped
    }
}
