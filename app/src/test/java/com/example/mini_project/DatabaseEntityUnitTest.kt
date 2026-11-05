package com.example.mini_project

import com.example.mini_project.data.database.entity.MessageEntity
import com.example.mini_project.data.database.entity.PeerEntity
import com.example.mini_project.data.database.entity.RouteEntity
import com.example.mini_project.data.database.entity.TrekEntity
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.Trek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseEntityUnitTest {

    @Test
    fun testTrekEntityMapping() {
        val trek = Trek(
            trekId = "TRK-EVEREST",
            trekName = "Everest Base Camp 2026",
            creatorId = "TM-LEADER",
            status = "ACTIVE",
            passkey = "1234"
        )

        val entity = TrekEntity.fromDomain(trek)
        val domain = entity.toDomain()

        assertEquals(trek.trekId, domain.trekId)
        assertEquals(trek.trekName, domain.trekName)
        assertEquals(trek.creatorId, domain.creatorId)
        assertEquals(trek.status, domain.status)
        assertEquals(trek.passkey, domain.passkey)
    }

    @Test
    fun testPeerEntityMapping() {
        val peer = Peer(
            peerId = "TM-PEER1",
            displayName = "David",
            trekId = "TRK-1",
            connectionState = ConnectionState.CONNECTED,
            lastSeen = 123456789L,
            rssi = -62,
            batteryLevel = 90,
            bluetoothAddress = "AA:BB:CC:11:22:33"
        )

        val entity = PeerEntity.fromDomain(peer)
        val domain = entity.toDomain()

        assertEquals(peer.peerId, domain.peerId)
        assertEquals(peer.displayName, domain.displayName)
        assertEquals(peer.connectionState, domain.connectionState)
        assertEquals(peer.batteryLevel, domain.batteryLevel)
        assertEquals(peer.bluetoothAddress, domain.bluetoothAddress)
    }

    @Test
    fun testMessageEntityMapping() {
        val msg = Message(
            messageId = "msg_abc",
            senderId = "TM-A",
            senderName = "Alice",
            destinationId = "TM-B",
            trekId = "TRK-1",
            type = MessageType.TEXT,
            payload = "Water source located at mile 5",
            priority = PacketPriority.MEDIUM,
            ttl = 8,
            createdAt = 100000L,
            status = MessageStatus.QUEUED,
            retryCount = 1,
            hopCount = 2,
            isOutgoing = true
        )

        val entity = MessageEntity.fromDomain(msg)
        val domain = entity.toDomain()

        assertEquals(msg.messageId, domain.messageId)
        assertEquals(msg.payload, domain.payload)
        assertEquals(msg.priority, domain.priority)
        assertEquals(msg.status, domain.status)
        assertEquals(msg.retryCount, domain.retryCount)
        assertEquals(msg.hopCount, domain.hopCount)
        assertTrue(domain.isOutgoing)
    }

    @Test
    fun testRouteEntityMapping() {
        val route = Route(
            source = "A",
            destination = "D",
            path = listOf("A", "B", "C", "D"),
            hopCount = 3,
            isValid = true
        )

        val entity = RouteEntity.fromDomain(route)
        val domain = entity.toDomain()

        assertEquals(route.source, domain.source)
        assertEquals(route.destination, domain.destination)
        assertEquals(route.path, domain.path)
        assertEquals(3, domain.hopCount)
        assertTrue(domain.isValid)
    }

    @Test
    fun testRouteEntityWithMalformedPathJsonFallback() {
        // If pathJson in SQLite is corrupted (empty, commas only, or whitespace)
        val entityEmpty = RouteEntity(
            source = "NODE_1",
            destination = "NODE_2",
            pathJson = "",
            hopCount = 0,
            createdAt = 1000L,
            expiresAt = 2000L,
            isValid = true
        )
        val domainEmpty = entityEmpty.toDomain()
        assertEquals(listOf("NODE_1", "NODE_2"), domainEmpty.path)
        assertEquals(1, domainEmpty.hopCount)

        val entityCommas = RouteEntity(
            source = "A",
            destination = "B",
            pathJson = ", , ,",
            hopCount = -1,
            createdAt = 1000L,
            expiresAt = 2000L,
            isValid = true
        )
        val domainCommas = entityCommas.toDomain()
        assertEquals(listOf("A", "B"), domainCommas.path)
        assertEquals(1, domainCommas.hopCount)
    }

    @Test
    fun testCorruptedEnumValuesFallbackGracefully() {
        val corruptTrek = TrekEntity(
            trekId = "TRK-X",
            trekName = "Test",
            creatorId = "C1",
            createdAt = 100L,
            status = "UNKNOWN_STATUS",
            passkey = null,
            privacyMode = "CORRUPTED_ENUM_VAL"
        ).toDomain()
        assertEquals(com.example.mini_project.domain.model.TrekPrivacy.INVITE_ONLY, corruptTrek.privacyMode)

        val corruptMessage = MessageEntity(
            messageId = "M1",
            senderId = "S1",
            senderName = "Sender",
            destinationId = "D1",
            trekId = "TRK-1",
            type = "INVALID_TYPE_ENUM",
            payload = "Hello",
            priority = 1,
            ttl = 5,
            createdAt = 100L,
            status = "INVALID_STATUS_ENUM",
            retryCount = 0,
            hopCount = 0,
            isOutgoing = true
        ).toDomain()
        assertEquals(MessageType.TEXT, corruptMessage.type)
        assertEquals(MessageStatus.QUEUED, corruptMessage.status)
    }
}
