package com.example.mini_project.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.mini_project.domain.model.SosIncident
import com.example.mini_project.security.TrekInvites
import com.example.mini_project.security.TrekKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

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

    private val _locationSharingEnabledFlow = MutableStateFlow(isLocationSharingEnabled())
    val locationSharingEnabledFlow: StateFlow<Boolean> =
        _locationSharingEnabledFlow.asStateFlow()

    companion object {
        private const val PREFS_NAME = "trailmesh_prefs"
        private const val KEY_NODE_ID = "key_node_id"
        private const val KEY_DISPLAY_NAME = "key_display_name"
        private const val KEY_ACTIVE_TREK_ID = "key_active_trek_id"
        private const val KEY_ACTIVE_TREK_NAME = "key_active_trek_name"
        private const val KEY_IS_SOS_ACTIVE = "key_is_sos_active"
        private const val KEY_TREK_PASSKEY = "key_trek_passkey"
        private const val KEY_SOS_ACK_TIMEOUT = "key_sos_ack_timeout_ms"
        private const val KEY_LOCATION_SHARING = "key_location_sharing"
    }

    fun getNodeId(): String {
        var id = try {
            prefs.getString(KEY_NODE_ID, null)
        } catch (e: Exception) {
            null
        }
        if (id.isNullOrBlank()) {
            // Generate a compact 6-character hex ID: "TM-" + 3 hex chars e.g. "TM-A4F"
            val randomUuid = UUID.randomUUID().toString().replace("-", "").take(3).uppercase()
            id = "TM-$randomUuid"
            try {
                prefs.edit().putString(KEY_NODE_ID, id).apply()
            } catch (e: Exception) {
                // Ignore persistence failure
            }
        } else if (id.length > 6) {
            // Normalize legacy 11-char IDs to 6 chars for complete parity with BLE beacon payload
            id = id.take(6)
            try {
                prefs.edit().putString(KEY_NODE_ID, id).apply()
            } catch (e: Exception) {
                // Ignore persistence failure
            }
        }
        return id
    }

    fun getDisplayName(): String {
        return try {
            val suffix = getNodeId().removePrefix("TM-").takeLast(3)
            prefs.getString(KEY_DISPLAY_NAME, "Trekker-$suffix") ?: "Trekker"
        } catch (e: Exception) {
            "Trekker"
        }
    }

    fun setDisplayName(name: String) {
        try {
            prefs.edit().putString(KEY_DISPLAY_NAME, name.trim()).apply()
        } catch (e: Exception) {
            // Ignore persistence failure
        }
        _displayNameFlow.value = name.trim()
    }

    fun getActiveTrekId(): String? {
        return try {
            prefs.getString(KEY_ACTIVE_TREK_ID, null)
        } catch (e: Exception) {
            null
        }
    }

    fun getActiveTrekName(): String? {
        return try {
            prefs.getString(KEY_ACTIVE_TREK_NAME, null)
        } catch (e: Exception) {
            null
        }
    }

    fun setActiveTrek(trekId: String?, trekName: String?) {
        try {
            prefs.edit()
                .putString(KEY_ACTIVE_TREK_ID, trekId)
                .putString(KEY_ACTIVE_TREK_NAME, trekName)
                .apply()
        } catch (e: Exception) {
            // Ignore persistence failure
        }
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
        val id = trekId?.trim()?.takeIf { it.isNotBlank() }
        if (id != null) {
            trekKeys.getTrekKey(id)?.let { return it }
        }
        return migrateLegacyPasskey(id)
    }

    fun setTrekPasskey(passkey: String?) {
        setTrekPasskey(passkey, getActiveTrekId())
    }

    fun setTrekPasskey(passkey: String?, trekId: String?) {
        val id = trekId?.trim()?.takeIf { it.isNotBlank() }
        if (id == null) {
            prefs.edit().remove(KEY_TREK_PASSKEY).apply()
            return
        }
        if (passkey.isNullOrBlank() || TrekInvites.isLegacyPlaceholder(passkey)) {
            trekKeys.removeTrekKey(id)
        } else {
            trekKeys.putTrekKey(id, passkey)
        }
        // The plaintext prefs copy is never left behind after a migration.
        prefs.edit().remove(KEY_TREK_PASSKEY).apply()
    }

    fun hasTrekKey(trekId: String): Boolean = trekKeys.hasTrekKey(trekId)

    fun clearTrekKey(trekId: String) {
        trekKeys.removeTrekKey(trekId)
    }

    /** One-time migration of the legacy plaintext key to Keystore storage. */
    private fun migrateLegacyPasskey(trekId: String?): String? {
        val legacy = prefs.getString(KEY_TREK_PASSKEY, null)
        if (legacy.isNullOrBlank() || TrekInvites.isLegacyPlaceholder(legacy)) {
            prefs.edit().remove(KEY_TREK_PASSKEY).apply()
            return null
        }
        if (trekId == null) return legacy
        trekKeys.putTrekKey(trekId, legacy)
        prefs.edit().remove(KEY_TREK_PASSKEY).apply()
        return legacy
    }

    fun isLocationSharingEnabled(): Boolean =
        try {
            prefs.getBoolean(KEY_LOCATION_SHARING, false)
        } catch (e: Exception) {
            false
        }

    fun setLocationSharingEnabled(enabled: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_LOCATION_SHARING, enabled).apply()
        } catch (e: Exception) {
            // Ignore persistence failure
        }
        _locationSharingEnabledFlow.value = enabled
    }

    fun isSosActive(): Boolean {
        return try {
            prefs.getBoolean(KEY_IS_SOS_ACTIVE, false)
        } catch (e: Exception) {
            false
        }
    }

    fun setSosActive(active: Boolean) {
        try {
            prefs.edit().putBoolean(KEY_IS_SOS_ACTIVE, active).apply()
        } catch (e: Exception) {
            // Ignore persistence failure
        }
    }

    fun getSosAckTimeoutMs(): Long {
        val stored = try {
            prefs.getLong(KEY_SOS_ACK_TIMEOUT, SosIncident.DEFAULT_ACK_TIMEOUT_MS)
        } catch (e: Exception) {
            SosIncident.DEFAULT_ACK_TIMEOUT_MS
        }
        return stored.coerceIn(SosIncident.MIN_ACK_TIMEOUT_MS, SosIncident.MAX_ACK_TIMEOUT_MS)
    }

    fun setSosAckTimeoutMs(timeoutMs: Long) {
        val clamped = timeoutMs.coerceIn(
            SosIncident.MIN_ACK_TIMEOUT_MS,
            SosIncident.MAX_ACK_TIMEOUT_MS
        )
        try {
            prefs.edit().putLong(KEY_SOS_ACK_TIMEOUT, clamped).apply()
        } catch (e: Exception) {
            // Ignore persistence failure
        }
        _sosAckTimeoutFlow.value = clamped
    }
}
