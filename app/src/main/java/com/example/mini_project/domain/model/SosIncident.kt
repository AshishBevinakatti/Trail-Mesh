package com.example.mini_project.domain.model

/**
 * Persistent SOS incident. [sosId] is stable for the whole lifecycle so
 * cancellation, acknowledgements and relay-side escalation can never create a
 * second incident for the same emergency.
 */
data class SosIncident(
    val sosId: String,
    val trekId: String,
    val senderId: String,
    val senderName: String,
    val createdAt: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyMeters: Float? = null,
    val locationAgeMs: Long? = null,
    val message: String = "",
    val status: SosStatus = SosStatus.ACTIVE,
    val escalationDeadline: Long = createdAt + DEFAULT_ACK_TIMEOUT_MS,
    val updatedAt: Long = createdAt,
    val origin: Boolean = false,
    val escalationBroadcastAt: Long? = null
) {
    val isOpen: Boolean
        get() = status == SosStatus.ACTIVE || status == SosStatus.ESCALATED

    companion object {
        const val DEFAULT_ACK_TIMEOUT_MS = 2 * 60_000L
        const val MAX_ACK_TIMEOUT_MS = 3 * 60_000L
        const val MIN_ACK_TIMEOUT_MS = 30_000L
    }
}

data class SosAcknowledgement(
    val id: Long = 0,
    val sosId: String,
    val responderId: String,
    val responderName: String,
    val type: SosAckType,
    val message: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
