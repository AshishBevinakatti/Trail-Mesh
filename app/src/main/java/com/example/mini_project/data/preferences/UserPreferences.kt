package com.example.mini_project.data.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class UserPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _nodeIdFlow = MutableStateFlow(getNodeId())
    val nodeIdFlow: StateFlow<String> = _nodeIdFlow.asStateFlow()

    private val _displayNameFlow = MutableStateFlow(getDisplayName())
    val displayNameFlow: StateFlow<String> = _displayNameFlow.asStateFlow()

    private val _activeTrekIdFlow = MutableStateFlow(getActiveTrekId())
    val activeTrekIdFlow: StateFlow<String?> = _activeTrekIdFlow.asStateFlow()

    private val _activeTrekNameFlow = MutableStateFlow(getActiveTrekName())
    val activeTrekNameFlow: StateFlow<String?> = _activeTrekNameFlow.asStateFlow()

    companion object {
        private const val PREFS_NAME = "trailmesh_prefs"
        private const val KEY_NODE_ID = "key_node_id"
        private const val KEY_DISPLAY_NAME = "key_display_name"
        private const val KEY_ACTIVE_TREK_ID = "key_active_trek_id"
        private const val KEY_ACTIVE_TREK_NAME = "key_active_trek_name"
        private const val KEY_IS_SOS_ACTIVE = "key_is_sos_active"
        private const val KEY_TREK_PASSKEY = "key_trek_passkey"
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

    fun clearActiveTrek() {
        setActiveTrek(null, null)
        setTrekPasskey(null)
    }

    fun getTrekPasskey(): String? {
        return prefs.getString(KEY_TREK_PASSKEY, null)
    }

    fun setTrekPasskey(passkey: String?) {
        prefs.edit().putString(KEY_TREK_PASSKEY, passkey).apply()
    }

    fun isSosActive(): Boolean {
        return prefs.getBoolean(KEY_IS_SOS_ACTIVE, false)
    }

    fun setSosActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_IS_SOS_ACTIVE, active).apply()
    }
}
