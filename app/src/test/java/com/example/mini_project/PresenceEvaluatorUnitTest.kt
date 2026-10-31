package com.example.mini_project

import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.MemberStatus
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.mesh.presence.PresenceEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresenceEvaluatorUnitTest {

    private val now = 100_000L

    @Test
    fun liveBeaconIsOnline() {
        val presence = PresenceEvaluator.evaluate(
            trekId = "TRK-1",
            peer = peer(lastSeen = now - 5_000L),
            now = now,
            hasLiveBeacon = true
        )

        assertEquals(MemberStatus.ONLINE, presence.status)
        assertTrue(PresenceEvaluator.isReachable(presence.status))
    }

    @Test
    fun freshGossipWithoutBeaconIsRelayed() {
        val presence = PresenceEvaluator.evaluate(
            trekId = "TRK-1",
            peer = peer(lastSeen = now - 5_000L),
            now = now,
            hasLiveBeacon = false,
            isGossipFresh = true
        )

        assertEquals(MemberStatus.RELAYED, presence.status)
        assertTrue(presence.isRelayReachable)
    }

    @Test
    fun staleContactIsSuspectedThenDisconnected() {
        val suspected = PresenceEvaluator.evaluate(
            trekId = "TRK-1",
            peer = peer(lastSeen = now - 30_000L),
            now = now
        )
        val disconnected = PresenceEvaluator.evaluate(
            trekId = "TRK-1",
            peer = peer(lastSeen = now - 61_000L),
            now = now
        )

        assertEquals(MemberStatus.SUSPECTED_DISCONNECTED, suspected.status)
        assertEquals(MemberStatus.DISCONNECTED, disconnected.status)
        assertFalse(PresenceEvaluator.isReachable(disconnected.status))
    }

    @Test
    fun recordsOnlyMeaningfulTransitions() {
        assertTrue(
            PresenceEvaluator.shouldRecordDisconnect(
                MemberStatus.ONLINE,
                MemberStatus.DISCONNECTED
            )
        )
        assertFalse(
            PresenceEvaluator.shouldRecordDisconnect(
                MemberStatus.LEFT_TREK,
                MemberStatus.DISCONNECTED
            )
        )
        assertFalse(
            PresenceEvaluator.shouldRecordDisconnect(null, MemberStatus.DISCONNECTED)
        )
        assertTrue(
            PresenceEvaluator.shouldRecordReconnect(
                MemberStatus.SUSPECTED_DISCONNECTED,
                MemberStatus.ONLINE
            )
        )
        assertFalse(
            PresenceEvaluator.shouldRecordReconnect(
                MemberStatus.ONLINE,
                MemberStatus.ONLINE
            )
        )
    }

    private fun peer(lastSeen: Long) = Peer(
        peerId = "TM-ALICE",
        displayName = "Alice",
        lastSeen = lastSeen,
        connectionState = ConnectionState.CONNECTED
    )
}
