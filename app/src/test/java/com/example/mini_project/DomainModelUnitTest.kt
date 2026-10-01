package com.example.mini_project

import com.example.mini_project.domain.model.Acknowledgement
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.ProximityLevel
import com.example.mini_project.domain.model.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelUnitTest {

    @Test
    fun testProximityFromRssi() {
        assertEquals(ProximityLevel.NEAR, ProximityLevel.fromRssi(-50))
        assertEquals(ProximityLevel.NEAR, ProximityLevel.fromRssi(-65))
        assertEquals(ProximityLevel.MEDIUM, ProximityLevel.fromRssi(-70))
        assertEquals(ProximityLevel.MEDIUM, ProximityLevel.fromRssi(-85))
        assertEquals(ProximityLevel.FAR, ProximityLevel.fromRssi(-90))
        assertEquals(ProximityLevel.UNKNOWN, ProximityLevel.fromRssi(0))
    }

    @Test
    fun testPeerStateAndLiveness() {
        val recentPeer = Peer(
            peerId = "node_1",
            displayName = "Alice",
            lastSeen = System.currentTimeMillis(),
            rssi = -60,
            connectionState = ConnectionState.CONNECTED
        )
        assertTrue(recentPeer.isAlive)
        assertTrue(recentPeer.isDirectlyConnected)
        assertEquals(ProximityLevel.NEAR, recentPeer.proximity)

        val stalePeer = Peer(
            peerId = "node_2",
            displayName = "Bob",
            lastSeen = System.currentTimeMillis() - 40_000L,
            rssi = -92,
            connectionState = ConnectionState.DISCONNECTED
        )
        assertFalse(stalePeer.isAlive)
        assertFalse(stalePeer.isDirectlyConnected)
        assertEquals(ProximityLevel.FAR, stalePeer.proximity)
    }

    @Test
    fun testRouteNextHopResolution() {
        val path = listOf("A", "B", "C", "D")
        val route = Route(source = "A", destination = "D", path = path)

        assertEquals(3, route.hopCount)
        assertFalse(route.isDirect)
        assertEquals("B", route.nextHopAfter("A"))
        assertEquals("C", route.nextHopAfter("B"))
        assertEquals("D", route.nextHopAfter("C"))
        assertEquals(null, route.nextHopAfter("D"))
        assertEquals(null, route.nextHopAfter("Z"))

        val directRoute = Route.direct("A", "B")
        assertTrue(directRoute.isDirect)
        assertEquals(1, directRoute.hopCount)
        assertEquals("B", directRoute.nextHopAfter("A"))
    }

    @Test
    fun testMessageAndSosPriority() {
        val sosMessage = Message(
            messageId = "sos_1",
            senderId = "A",
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = "trek_1",
            type = MessageType.SOS,
            payload = "Fall injury near mile 4",
            priority = PacketPriority.HIGH
        )
        assertTrue(sosMessage.isSos)
        assertTrue(sosMessage.isBroadcast)
        assertEquals(PacketPriority.HIGH, sosMessage.priority)

        val textMessage = Message(
            messageId = "msg_1",
            senderId = "A",
            destinationId = "D",
            trekId = "trek_1",
            type = MessageType.TEXT,
            payload = "Camp set up ahead",
            priority = PacketPriority.MEDIUM
        )
        assertFalse(textMessage.isSos)
        assertFalse(textMessage.isBroadcast)
    }

    @Test
    fun testAcknowledgementEndToEndVsHop() {
        val hopAck = Acknowledgement(
            messageId = "msg_1",
            senderId = "B",
            receiverId = "A",
            isEndToEnd = false
        )
        assertFalse(hopAck.isEndToEnd)
        assertEquals(MessageStatus.FORWARDED, hopAck.status)

        val endToEndAck = Acknowledgement(
            messageId = "msg_1",
            senderId = "D",
            receiverId = "A",
            isEndToEnd = true
        )
        assertTrue(endToEndAck.isEndToEnd)
        assertEquals(MessageStatus.DELIVERED, endToEndAck.status)
    }
}
