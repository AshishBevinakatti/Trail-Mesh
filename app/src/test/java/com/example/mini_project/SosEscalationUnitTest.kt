package com.example.mini_project

import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.SosAckType
import com.example.mini_project.domain.model.SosAcknowledgement
import com.example.mini_project.domain.model.SosIncident
import com.example.mini_project.domain.model.SosStatus
import com.example.mini_project.sos.EmergencyPayload
import com.example.mini_project.sos.SosControlAction
import com.example.mini_project.sos.SosManager
import com.example.mini_project.sos.SosProtocol
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class SosEscalationUnitTest {

    @Test
    fun multiStageCountdownCalculatesRemainingTimeCorrectly() {
        val now = 100_000L
        val timeoutMs = 60_000L // 60s
        val incident = SosIncident(
            sosId = "sos-test-1",
            trekId = "TRK-KUDREMUKH",
            senderId = "TM-ASHISH",
            senderName = "Ashish",
            createdAt = now,
            message = "Injured knee at peak",
            status = SosStatus.ACTIVE,
            escalationDeadline = now + timeoutMs,
            updatedAt = now,
            origin = true
        )

        // At T = 0s
        val remainingAtStart = ((incident.escalationDeadline - now) / 1000).coerceAtLeast(0)
        assertEquals(60L, remainingAtStart)

        // At T = 30s
        val remainingAt30 = ((incident.escalationDeadline - (now + 30_000L)) / 1000).coerceAtLeast(0)
        assertEquals(30L, remainingAt30)

        // At T = 65s (expired)
        val remainingAt65 = ((incident.escalationDeadline - (now + 65_000L)) / 1000).coerceAtLeast(0)
        assertEquals(0L, remainingAt65)
    }

    @Test
    fun emergencyPacketBuildsBroadcastWithNoSecretKeys() = runBlocking {
        val sosManager = SosManager(
            localNodeId = "TM-ASHISH",
            scope = this,
            sendBroadcastPacket = {}
        )

        val packet = sosManager.buildEmergencyPacket(
            sosId = "sos-test-2",
            originTrekId = "TRK-KUDREMUKH",
            senderName = "Ashish",
            message = "Fell from ridge, need assistance",
            createdAt = 100_000L,
            latitude = 13.219,
            longitude = 75.253
        )

        // Verify packet header is cross-trek broadcast
        assertEquals(MessageType.EMERGENCY_BROADCAST, packet.header.type)
        assertEquals(PacketPriority.HIGH, packet.header.priority)
        assertEquals(Message.GENERAL_TREK_ID, packet.header.trekId.trim())

        // Verify decoded payload contains emergency info and location but zero cryptographic keys
        val payloadStr = String(packet.payload, StandardCharsets.UTF_8)
        val emergency = SosProtocol.decodeEmergency(payloadStr)
        assertNotNull(emergency)
        assertEquals("sos-test-2", emergency?.sosId)
        assertEquals("TRK-KUDREMUKH", emergency?.originTrekId)
        assertEquals("Ashish", emergency?.senderName)
        assertEquals("Fell from ridge, need assistance", emergency?.message)
        assertEquals(13.219, emergency?.latitude ?: 0.0, 0.001)
        assertEquals(75.253, emergency?.longitude ?: 0.0, 0.001)

        // Ensure no encryption key substrings leaked
        assertFalse(payloadStr.contains("aes", ignoreCase = true))
        assertFalse(payloadStr.contains("passkey", ignoreCase = true))
        assertFalse(payloadStr.contains("keyStore", ignoreCase = true))

        sosManager.clear()
    }

    @Test
    fun acknowledgementActionsCoverAllStandardResponses() {
        val sosId = "sos-test-3"
        val actions = listOf(
            SosAckType.COMING,
            SosAckType.WITH_PERSON,
            SosAckType.SERVICES_CONTACTED,
            SosAckType.ACKNOWLEDGED
        )

        for (action in actions) {
            val ack = SosAcknowledgement(
                sosId = sosId,
                responderId = "TM-RAHUL",
                responderName = "Rahul",
                type = action,
                message = "Action note: ${action.name}",
                timestamp = System.currentTimeMillis()
            )

            val packetStr = String(
                SosProtocol.encodeAck(
                    com.example.mini_project.sos.SosAckPayload(
                        sosId = ack.sosId,
                        type = ack.type,
                        responderId = ack.responderId,
                        responderName = ack.responderName,
                        message = ack.message,
                        timestamp = ack.timestamp
                    )
                )
            )

            val decoded = SosProtocol.decodeAck(packetStr)
            assertNotNull(decoded)
            assertEquals(action, decoded?.type)
            assertEquals("TM-RAHUL", decoded?.responderId)
            assertEquals("Rahul", decoded?.responderName)
        }
    }

    @Test
    fun controlPacketsSupportCancellationAndResolution() = runBlocking {
        val sosManager = SosManager(
            localNodeId = "TM-ASHISH",
            scope = this,
            sendBroadcastPacket = {}
        )

        // 1. Cancel control packet
        val cancelPacket = sosManager.buildControlPacket(
            sosId = "sos-test-4",
            trekId = "TRK-KUDREMUKH",
            action = SosControlAction.CANCEL,
            message = "False alarm, safe now"
        )
        val cancelControl = sosManager.parseControl(cancelPacket)
        assertNotNull(cancelControl)
        assertEquals("sos-test-4", cancelControl?.sosId)
        assertEquals(SosControlAction.CANCEL, cancelControl?.action)
        assertEquals("False alarm, safe now", cancelControl?.message)

        // 2. Resolve control packet
        val resolvePacket = sosManager.buildControlPacket(
            sosId = "sos-test-4",
            trekId = "TRK-KUDREMUKH",
            action = SosControlAction.RESOLVE,
            message = "Hiker retrieved and evacuated safely"
        )
        val resolveControl = sosManager.parseControl(resolvePacket)
        assertNotNull(resolveControl)
        assertEquals("sos-test-4", resolveControl?.sosId)
        assertEquals(SosControlAction.RESOLVE, resolveControl?.action)
        assertEquals("Hiker retrieved and evacuated safely", resolveControl?.message)

        sosManager.clear()
    }
}
