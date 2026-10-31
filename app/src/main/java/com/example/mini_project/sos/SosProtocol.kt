package com.example.mini_project.sos

import com.example.mini_project.domain.model.SosAckType
import org.json.JSONObject

enum class SosControlAction {
    CANCEL,
    RESOLVE,
    ACK_REQUEST;

    companion object {
        fun from(value: String?): SosControlAction? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

data class SosAckPayload(
    val sosId: String,
    val type: SosAckType,
    val responderId: String,
    val responderName: String,
    val message: String,
    val timestamp: Long
)

data class SosControlPayload(
    val sosId: String,
    val action: SosControlAction,
    val senderId: String,
    val message: String,
    val timestamp: Long
)

data class EmergencyPayload(
    val sosId: String,
    val originTrekId: String,
    val senderId: String,
    val senderName: String,
    val message: String,
    val createdAt: Long,
    val latitude: Double? = null,
    val longitude: Double? = null
)

/**
 * Versioned JSON control-plane payloads carried inside normal mesh packets.
 * They are deliberately small: a 12-char trek ID plus JSON still fits the
 * mesh packet payload budget.
 */
object SosProtocol {

    private const val VERSION = 1
    private const val KIND_ACK = "sos_ack"
    private const val KIND_CONTROL = "sos_control"
    private const val KIND_EMERGENCY = "emergency"

    fun encodeAck(payload: SosAckPayload): ByteArray = JSONObject().apply {
        put("v", VERSION)
        put("kind", KIND_ACK)
        put("sosId", payload.sosId)
        put("type", payload.type.name)
        put("responderId", payload.responderId)
        put("responderName", payload.responderName)
        put("message", payload.message)
        put("ts", payload.timestamp)
    }.toString().toByteArray(Charsets.UTF_8)

    fun decodeAck(raw: String): SosAckPayload? = try {
        val json = JSONObject(raw)
        if (json.optInt("v") != VERSION || json.optString("kind") != KIND_ACK) {
            null
        } else {
            val sosId = json.optString("sosId").trim()
            val type = SosAckType.entries.firstOrNull {
                it.name.equals(json.optString("type"), ignoreCase = true)
            }
            val responderId = json.optString("responderId").trim()
            if (sosId.isBlank() || type == null || responderId.isBlank()) {
                null
            } else {
                SosAckPayload(
                    sosId = sosId,
                    type = type,
                    responderId = responderId,
                    responderName = json.optString("responderName").trim(),
                    message = json.optString("message"),
                    timestamp = json.optLong("ts", System.currentTimeMillis())
                )
            }
        }
    } catch (e: Exception) {
        null
    }

    fun encodeControl(payload: SosControlPayload): ByteArray = JSONObject().apply {
        put("v", VERSION)
        put("kind", KIND_CONTROL)
        put("sosId", payload.sosId)
        put("action", payload.action.name)
        put("senderId", payload.senderId)
        put("message", payload.message)
        put("ts", payload.timestamp)
    }.toString().toByteArray(Charsets.UTF_8)

    fun decodeControl(raw: String): SosControlPayload? = try {
        val json = JSONObject(raw)
        if (json.optInt("v") != VERSION || json.optString("kind") != KIND_CONTROL) {
            null
        } else {
            val sosId = json.optString("sosId").trim()
            val action = SosControlAction.from(json.optString("action"))
            val senderId = json.optString("senderId").trim()
            if (sosId.isBlank() || action == null || senderId.isBlank()) {
                null
            } else {
                SosControlPayload(
                    sosId = sosId,
                    action = action,
                    senderId = senderId,
                    message = json.optString("message"),
                    timestamp = json.optLong("ts", System.currentTimeMillis())
                )
            }
        }
    } catch (e: Exception) {
        null
    }

    fun encodeEmergency(payload: EmergencyPayload): ByteArray = JSONObject().apply {
        put("v", VERSION)
        put("kind", KIND_EMERGENCY)
        put("sosId", payload.sosId)
        put("originTrekId", payload.originTrekId)
        put("senderId", payload.senderId)
        put("senderName", payload.senderName)
        put("message", payload.message)
        put("createdAt", payload.createdAt)
        if (payload.latitude != null && payload.longitude != null) {
            put("latitude", payload.latitude)
            put("longitude", payload.longitude)
        }
    }.toString().toByteArray(Charsets.UTF_8)

    fun decodeEmergency(raw: String): EmergencyPayload? = try {
        val json = JSONObject(raw)
        if (json.optInt("v") != VERSION || json.optString("kind") != KIND_EMERGENCY) {
            null
        } else {
            val sosId = json.optString("sosId").trim()
            val originTrekId = json.optString("originTrekId").trim()
            val senderId = json.optString("senderId").trim()
            if (sosId.isBlank() || originTrekId.isBlank() || senderId.isBlank()) {
                null
            } else {
                EmergencyPayload(
                    sosId = sosId,
                    originTrekId = originTrekId,
                    senderId = senderId,
                    senderName = json.optString("senderName").trim(),
                    message = json.optString("message"),
                    createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                    latitude = if (json.has("latitude")) json.optDouble("latitude") else null,
                    longitude = if (json.has("longitude")) json.optDouble("longitude") else null
                )
            }
        }
    } catch (e: Exception) {
        null
    }
}
