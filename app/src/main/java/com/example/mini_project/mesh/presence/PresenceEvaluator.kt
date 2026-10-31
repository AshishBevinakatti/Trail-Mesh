package com.example.mini_project.mesh.presence

import com.example.mini_project.domain.model.MemberPresence
import com.example.mini_project.domain.model.MemberStatus
import com.example.mini_project.domain.model.Peer

/**
 * Pure, clock-injected presence evaluation so the 15s/60s policy can be
 * unit-tested without BLE or Android timers.
 *
 * ONLINE       live beacon heard within the heartbeat window
 * RELAYED      no direct beacon, but a fresh neighbor gossip keeps a route
 * SUSPECTED    direct contact stopped, grace period before declaring loss
 * DISCONNECTED no direct contact and no fresh relay evidence
 */
object PresenceEvaluator {

    const val HEARTBEAT_INTERVAL_MS = 15_000L
    const val SUSPECTED_AFTER_MS = HEARTBEAT_INTERVAL_MS
    const val DISCONNECTED_AFTER_MS = 60_000L

    fun evaluate(
        trekId: String,
        peer: Peer,
        now: Long = System.currentTimeMillis(),
        hasLiveBeacon: Boolean = false,
        isGossipFresh: Boolean = false
    ): MemberPresence {
        val age = (now - peer.lastSeen).coerceAtLeast(0L)
        val connected = hasLiveBeacon && peer.isDirectlyConnected && age <= HEARTBEAT_INTERVAL_MS
        val status = when {
            connected -> MemberStatus.ONLINE
            isGossipFresh -> MemberStatus.RELAYED
            hasLiveBeacon && age <= HEARTBEAT_INTERVAL_MS -> MemberStatus.ONLINE
            peer.lastSeen > 0L && age <= DISCONNECTED_AFTER_MS -> MemberStatus.SUSPECTED_DISCONNECTED
            else -> MemberStatus.DISCONNECTED
        }
        return MemberPresence(
            trekId = trekId,
            peerId = peer.peerId,
            displayName = peer.displayName,
            status = status,
            lastSeen = peer.lastSeen,
            isRelayReachable = status == MemberStatus.RELAYED
        )
    }

    fun isReachable(status: MemberStatus): Boolean =
        status == MemberStatus.ONLINE || status == MemberStatus.RELAYED

    fun shouldRecordDisconnect(previous: MemberStatus?, next: MemberStatus): Boolean =
        next == MemberStatus.DISCONNECTED &&
            previous != null &&
            previous != MemberStatus.DISCONNECTED &&
            previous != MemberStatus.LEFT_TREK

    fun shouldRecordReconnect(previous: MemberStatus?, next: MemberStatus): Boolean =
        isReachable(next) &&
            (previous == MemberStatus.DISCONNECTED ||
                previous == MemberStatus.SUSPECTED_DISCONNECTED)
}
