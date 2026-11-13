package com.example.mini_project

import com.example.mini_project.data.database.entity.RouteEntity
import com.example.mini_project.data.database.entity.SosIncidentEntity
import com.example.mini_project.data.database.entity.MemberEventEntity
import com.example.mini_project.domain.model.SosStatus
import com.example.mini_project.domain.model.MemberEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying that corrupted, malformed, or unexpected database
 * records and startup state are safely handled without throwing uncaught
 * exceptions that could crash the application or prevent it from opening.
 */
class StartupResilienceUnitTest {

    @Test
    fun testCorruptRouteDoesNotCrashStartup() {
        val malformedPathJsons = listOf(
            "",
            "   ",
            ",,,",
            ", , ,",
            "SINGLE_NODE"
        )

        for (malformed in malformedPathJsons) {
            val entity = RouteEntity(
                source = "LOCAL",
                destination = "REMOTE",
                pathJson = malformed,
                hopCount = 0,
                createdAt = 1000L,
                expiresAt = 2000L,
                isValid = true
            )
            val domain = entity.toDomain()
            assertNotNull(domain)
            assertTrue("Path must not be empty", domain.path.isNotEmpty())
            assertTrue("Hop count must be positive", domain.hopCount >= 1)
        }
    }

    @Test
    fun testCorruptedSosStatusDoesNotCrashStartup() {
        val corruptSos = SosIncidentEntity(
            sosId = "SOS-1",
            trekId = "TRK-1",
            senderId = "S1",
            senderName = "Hiker",
            createdAt = 1000L,
            latitude = 12.9716,
            longitude = 77.5946,
            locationAccuracyMeters = 5.0f,
            locationAgeMs = 100L,
            message = "Help",
            status = "UNKNOWN_NONEXISTENT_STATUS_FROM_CORRUPT_DB",
            escalationDeadline = 5000L,
            updatedAt = 1000L,
            origin = false,
            escalationBroadcastAt = null
        ).toDomain()

        assertNotNull(corruptSos)
        assertEquals(SosStatus.ACTIVE, corruptSos.status)
    }

    @Test
    fun testCorruptedMemberEventTypeDoesNotCrashStartup() {
        val corruptEvent = MemberEventEntity(
            eventId = "EVT-1",
            trekId = "TRK-1",
            actorId = "A1",
            actorName = "Bob",
            type = "UNKNOWN_CORRUPTED_EVENT_TYPE",
            timestamp = 1000L,
            lastSeen = 500L,
            latitude = null,
            longitude = null,
            resolved = false
        ).toDomain()

        assertNotNull(corruptEvent)
        assertEquals(MemberEventType.DISCONNECTED, corruptEvent.type)
    }

    @Test
    fun testValidRouteRoundTrip() {
        val entity = RouteEntity(
            source = "A",
            destination = "C",
            pathJson = "A,B,C",
            hopCount = 2,
            createdAt = 1000L,
            expiresAt = 5000L,
            isValid = true
        )
        val domain = entity.toDomain()
        assertEquals(listOf("A", "B", "C"), domain.path)
        assertEquals(2, domain.hopCount)
    }
}
