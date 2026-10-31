package com.example.mini_project.domain.model

/**
 * Persisted, deduplicated membership incident. [eventId] is deterministic for
 * a disappearance/reconnection episode so relays cannot create notification
 * storms for the same member.
 */
data class MemberEvent(
    val eventId: String,
    val trekId: String,
    val actorId: String,
    val actorName: String,
    val type: MemberEventType,
    val timestamp: Long,
    val lastSeen: Long? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val resolved: Boolean = false
)

/** Current dashboard view of a trek member. */
data class MemberPresence(
    val trekId: String,
    val peerId: String,
    val displayName: String,
    val status: MemberStatus,
    val lastSeen: Long?,
    val isRelayReachable: Boolean = false,
    val lastKnownLatitude: Double? = null,
    val lastKnownLongitude: Double? = null
)
