package com.example.mini_project.mesh.presence

import com.example.mini_project.domain.model.MemberEvent
import com.example.mini_project.domain.model.MemberEventType
import org.json.JSONObject

/**
 * Wire format for MEMBER_EVENT packets. Deterministic [MemberEvent.eventId]s
 * make relay duplicates idempotent; the payload is plaintext because member
 * names and connectivity are already visible in the BLE beacon/gossip layer.
 */
object MemberEventProtocol {

    fun encode(event: MemberEvent): ByteArray {
        val json = JSONObject().apply {
            put("v", 1)
            put("eventId", event.eventId)
            put("trekId", event.trekId)
            put("actorId", event.actorId)
            put("actorName", event.actorName)
            put("type", event.type.name)
            put("timestamp", event.timestamp)
            event.lastSeen?.let { put("lastSeen", it) }
            event.latitude?.let { put("lat", it) }
            event.longitude?.let { put("lon", it) }
            put("resolved", event.resolved)
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    fun decode(payload: ByteArray): MemberEvent? {
        return try {
            val json = JSONObject(String(payload, Charsets.UTF_8))
            if (json.optInt("v", 1) != 1) return null
            val eventId = json.optString("eventId").trim()
            val trekId = json.optString("trekId").trim()
            val actorId = json.optString("actorId").trim()
            val type = runCatching {
                MemberEventType.valueOf(json.optString("type").trim().uppercase())
            }.getOrNull() ?: return null
            if (eventId.isBlank() || trekId.isBlank() || actorId.isBlank()) return null
            MemberEvent(
                eventId = eventId,
                trekId = trekId,
                actorId = actorId,
                actorName = json.optString("actorName").trim(),
                type = type,
                timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                lastSeen = if (json.has("lastSeen")) json.optLong("lastSeen") else null,
                latitude = if (json.has("lat")) json.optDouble("lat") else null,
                longitude = if (json.has("lon")) json.optDouble("lon") else null,
                resolved = json.optBoolean("resolved", false)
            )
        } catch (e: Exception) {
            null
        }
    }
}
