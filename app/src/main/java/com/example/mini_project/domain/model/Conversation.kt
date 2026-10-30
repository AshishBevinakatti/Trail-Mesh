package com.example.mini_project.domain.model

/**
 * One row in the Chats inbox.
 *
 * [peerId] is the canonical peer identifier used to open the existing chat
 * screen. Broadcast messages share the [Message.BROADCAST_DESTINATION] thread.
 */
data class Conversation(
    val peerId: String,
    val displayName: String,
    val lastMessage: String,
    val lastTimestamp: Long,
    val unreadCount: Int,
    val trekIds: Set<String> = emptySet(),
    val isOnline: Boolean = false,
    val isBroadcast: Boolean = false
)
