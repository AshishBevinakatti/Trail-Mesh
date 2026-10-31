package com.example.mini_project.domain.conversation

import com.example.mini_project.domain.model.Conversation
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.PeerIdentity

/**
 * Builds inbox summaries from the persisted message history. This is a pure
 * function so it can be unit-tested without Android or SQLite.
 */
object ConversationBuilder {

    private const val PREVIEW_LIMIT = 120

    fun build(
        messages: List<Message>,
        peers: List<Peer>,
        onlinePeerIds: Set<String>,
        localNodeId: String,
        readMarkers: Map<String, Long>,
        /**
         * null preserves the legacy "all history" inbox used by existing
         * callers/tests. A non-null value restricts history to exactly one
         * trek (or [Message.GENERAL_TREK_ID]) and makes that trek part of the
         * conversation identity.
         */
        trekScope: String? = null,
        /**
         * Split every trek into its own row while still returning all history.
         * This is the cross-trek inbox used by the Chats screen; identity and
         * read markers stay keyed by (trek, peer).
         */
        groupByTrek: Boolean = false
    ): List<Conversation> {
        val peerByKey = peers.associateBy { PeerIdentity.normalize(it.peerId) }
        val onlineKeys = onlinePeerIds.map(PeerIdentity::normalize).toSet()
        val localKey = PeerIdentity.normalize(localNodeId)
        val reads = readMarkers.mapKeys { PeerIdentity.normalize(it.key) }
        val accumulator = LinkedHashMap<String, Summary>()
        val scoped = trekScope != null

        messages.forEach { message ->
            if (!isVisibleChatMessage(message)) return@forEach
            if (scoped && !sameTrekScope(message.trekId, trekScope!!)) return@forEach

            val rawPartner = if (message.isOutgoing) {
                message.destinationId
            } else {
                message.senderId
            }
            if (rawPartner.isBlank()) return@forEach

            val broadcast = message.isBroadcast ||
                rawPartner.trim().equals(Message.BROADCAST_DESTINATION, ignoreCase = true)

            val resolvedPartner = if (broadcast) {
                Message.BROADCAST_DESTINATION
            } else {
                PeerIdentity.resolve(rawPartner, peers)
            }
            val peerKey = PeerIdentity.normalize(resolvedPartner)
            if (peerKey.isBlank() || (!broadcast && peerKey == localKey)) return@forEach

            val scopeId = when {
                scoped -> trekScope!!
                groupByTrek -> message.trekId.trim()
                    .ifBlank { Message.GENERAL_TREK_ID }
                    .let { if (Message.isGeneralTrek(it)) Message.GENERAL_TREK_ID else it.uppercase() }
                else -> null
            }
            val key = if (scopeId != null) {
                Conversation.conversationKey(scopeId, resolvedPartner)
            } else {
                peerKey
            }

            val summary = accumulator.getOrPut(key) {
                Summary(peerId = resolvedPartner.trim(), trekId = scopeId)
            }

            if (message.createdAt >= summary.lastTimestamp) {
                summary.lastTimestamp = message.createdAt
                summary.lastMessage = preview(message)
            }
            if (!message.isOutgoing) {
                val scopedRead = if (scopeId != null) reads[PeerIdentity.normalize(key)] else null
                val legacyRead = reads[peerKey]
                val readAt = scopedRead ?: legacyRead ?: 0L
                summary.unreadCount += if (message.createdAt > readAt) 1 else 0
                if (message.senderName.isNotBlank()) {
                    summary.lastIncomingSenderName = message.senderName.trim()
                }
            }
            if (message.trekId.isNotBlank()) {
                summary.trekIds += message.trekId.trim()
            }
        }

        return accumulator.map { (key, summary) ->
            val broadcast = PeerIdentity.normalize(summary.peerId) ==
                PeerIdentity.normalize(Message.BROADCAST_DESTINATION)
            val peer = peerByKey[PeerIdentity.normalize(summary.peerId)]
            val peerName = peer?.displayName?.trim().orEmpty()
            val name = when {
                broadcast -> "Trek Broadcast"
                peerName.isNotBlank() -> peerName
                summary.lastIncomingSenderName.isNotBlank() -> summary.lastIncomingSenderName
                else -> "Hiker ${summary.peerId}"
            }
            Conversation(
                peerId = if (broadcast) Message.BROADCAST_DESTINATION else (peer?.peerId ?: summary.peerId),
                displayName = name,
                lastMessage = summary.lastMessage,
                lastTimestamp = summary.lastTimestamp,
                unreadCount = summary.unreadCount,
                trekIds = summary.trekIds,
                isOnline = if (broadcast) onlineKeys.isNotEmpty() else PeerIdentity.normalize(summary.peerId) in onlineKeys,
                isBroadcast = broadcast,
                trekId = summary.trekId ?: Message.GENERAL_TREK_ID
            )
        }.sortedWith(
            compareByDescending<Conversation> { it.lastTimestamp }
                .thenBy { it.displayName.lowercase() }
        )
    }

    /** General history and the legacy DEFAULT namespace are the same inbox. */
    private fun sameTrekScope(messageTrekId: String, scope: String): Boolean =
        if (Message.isGeneralTrek(scope)) {
            Message.isGeneralTrek(messageTrekId)
        } else {
            messageTrekId.equals(scope, ignoreCase = true)
        }

    private fun isVisibleChatMessage(message: Message): Boolean =
        message.type == MessageType.TEXT ||
            message.type == MessageType.SOS ||
            message.type == MessageType.EMERGENCY_BROADCAST ||
            message.type == MessageType.IMAGE_START

    private fun preview(message: Message): String {
        val body = when (message.type) {
            MessageType.IMAGE_START -> "Photo"
            MessageType.SOS -> "SOS: ${message.payload}"
            MessageType.EMERGENCY_BROADCAST -> "EMERGENCY: ${message.payload}"
            else -> message.payload
        }.replace('\n', ' ').trim().take(PREVIEW_LIMIT)

        return if (message.isOutgoing) "You: $body" else body
    }

    private data class Summary(
        val peerId: String,
        val trekId: String? = null,
        var lastTimestamp: Long = Long.MIN_VALUE,
        var lastMessage: String = "",
        var unreadCount: Int = 0,
        var lastIncomingSenderName: String = "",
        val trekIds: MutableSet<String> = mutableSetOf()
    )
}
