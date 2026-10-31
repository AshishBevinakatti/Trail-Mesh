package com.example.mini_project

import com.example.mini_project.domain.model.MemberEvent
import com.example.mini_project.domain.model.MemberEventType
import com.example.mini_project.mesh.presence.MemberEventProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemberEventProtocolUnitTest {

    @Test
    fun roundTripsDisconnectEvent() {
        val event = MemberEvent(
            eventId = "D|TRK-1|TM-ALICE|1234",
            trekId = "TRK-1",
            actorId = "TM-ALICE",
            actorName = "Alice",
            type = MemberEventType.DISCONNECTED,
            timestamp = 5_000L,
            lastSeen = 4_000L
        )

        val decoded = MemberEventProtocol.decode(MemberEventProtocol.encode(event))

        assertEquals(event.eventId, decoded?.eventId)
        assertEquals(event.trekId, decoded?.trekId)
        assertEquals(event.actorId, decoded?.actorId)
        assertEquals(event.actorName, decoded?.actorName)
        assertEquals(event.type, decoded?.type)
        assertEquals(event.timestamp, decoded?.timestamp)
        assertEquals(event.lastSeen, decoded?.lastSeen)
    }

    @Test
    fun roundTripsResolvedReconnectEvent() {
        val event = MemberEvent(
            eventId = "R|TRK-1|TM-ALICE|5",
            trekId = "TRK-1",
            actorId = "TM-ALICE",
            actorName = "",
            type = MemberEventType.RECONNECTED,
            timestamp = 9_000L,
            resolved = true
        )

        val decoded = MemberEventProtocol.decode(MemberEventProtocol.encode(event))

        assertEquals(MemberEventType.RECONNECTED, decoded?.type)
        assertTrue(decoded?.resolved == true)
        assertNull(decoded?.lastSeen)
    }

    @Test
    fun rejectsMalformedPayloads() {
        assertNull(MemberEventProtocol.decode("not json".toByteArray()))
        assertNull(MemberEventProtocol.decode("""{"v":2,"eventId":"x"}""".toByteArray()))
        assertNull(
            MemberEventProtocol.decode(
                """{"v":1,"eventId":"","trekId":"TRK-1","actorId":"TM-A","type":"RECONNECTED"}"""
                    .toByteArray()
            )
        )
        assertNull(
            MemberEventProtocol.decode(
                """{"v":1,"eventId":"x","trekId":"TRK-1","actorId":"TM-A","type":"UNKNOWN"}"""
                    .toByteArray()
            )
        )
    }
}
