package com.example.mini_project

import com.example.mini_project.domain.conversation.ConversationBuilder
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.PeerIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationBuilderUnitTest {

    @Test
    fun groupsByPeerAndSortsByLatestMessage() {
        val alice = peer("TM-ALICE", "Alice")
        val bob = peer("TM-BOB", "Bob")
        val messages = listOf(
            message("1", "TM-ME", "TM-ALICE", "Hi Alice", outgoing = true, createdAt = 1_000),
            message("2", "TM-ALICE", "TM-ME", "Hello back", outgoing = false, createdAt = 2_000),
            message("3", "TM-ME", "TM-BOB", "Hi Bob", outgoing = true, createdAt = 3_000)
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice, bob),
            onlinePeerIds = setOf("TM-ALICE"),
            localNodeId = "TM-ME",
            readMarkers = emptyMap()
        )

        assertEquals(listOf("TM-BOB", "TM-ALICE"), result.map { it.peerId })
        assertEquals("Alice", result[1].displayName)
        assertEquals("Hello back", result[1].lastMessage)
        assertEquals(1, result[1].unreadCount)
        assertTrue(result[1].isOnline)
        assertFalse(result[0].isOnline)
        assertEquals("You: Hi Bob", result[0].lastMessage)
    }

    @Test
    fun keepsBroadcastSeparateFromDirectChats() {
        val alice = peer("TM-ALICE", "Alice")
        val messages = listOf(
            message(
                "1",
                "TM-ALICE",
                Message.BROADCAST_DESTINATION,
                "Water at camp",
                outgoing = false,
                createdAt = 1_000
            ),
            message("2", "TM-ALICE", "TM-ME", "Direct hello", outgoing = false, createdAt = 2_000)
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice),
            onlinePeerIds = setOf("TM-ALICE"),
            localNodeId = "TM-ME",
            readMarkers = emptyMap()
        )

        assertEquals(2, result.size)
        val direct = result.first { !it.isBroadcast }
        val broadcast = result.first { it.isBroadcast }
        assertEquals("TM-ALICE", direct.peerId)
        assertEquals("Trek Broadcast", broadcast.displayName)
        assertEquals(1, direct.unreadCount)
        assertEquals(1, broadcast.unreadCount)
    }

    @Test
    fun resolvesBluetoothAddressToPeerId() {
        val alice = peer("TM-ALICE", "Alice", address = "AA:BB:CC:01")
        val messages = listOf(
            message("1", "AA:BB:CC:01", "TM-ME", "From radio address", outgoing = false, createdAt = 1_000)
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = emptyMap()
        )

        assertEquals(1, result.size)
        assertEquals("TM-ALICE", result[0].peerId)
        assertEquals("Alice", result[0].displayName)
    }

    @Test
    fun ignoresControlAndChunkMessagesButKeepsImagePreview() {
        val alice = peer("TM-ALICE", "Alice")
        val messages = listOf(
            message("1", "TM-ALICE", "TM-ME", "image/path", outgoing = false, createdAt = 1_000, type = MessageType.IMAGE_CHUNK),
            message("2", "TM-ALICE", "TM-ME", "image/path", outgoing = false, createdAt = 2_000, type = MessageType.IMAGE_START),
            message("3", "TM-ALICE", "TM-ME", "control", outgoing = false, createdAt = 3_000, type = MessageType.PEER_INFO)
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = emptyMap()
        )

        assertEquals(1, result.size)
        assertEquals("Photo", result[0].lastMessage)
        assertEquals(1, result[0].unreadCount)
        assertEquals(2_000L, result[0].lastTimestamp)
    }

    @Test
    fun unreadCountRespectsReadMarker() {
        val alice = peer("TM-ALICE", "Alice")
        val messages = listOf(
            message("1", "TM-ALICE", "TM-ME", "old", outgoing = false, createdAt = 1_000),
            message("2", "TM-ALICE", "TM-ME", "new", outgoing = false, createdAt = 3_000)
        )

        val readBeforeAll = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = mapOf("TM-ALICE" to 500L)
        ).single()
        val readThroughOld = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = mapOf(PeerIdentity.normalize("tm-alice") to 2_000L)
        ).single()

        assertEquals(2, readBeforeAll.unreadCount)
        assertEquals(1, readThroughOld.unreadCount)
    }

    @Test
    fun groupByTrekKeepsSamePeerConversationsSeparate() {
        val alice = peer("TM-ALICE", "Alice")
        val messages = listOf(
            message("1", "TM-ALICE", "TM-ME", "general hello", outgoing = false, createdAt = 1_000)
                .copy(trekId = Message.GENERAL_TREK_ID),
            message("2", "TM-ALICE", "TM-ME", "trek hello", outgoing = false, createdAt = 2_000)
                .copy(trekId = "TRK-2")
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = listOf(alice),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = emptyMap(),
            groupByTrek = true
        )

        assertEquals(2, result.size)
        assertEquals(listOf("TRK-2", Message.GENERAL_TREK_ID), result.map { it.trekId })
        assertTrue(result.all { it.peerId == "TM-ALICE" })
        assertTrue(result[0].conversationId != result[1].conversationId)
    }

    @Test
    fun ambiguousPrefixesAreNotMerged() {
        val short = peer("TM-AB", "Short")
        val long = peer("TM-ABC", "Long")
        val messages = listOf(
            message("1", "TM-A", "TM-ME", "legacy unknown", outgoing = false, createdAt = 1_000)
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = listOf(short, long),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = emptyMap()
        )

        assertEquals(1, result.size)
        assertEquals("TM-A", result[0].peerId)
        assertEquals("Hiker TM-A", result[0].displayName)
    }

    @Test
    fun ignoresMessagesFromSelf() {
        val messages = listOf(
            message("1", "TM-ME", "TM-ME", "note to self", outgoing = false, createdAt = 1_000)
        )

        val result = ConversationBuilder.build(
            messages = messages,
            peers = emptyList(),
            onlinePeerIds = emptySet(),
            localNodeId = "TM-ME",
            readMarkers = emptyMap()
        )

        assertTrue(result.isEmpty())
    }

    private fun peer(
        id: String,
        name: String,
        address: String? = null
    ) = Peer(
        peerId = id,
        displayName = name,
        lastSeen = 1L,
        bluetoothAddress = address
    )

    private fun message(
        id: String,
        senderId: String,
        destinationId: String,
        payload: String,
        outgoing: Boolean,
        createdAt: Long,
        type: MessageType = MessageType.TEXT,
        senderName: String = ""
    ) = Message(
        messageId = id,
        senderId = senderId,
        senderName = senderName,
        destinationId = destinationId,
        trekId = "TRK-1",
        type = type,
        payload = payload,
        createdAt = createdAt,
        isOutgoing = outgoing
    )
}
