package com.example.mini_project

import com.example.mini_project.domain.conversation.ConversationBuilder
import com.example.mini_project.domain.model.Conversation
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.Peer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrekChatIsolationUnitTest {

    private val me = "TM-ME"
    private val rahul = Peer(peerId = "TM-RAHUL", displayName = "Rahul", lastSeen = 100_000L)
    private val rohan = Peer(peerId = "TM-ROHAN", displayName = "Rohan", lastSeen = 100_000L)

    @Test
    fun samePeerInDifferentTreksGeneratesDistinctConversationKeys() {
        val keyTrekA = Conversation.conversationKey("TRK-KUDREMUKH", rahul.peerId)
        val keyTrekB = Conversation.conversationKey("TRK-NANDI-HILLS", rahul.peerId)
        val keyGeneral = Conversation.conversationKey(Message.GENERAL_TREK_ID, rahul.peerId)

        assertNotEquals(keyTrekA, keyTrekB)
        assertNotEquals(keyTrekA, keyGeneral)
        assertNotEquals(keyTrekB, keyGeneral)

        assertTrue(keyTrekA.startsWith("TRK-KUDREMUKH|"))
        assertTrue(keyTrekB.startsWith("TRK-NANDI-HILLS|"))
        assertTrue(keyGeneral.startsWith("${Message.GENERAL_TREK_ID}|"))
    }

    @Test
    fun conversationsAreStrictlyIsolatedByTrek() {
        val messages = listOf(
            // Trek A messages between Me and Rahul
            Message(
                messageId = "msg-1",
                senderId = rahul.peerId,
                senderName = rahul.displayName,
                destinationId = me,
                trekId = "TRK-KUDREMUKH",
                type = MessageType.TEXT,
                payload = "Kudremukh peak reached!",
                createdAt = 1_000L,
                isOutgoing = false
            ),
            // Trek B messages between Me and Rahul
            Message(
                messageId = "msg-2",
                senderId = rahul.peerId,
                senderName = rahul.displayName,
                destinationId = me,
                trekId = "TRK-NANDI-HILLS",
                type = MessageType.TEXT,
                payload = "Nandi Hills sunrise was amazing!",
                createdAt = 2_000L,
                isOutgoing = false
            ),
            // General inbox message from Rohan
            Message(
                messageId = "msg-3",
                senderId = rohan.peerId,
                senderName = rohan.displayName,
                destinationId = me,
                trekId = Message.GENERAL_TREK_ID,
                type = MessageType.TEXT,
                payload = "Hey let's hike next weekend",
                createdAt = 3_000L,
                isOutgoing = false
            )
        )

        // Build with groupByTrek = true
        val allConversations = ConversationBuilder.build(
            messages = messages,
            peers = listOf(rahul, rohan),
            onlinePeerIds = setOf(rahul.peerId),
            localNodeId = me,
            readMarkers = emptyMap(),
            groupByTrek = true
        )

        assertEquals(3, allConversations.size)

        val trekAConv = allConversations.firstOrNull { it.trekId == "TRK-KUDREMUKH" }
        val trekBConv = allConversations.firstOrNull { it.trekId == "TRK-NANDI-HILLS" }
        val generalConv = allConversations.firstOrNull { it.trekId == Message.GENERAL_TREK_ID }

        // Verify distinct isolation
        assertEquals("Kudremukh peak reached!", trekAConv?.lastMessage)
        assertEquals("Nandi Hills sunrise was amazing!", trekBConv?.lastMessage)
        assertEquals("Hey let's hike next weekend", generalConv?.lastMessage)

        assertEquals("TRK-KUDREMUKH|TM-RAHUL", trekAConv?.conversationId)
        assertEquals("TRK-NANDI-HILLS|TM-RAHUL", trekBConv?.conversationId)
        assertEquals("${Message.GENERAL_TREK_ID}|TM-ROHAN", generalConv?.conversationId)
    }

    @Test
    fun homeGeneralInboxExcludesTrekSpecificConversationsWhenFiltered() {
        val messages = listOf(
            Message(
                messageId = "msg-1",
                senderId = rahul.peerId,
                senderName = "Rahul",
                destinationId = me,
                trekId = "TRK-KUDREMUKH",
                type = MessageType.TEXT,
                payload = "Trek secret route",
                createdAt = 1_000L,
                isOutgoing = false
            ),
            Message(
                messageId = "msg-2",
                senderId = rohan.peerId,
                senderName = "Rohan",
                destinationId = me,
                trekId = Message.GENERAL_TREK_ID,
                type = MessageType.TEXT,
                payload = "General chat msg",
                createdAt = 2_000L,
                isOutgoing = false
            )
        )

        val allConversations = ConversationBuilder.build(
            messages = messages,
            peers = listOf(rahul, rohan),
            onlinePeerIds = emptySet(),
            localNodeId = me,
            readMarkers = emptyMap(),
            groupByTrek = true
        )

        // Home general inbox filters for GENERAL trek
        val generalInbox = allConversations.filter {
            it.trekId.equals(Message.GENERAL_TREK_ID, ignoreCase = true)
        }

        assertEquals(1, generalInbox.size)
        assertEquals(rohan.peerId, generalInbox[0].peerId)
        assertEquals("General chat msg", generalInbox[0].lastMessage)

        // Trek dashboard for Kudremukh filters for TRK-KUDREMUKH
        val kudremukhInbox = allConversations.filter {
            it.trekId.equals("TRK-KUDREMUKH", ignoreCase = true)
        }
        assertEquals(1, kudremukhInbox.size)
        assertEquals(rahul.peerId, kudremukhInbox[0].peerId)
        assertEquals("Trek secret route", kudremukhInbox[0].lastMessage)
    }

    @Test
    fun unreadCountsAreCalculatedPerTrekConversation() {
        val messages = listOf(
            // Trek A has 2 unread messages
            Message(messageId = "1", senderId = rahul.peerId, senderName = "Rahul", destinationId = me, trekId = "TRK-A", type = MessageType.TEXT, payload = "Msg 1", createdAt = 1_000L, isOutgoing = false),
            Message(messageId = "2", senderId = rahul.peerId, senderName = "Rahul", destinationId = me, trekId = "TRK-A", type = MessageType.TEXT, payload = "Msg 2", createdAt = 2_000L, isOutgoing = false),
            // Trek B has 1 unread message from the same person
            Message(messageId = "3", senderId = rahul.peerId, senderName = "Rahul", destinationId = me, trekId = "TRK-B", type = MessageType.TEXT, payload = "Msg 3", createdAt = 3_000L, isOutgoing = false)
        )

        // User read Trek A up to 1_500L (so only Msg 2 is unread in Trek A)
        // User hasn't read Trek B (so Msg 3 is unread in Trek B)
        val readMarkers = mapOf(
            Conversation.conversationKey("TRK-A", rahul.peerId) to 1_500L
        )

        val conversations = ConversationBuilder.build(
            messages = messages,
            peers = listOf(rahul),
            onlinePeerIds = emptySet(),
            localNodeId = me,
            readMarkers = readMarkers,
            groupByTrek = true
        )

        val convA = conversations.first { it.trekId == "TRK-A" }
        val convB = conversations.first { it.trekId == "TRK-B" }

        // Trek A unread count = 1 (Msg 2 only)
        assertEquals(1, convA.unreadCount)

        // Trek B unread count = 1 (Msg 3)
        assertEquals(1, convB.unreadCount)
    }
}
