package com.example.mini_project.domain.model

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING
}

enum class MessageType {
    TEXT,
    IMAGE_START,
    IMAGE_CHUNK,
    IMAGE_END,
    ACK,
    SOS,
    HELLO,
    PEER_INFO,
    ROUTE_REQUEST,
    ROUTE_RESPONSE,
    HEARTBEAT,
    GOODBYE,
    // Append-only. PacketSerializer writes enum ordinals, so these must never
    // be reordered or inserted before GOODBYE.
    SOS_ACK,
    SOS_CONTROL,
    MEMBER_EVENT,
    EMERGENCY_BROADCAST,
    PEER_LOCATION,
    CHECKPOINT_CREATE,
    CHECKPOINT_CHECKIN,
    CHECKPOINT_SYNC_REQUEST
}

/** Trek-scoped presence presented on the dashboard. */
enum class MemberStatus {
    ONLINE,
    RELAYED,
    SUSPECTED_DISCONNECTED,
    DISCONNECTED,
    LEFT_TREK
}

enum class MemberEventType {
    DISCONNECTED,
    RECONNECTED,
    LEFT_TREK
}

enum class SosStatus {
    ACTIVE,
    ESCALATED,
    RESOLVED,
    CANCELLED
}

/** Only an explicit human response is recorded as an acknowledgement. */
enum class SosAckType {
    ACKNOWLEDGED,
    COMING,
    WITH_PERSON,
    SERVICES_CONTACTED
}

enum class PacketPriority(val level: Int) {
    LOW(1),      // Bulk transfer e.g. Image chunks
    MEDIUM(2),   // Text messaging & acknowledgements
    HIGH(3);     // Emergency SOS beacons & critical control

    companion object {
        fun fromLevel(level: Int): PacketPriority = when (level) {
            3 -> HIGH
            2 -> MEDIUM
            else -> LOW
        }
    }
}

enum class MessageStatus {
    QUEUED,       // Waiting for route or connection
    SENDING,      // Active transmission
    FORWARDED,    // Hop-ACK received from next relay
    DELIVERED,    // End-to-End ACK received from final destination
    FAILED,       // Transmission failed / retries exhausted
    RETRYING,     // Backoff active, awaiting next retry window
    BROADCAST_UNCONFIRMED; // At least one radio send succeeded; no recipient ACK.

    val isTerminal: Boolean
        get() = this == DELIVERED || this == FAILED || this == BROADCAST_UNCONFIRMED

    /**
     * Terminal states are final: a late GATT/retry callback must never flip a
     * delivered message back to an in-flight state. A delayed E2E ACK is the
     * one exception — it may still rescue a FAILED message.
     */
    fun canTransitionTo(next: MessageStatus): Boolean = when {
        this == next -> true
        this == BROADCAST_UNCONFIRMED -> false
        next == DELIVERED -> true
        this == DELIVERED -> false
        this == FAILED -> false
        else -> true
    }
}

enum class TransferStatus {
    INITIATED,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    RETRYING
}

/** Physical link used for a photo transfer. Runtime-only, not persisted. */
enum class TransferTransport {
    UNKNOWN,
    BLE,
    CLASSIC
}

enum class ProximityLevel(val label: String) {
    NEAR("Nearby"),       // RSSI > -65 dBm
    MEDIUM("Mid-range"),  // -65 dBm to -85 dBm
    FAR("Distant"),       // RSSI < -85 dBm
    UNKNOWN("Signal unknown");

    companion object {
        fun fromRssi(rssi: Int): ProximityLevel = when {
            rssi == 0 || rssi == Int.MIN_VALUE -> UNKNOWN
            rssi >= -65 -> NEAR
            rssi >= -85 -> MEDIUM
            else -> FAR
        }
    }
}
