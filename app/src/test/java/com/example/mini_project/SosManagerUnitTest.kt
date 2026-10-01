package com.example.mini_project

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.sos.DistressAlert
import com.example.mini_project.sos.SosManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.UUID

class SosManagerUnitTest {

    private lateinit var broadcastedPackets: MutableList<MeshPacket>
    private lateinit var sosManager: SosManager

    @Before
    fun setup() {
        broadcastedPackets = mutableListOf()
    }

    @Test
    fun testTriggerLocalSosBroadcastsHighPriorityPacket() = runBlocking {
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )

        sosManager.triggerLocalSos(
            trekId = "TRK_HIMALAYA",
            displayName = "Ash",
            alertReason = "Injured ankle on steep trail"
        )

        assertTrue(sosManager.isLocalSosActive.value)
        assertTrue(broadcastedPackets.isNotEmpty())

        val packet = broadcastedPackets.first()
        assertEquals(MessageType.SOS, packet.header.type)
        assertEquals(PacketPriority.HIGH, packet.header.priority)
        assertEquals("NODE_A", packet.header.sourceId.trim())
        assertEquals("TRK_HIMALAYA", packet.header.trekId.trim())

        val payload = String(packet.payload, StandardCharsets.UTF_8)
        assertEquals("Injured ankle on steep trail", payload)

        sosManager.clear()
    }

    @Test
    fun testCancelLocalSosBroadcastsResolution() = runBlocking {
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )

        sosManager.triggerLocalSos("TRK_HIMALAYA", "Ash")
        assertEquals(1, broadcastedPackets.size)

        sosManager.cancelLocalSos("TRK_HIMALAYA", "Ash")
        assertFalse(sosManager.isLocalSosActive.value)

        // A second packet containing resolution prefix should be broadcasted
        assertEquals(2, broadcastedPackets.size)
        val cancelPacket = broadcastedPackets.last()
        val payload = String(cancelPacket.payload, StandardCharsets.UTF_8)
        assertTrue(payload.startsWith(SosManager.RESOLVED_PREFIX))

        val activeUnresolved = sosManager.getActiveUnresolvedAlerts()
        assertTrue(activeUnresolved.isEmpty())

        sosManager.clear()
    }

    @Test
    fun testHandleIncomingSosPacketFromPeer() = runBlocking {
        var alertNotified: DistressAlert? = null
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.onEmergencyAlertReceived = { alert ->
            alertNotified = alert
        }

        // Simulate incoming SOS packet from peer NODE_B
        val alertText = "Severe hypothermia, need heat blanket"
        val payload = alertText.toByteArray(StandardCharsets.UTF_8)
        val packet = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_HIMALAYA",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = payload
        )

        val alert = sosManager.handleIncomingSosPacket(packet, "Bob")

        assertNotNull(alert)
        assertEquals("NODE_B", alert!!.senderId)
        assertEquals("Bob", alert.senderName)
        assertEquals(alertText, alert.messageText)
        assertFalse(alert.isResolved)

        // Notification callback was triggered
        assertNotNull(alertNotified)
        assertEquals("NODE_B", alertNotified!!.senderId)

        // Now simulate resolution packet from Bob
        val resolvePayload = "${SosManager.RESOLVED_PREFIX} Trekker safe now".toByteArray(StandardCharsets.UTF_8)
        val resolvePacket = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_HIMALAYA",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = resolvePayload
        )

        val resolvedAlert = sosManager.handleIncomingSosPacket(resolvePacket, "Bob")
        assertNotNull(resolvedAlert)
        assertTrue(resolvedAlert!!.isResolved)
        assertTrue(sosManager.getActiveUnresolvedAlerts().isEmpty())

        sosManager.clear()
    }
}
