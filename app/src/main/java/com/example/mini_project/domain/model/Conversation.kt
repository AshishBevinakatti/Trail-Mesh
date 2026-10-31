package com.example.mini_project.domain.model

/**
 * One row in a chat inbox.
 *
 * [peerId] is the canonical peer identifier used to open the chat screen.
 * [trekId] is the conversation owner. It is part of conversation uniqueness:
 * the same two people in two treks are two separate conversations. General
 * chats use [Message.GENERAL_TREK_ID].
 */
data class Conversation(
    val peerId: String,
    val displayName: String,
    val lastMessage: String,
    val lastTimestamp: Long,
    val unreadCount: Int,
    val trekIds: Set<String> = emptySet(),
    val isOnline: Boolean = false,
    val isBroadcast: Boolean = false,
    val trekId: String = Message.GENERAL_TREK_ID
) {
    val conversationId: String
        get() = conversationKey(trekId, peerId)

    companion object {
        fun conversationKey(trekId: String?, peerId: String): String =
            "${(trekId ?: Message.GENERAL_TREK_ID).trim().uppercase()}|" +
                PeerIdentity.normalize(peerId)
    }
}
