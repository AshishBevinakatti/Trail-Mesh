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

    @Test
    fun testHandleBeaconSosFiresImmediateAlert() = runBlocking {
        var alertNotified: DistressAlert? = null
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.onEmergencyAlertReceived = { alert ->
            alertNotified = alert
        }

        val alert = sosManager.handleBeaconSos(
            senderNodeId = "NODE_PEER",
            senderDisplayName = "Charlie",
            trekId = "TRK_HIMALAYA"
        )

        assertNotNull("Beacon SOS must create DistressAlert immediately", alert)
        assertEquals("NODE_PEER", alert!!.senderId)
        assertEquals("Charlie", alert.senderName)
        assertFalse(alert.isResolved)

        assertNotNull("Callback must be notified for beacon SOS", alertNotified)
        assertEquals("NODE_PEER", alertNotified!!.senderId)

        // Subsequent identical beacon SOS should NOT duplicate or re-fire
        var secondNotification: DistressAlert? = null
        sosManager.onEmergencyAlertReceived = { secondNotification = it }
        val duplicateAlert = sosManager.handleBeaconSos("NODE_PEER", "Charlie", "TRK_HIMALAYA")
        org.junit.Assert.assertNull("Duplicate active beacon SOS must be ignored", duplicateAlert)
        org.junit.Assert.assertNull("Duplicate callback should not fire", secondNotification)

        sosManager.clear()
    }

    @Test
    fun testHandleBeaconSosIgnoresSelfNode() = runBlocking {
        var alertNotified: DistressAlert? = null
        sosManager = SosManager(
            localNodeId = "NODE_LOCAL",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.onEmergencyAlertReceived = { alert ->
            alertNotified = alert
        }

        val alert = sosManager.handleBeaconSos("NODE_LOCAL", "Self")
        org.junit.Assert.assertNull("Self node beacon SOS must be ignored", alert)
        org.junit.Assert.assertNull("Callback must not fire for self node", alertNotified)

        sosManager.clear()
    }

    @Test
    fun testIncomingPacketUpgradesBeaconAlertWithMessageDetails() = runBlocking {
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )

        // 1. Fast path: beacon arrives first
        val beaconAlert = sosManager.handleBeaconSos("NODE_B", "Bob", "TRK_1")
        assertNotNull(beaconAlert)
        assertEquals("NODE_B", beaconAlert!!.senderId)

        // 2. Full GATT packet arrives shortly after with detailed text
        val detailedText = "Fell from boulder, possible fracture"
        val packet = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_1",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = detailedText.toByteArray(StandardCharsets.UTF_8)
        )

        val packetAlert = sosManager.handleIncomingSosPacket(packet, "Bob")
        assertNotNull(packetAlert)
        assertEquals(detailedText, packetAlert!!.messageText)

        // active alert in map should now have the detailed text
        val currentAlert = sosManager.activeDistressAlerts.value["NODE_B"]
        assertNotNull(currentAlert)
        assertEquals(detailedText, currentAlert!!.messageText)

        sosManager.clear()
    }

    @Test
    fun testRepeatSosCorrelatesToLogicalAlertAndDoesNotReAlarm() = runBlocking {
        var notifyCount = 0
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.onEmergencyAlertReceived = { notifyCount++ }

        val logicalId = UUID.randomUUID().toString()
        val pulse0 = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.fromString(logicalId),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_1",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = "Twisted knee near ridge".toByteArray(StandardCharsets.UTF_8)
        )
        val firstAlert = sosManager.handleIncomingSosPacket(pulse0, "Bob")
        assertNotNull(firstAlert)
        assertEquals(logicalId, firstAlert!!.alertId)
        assertEquals(1, notifyCount)

        // Repeat pulse uses a fresh packet UUID so relays forward it, plus SOS_REF tag.
        val pulse1 = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_1",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = "${SosManager.SOS_REF_PREFIX}$logicalId${SosManager.SOS_REF_SUFFIX}Twisted knee near ridge"
                .toByteArray(StandardCharsets.UTF_8)
        )
        val repeatAlert = sosManager.handleIncomingSosPacket(pulse1, "Bob")
        assertNotNull(repeatAlert)
        assertEquals(logicalId, repeatAlert!!.alertId)
        assertEquals("Twisted knee near ridge", repeatAlert.messageText)
        assertEquals("Repeat pulse must not re-fire emergency alarm", 1, notifyCount)

        sosManager.clear()
    }

    @Test
    fun testLateArrivalOnRepeatPulseRecoversLogicalAlertId() = runBlocking {
        var notifiedAlert: DistressAlert? = null
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.onEmergencyAlertReceived = { notifiedAlert = it }

        val logicalId = UUID.randomUUID().toString()
        val pulse1 = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_1",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = "${SosManager.SOS_REF_PREFIX}$logicalId${SosManager.SOS_REF_SUFFIX}Need water"
                .toByteArray(StandardCharsets.UTF_8)
        )
        val alert = sosManager.handleIncomingSosPacket(pulse1, "Bob")
        assertNotNull(alert)
        assertEquals(logicalId, alert!!.alertId)
        assertEquals("Need water", alert.messageText)
        assertEquals(logicalId, notifiedAlert?.alertId)

        sosManager.clear()
    }

    @Test
    fun testSosPacketFailsClosedWhenDecryptionReturnsNull() = runBlocking {
        var notifyCount = 0
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.payloadDecryptForTrek = { _, _ -> null }
        sosManager.onEmergencyAlertReceived = { notifyCount++ }

        val packet = MeshPacket.create(
            type = MessageType.SOS,
            messageId = UUID.randomUUID(),
            sourceId = "NODE_B",
            destinationId = "BROADCAST",
            trekId = "TRK_SECURE",
            ttl = 5,
            priority = PacketPriority.HIGH,
            payload = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        )

        val alert = sosManager.handleIncomingSosPacket(packet, "Bob")
        assertEquals(null, alert)
        assertEquals(0, notifyCount)
        assertTrue(sosManager.activeDistressAlerts.value.isEmpty())

        sosManager.clear()
    }

    @Test
    fun testParseSosRef() {
        val id = UUID.randomUUID().toString()
        val (parsedId, clean) = SosManager.parseSosRef("${SosManager.SOS_REF_PREFIX}$id${SosManager.SOS_REF_SUFFIX}Help")
        assertEquals(id, parsedId)
        assertEquals("Help", clean)

        assertEquals(null to "Plain alert", SosManager.parseSosRef("Plain alert"))
        assertEquals(null to "[SOS_REF: ] Help", SosManager.parseSosRef("[SOS_REF: ] Help"))
        assertEquals(null to "[SOS_REF:unclosed", SosManager.parseSosRef("[SOS_REF:unclosed"))
    }

    @Test(expected = IllegalStateException::class)
    fun testBuildSosPacketFailsClosedWhenEncryptionThrows() = runBlocking {
        sosManager = SosManager(
            localNodeId = "NODE_A",
            scope = this,
            sendBroadcastPacket = { broadcastedPackets.add(it) }
        )
        sosManager.payloadEncrypt = { throw RuntimeException("cipher error") }
        sosManager.buildSosPacket(
            alertId = UUID.randomUUID().toString(),
            trekId = "TRK_SECURE",
            alertText = "Secret SOS",
            isResolved = false
        )
        Unit
    }
}
