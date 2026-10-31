package com.example.mini_project.sos

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.ble.protocol.PacketHeader
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Data class representing an active or past distress alert in the trek.
 */
data class DistressAlert(
    val alertId: String,
    val senderId: String,
    val senderName: String,
    val trekId: String,
    val timestamp: Long,
    val messageText: String,
    val isResolved: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null
)

/**
 * SosManager coordinates offline high-priority distress alerts across the TrailMesh network.
 *
 * Responsibilities:
 * 1. Maintain local SOS active state and trigger periodic emergency broadcast pulses.
 * 2. Track received distress alerts from other trekkers in the group.
 * 3. Construct high-priority SOS broadcast packets.
 * 4. Coordinate SOS resolution/cancellation broadcasts.
 */
class SosManager(
    val localNodeId: String,
    private val scope: CoroutineScope,
    private val sendBroadcastPacket: (MeshPacket) -> Unit
) {
    companion object {
        const val SOS_REPEAT_INTERVAL_MS = 20_000L // Repeat broadcast every 20 seconds while active
        const val RESOLVED_PREFIX = "[RESOLVED] "
    }

    private val _isLocalSosActive = MutableStateFlow(false)
    val isLocalSosActive: StateFlow<Boolean> = _isLocalSosActive.asStateFlow()

    private val _activeDistressAlerts = MutableStateFlow<Map<String, DistressAlert>>(emptyMap())
    val activeDistressAlerts: StateFlow<Map<String, DistressAlert>> = _activeDistressAlerts.asStateFlow()

    private var broadcastRepeatJob: Job? = null
    private var currentAlertText: String = ""
    private var currentLocalSosId: String? = null

    /**
     * Optional E2E protection for SOS payloads (trek passkey). Relays forward
     * opaque bytes; only the final destination decrypts. Null = plaintext.
     */
    var payloadEncrypt: ((ByteArray) -> ByteArray)? = null

    // Optional listener for triggering audible alarm or vibration
    var onEmergencyAlertReceived: ((DistressAlert) -> Unit)? = null

    /**
     * Activate local emergency SOS.
     * Broadcasts immediately with HIGH priority and starts a periodic repeat timer.
     */
    fun triggerLocalSos(
        trekId: String,
        displayName: String,
        alertReason: String = "EMERGENCY: Trekker in distress! Immediate assistance required.",
        /** Stable ID shared with the persisted SosIncident (default: random). */
        sosId: String = UUID.randomUUID().toString()
    ): String {
        _isLocalSosActive.value = true
        currentAlertText = alertReason

        val alertId = sosId
        currentLocalSosId = alertId
        val localAlert = DistressAlert(
            alertId = alertId,
            senderId = localNodeId,
            senderName = displayName,
            trekId = trekId,
            timestamp = System.currentTimeMillis(),
            messageText = alertReason,
            isResolved = false
        )

        updateAlert(localAlert)

        // Send immediate emergency broadcast pulse synchronously
        val initialPacket = buildSosPacket(
            alertId = alertId,
            trekId = trekId,
            alertText = currentAlertText,
            isResolved = false
        )
        sendBroadcastPacket(initialPacket)

        // Cancel previous repeating job if any
        broadcastRepeatJob?.cancel()

        // Start repeating periodic broadcast for moving/new nodes
        broadcastRepeatJob = scope.launch {
            try {
                while (isActive && _isLocalSosActive.value) {
                    delay(SOS_REPEAT_INTERVAL_MS)
                    if (isActive && _isLocalSosActive.value) {
                        val repeatPacket = buildSosPacket(
                            alertId = alertId,
                            trekId = trekId,
                            alertText = currentAlertText,
                            isResolved = false
                        )
                        sendBroadcastPacket(repeatPacket)
                    }
                }
            } catch (e: CancellationException) {
                // Stopped
            }
        }
        return alertId
    }

    /**
     * Cancel local emergency SOS and broadcast resolution to the trek.
     */
    fun cancelLocalSos(
        trekId: String,
        displayName: String
    ) {
        if (!_isLocalSosActive.value) return

        _isLocalSosActive.value = false
        broadcastRepeatJob?.cancel()
        broadcastRepeatJob = null
        currentLocalSosId = null

        val resolutionText = "$RESOLVED_PREFIX Distress resolved by trekker $displayName."
        val cancelAlertId = UUID.randomUUID().toString()

        // Mark local alerts as resolved
        val current = _activeDistressAlerts.value.toMutableMap()
        current.values.filter { it.senderId == localNodeId }.forEach {
            current[it.senderId] = it.copy(isResolved = true, messageText = resolutionText)
        }
        _activeDistressAlerts.value = current

        // Broadcast resolution packet immediately
        val packet = buildSosPacket(
            alertId = cancelAlertId,
            trekId = trekId,
            alertText = resolutionText,
            isResolved = true
        )
        sendBroadcastPacket(packet)
    }

    /**
     * Process an incoming mesh packet that may be an SOS or SOS resolution.
     */
    /** Optional E2E reveal for incoming SOS payloads; null result = keep raw. */
    var payloadDecrypt: ((ByteArray) -> ByteArray?)? = null

    /**
     * Trek-aware reveal. Preferred over [payloadDecrypt] when the packet's
     * trek is not the currently active one; null result = keep raw.
     */
    var payloadDecryptForTrek: ((ByteArray, String) -> ByteArray?)? = null

    fun handleIncomingSosPacket(packet: MeshPacket, senderDisplayName: String? = null): DistressAlert? {
        if (packet.header.type != MessageType.SOS) return null

        val raw = try {
            payloadDecryptForTrek?.invoke(packet.payload, packet.header.trekId)
                ?: payloadDecrypt?.invoke(packet.payload)
                ?: packet.payload
        } catch (e: Exception) {
            packet.payload
        }
        val payloadStr = String(raw, StandardCharsets.UTF_8)
        val isResolved = payloadStr.startsWith(RESOLVED_PREFIX)

        val alert = DistressAlert(
            alertId = packet.header.messageId.toString(),
            senderId = packet.header.sourceId,
            senderName = senderDisplayName ?: "Node-${packet.header.sourceId}",
            trekId = packet.header.trekId,
            timestamp = System.currentTimeMillis(),
            messageText = payloadStr,
            isResolved = isResolved
        )

        updateAlert(alert)

        if (!isResolved && alert.senderId != localNodeId) {
            onEmergencyAlertReceived?.invoke(alert)
        }

        return alert
    }

    private fun updateAlert(alert: DistressAlert) {
        val current = _activeDistressAlerts.value.toMutableMap()
        current[alert.senderId] = alert
        _activeDistressAlerts.value = current
    }

    /**
     * Fast-path connectionless distress detection from over-the-air BLE beacons.
     * Fires immediately upon scanning an active SOS beacon from a peer node without
     * waiting for GATT connection establishment.
     */
    fun handleBeaconSos(
        senderNodeId: String,
        senderDisplayName: String,
        trekId: String? = null
    ): DistressAlert? {
        if (senderNodeId.trim().equals(localNodeId.trim(), ignoreCase = true)) return null

        val existing = _activeDistressAlerts.value[senderNodeId]
        if (existing != null && !existing.isResolved) {
            // Already tracking this peer's active distress alert
            return null
        }

        val alert = DistressAlert(
            alertId = "beacon-sos-$senderNodeId-${System.currentTimeMillis()}",
            senderId = senderNodeId,
            senderName = senderDisplayName.takeIf { it.isNotBlank() } ?: "Node-$senderNodeId",
            trekId = trekId ?: Message.GENERAL_TREK_ID,
            timestamp = System.currentTimeMillis(),
            messageText = "EMERGENCY: Distress beacon detected from ${senderDisplayName.ifBlank { senderNodeId }}!",
            isResolved = false
        )

        updateAlert(alert)
        onEmergencyAlertReceived?.invoke(alert)
        return alert
    }

    /**
     * Construct a standard high-priority SOS mesh packet.
     */
    fun buildSosPacket(
        alertId: String,
        trekId: String,
        alertText: String,
        isResolved: Boolean
    ): MeshPacket {
        val raw = alertText.toByteArray(StandardCharsets.UTF_8)
        val payloadBytes = try {
            payloadEncrypt?.invoke(raw) ?: raw
        } catch (e: Exception) {
            raw
        }
        val msgUuid = try {
            UUID.fromString(alertId)
        } catch (e: Exception) {
            UUID.randomUUID()
        }
        return MeshPacket.create(
            type = MessageType.SOS,
            messageId = msgUuid,
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payloadBytes
        )
    }

    fun getLocalSosId(): String? = currentLocalSosId

    fun buildAckPacket(
        sosId: String,
        trekId: String,
        destinationId: String,
        type: com.example.mini_project.domain.model.SosAckType,
        message: String = "",
        responderName: String = ""
    ): MeshPacket {
        val payload = SosProtocol.encodeAck(
            SosAckPayload(
                sosId = sosId,
                type = type,
                responderId = localNodeId,
                responderName = responderName,
                message = message,
                timestamp = System.currentTimeMillis()
            )
        )
        return MeshPacket.create(
            type = MessageType.SOS_ACK,
            sourceId = localNodeId,
            destinationId = destinationId,
            trekId = trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payload
        )
    }

    fun buildControlPacket(
        sosId: String,
        trekId: String,
        action: SosControlAction,
        message: String = ""
    ): MeshPacket {
        val payload = SosProtocol.encodeControl(
            SosControlPayload(
                sosId = sosId,
                action = action,
                senderId = localNodeId,
                message = message,
                timestamp = System.currentTimeMillis()
            )
        )
        return MeshPacket.create(
            type = MessageType.SOS_CONTROL,
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = trekId,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payload
        )
    }

    /**
     * Cross-trek escalation goes to the general namespace so every device in
     * radio range sees it, not only members of the incident trek.
     */
    fun buildEmergencyPacket(
        sosId: String,
        originTrekId: String,
        senderName: String,
        message: String,
        createdAt: Long = System.currentTimeMillis(),
        latitude: Double? = null,
        longitude: Double? = null
    ): MeshPacket {
        val payload = SosProtocol.encodeEmergency(
            EmergencyPayload(
                sosId = sosId,
                originTrekId = originTrekId,
                senderId = localNodeId,
                senderName = senderName,
                message = message,
                createdAt = createdAt,
                latitude = latitude,
                longitude = longitude
            )
        )
        return MeshPacket.create(
            type = MessageType.EMERGENCY_BROADCAST,
            sourceId = localNodeId,
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = Message.GENERAL_TREK_ID,
            ttl = Message.DEFAULT_TTL,
            priority = PacketPriority.HIGH,
            payload = payload
        )
    }

    fun parseAck(packet: MeshPacket): SosAckPayload? {
        if (packet.header.type != MessageType.SOS_ACK) return null
        return SosProtocol.decodeAck(String(packet.payload, StandardCharsets.UTF_8))
    }

    fun parseControl(packet: MeshPacket): SosControlPayload? {
        if (packet.header.type != MessageType.SOS_CONTROL) return null
        return SosProtocol.decodeControl(String(packet.payload, StandardCharsets.UTF_8))
    }

    fun parseEmergency(packet: MeshPacket): EmergencyPayload? {
        if (packet.header.type != MessageType.EMERGENCY_BROADCAST) return null
        return SosProtocol.decodeEmergency(String(packet.payload, StandardCharsets.UTF_8))
    }

    fun getActiveUnresolvedAlerts(): List<DistressAlert> {
        return _activeDistressAlerts.value.values.filter { !it.isResolved }
    }

    fun clear() {
        broadcastRepeatJob?.cancel()
        broadcastRepeatJob = null
        _isLocalSosActive.value = false
        _activeDistressAlerts.value = emptyMap()
    }
}
