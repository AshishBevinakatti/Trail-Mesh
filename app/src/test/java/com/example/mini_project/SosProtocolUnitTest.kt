package com.example.mini_project

import com.example.mini_project.domain.model.SosAckType
import com.example.mini_project.sos.EmergencyPayload
import com.example.mini_project.sos.SosAckPayload
import com.example.mini_project.sos.SosControlAction
import com.example.mini_project.sos.SosControlPayload
import com.example.mini_project.sos.SosProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SosProtocolUnitTest {

    @Test
    fun roundTripsAcknowledgement() {
        val payload = SosAckPayload(
            sosId = "sos-1",
            type = SosAckType.WITH_PERSON,
            responderId = "TM-BOB",
            responderName = "Bob",
            message = "Found them",
            timestamp = 123L
        )

        val decoded = SosProtocol.decodeAck(String(SosProtocol.encodeAck(payload)))

        assertEquals(payload, decoded)
    }

    @Test
    fun roundTripsControl() {
        val payload = SosControlPayload(
            sosId = "sos-1",
            action = SosControlAction.RESOLVE,
            senderId = "TM-ALICE",
            message = "All safe",
            timestamp = 456L
        )

        val decoded = SosProtocol.decodeControl(String(SosProtocol.encodeControl(payload)))

        assertEquals(payload, decoded)
    }

    @Test
    fun roundTripsEmergencyWithLocation() {
        val payload = EmergencyPayload(
            sosId = "sos-1",
            originTrekId = "TRK-1",
            senderId = "TM-ALICE",
            senderName = "Alice",
            message = "Need help",
            createdAt = 789L,
            latitude = 13.5,
            longitude = 75.1
        )

        val decoded = SosProtocol.decodeEmergency(String(SosProtocol.encodeEmergency(payload)))

        assertEquals(payload, decoded)
    }

    @Test
    fun emergencyWithoutLocationOmitsCoordinates() {
        val payload = EmergencyPayload(
            sosId = "sos-1",
            originTrekId = "TRK-1",
            senderId = "TM-ALICE",
            senderName = "Alice",
            message = "Need help",
            createdAt = 1L
        )

        val decoded = SosProtocol.decodeEmergency(String(SosProtocol.encodeEmergency(payload)))

        assertEquals(payload, decoded)
    }

    @Test
    fun rejectsWrongKindOrVersion() {
        assertNull(SosProtocol.decodeAck("""{"v":2,"kind":"sos_ack","sosId":"x","type":"COMING","responderId":"TM-A"}"""))
        assertNull(SosProtocol.decodeControl("""{"v":1,"kind":"emergency","sosId":"x","action":"CANCEL","senderId":"TM-A"}"""))
        assertNull(SosProtocol.decodeEmergency("""{"v":1,"kind":"sos_ack","sosId":"x","originTrekId":"T","senderId":"TM-A"}"""))
        assertNull(SosProtocol.decodeAck("not json"))
    }
}
