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
        readMarkers: Map<String, Long>
    ): List<Conversation> {
        val peerByKey = peers.associateBy { PeerIdentity.normalize(it.peerId) }
        val onlineKeys = onlinePeerIds.map(PeerIdentity::normalize).toSet()
        val localKey = PeerIdentity.normalize(localNodeId)
        val reads = readMarkers.mapKeys { PeerIdentity.normalize(it.key) }
        val accumulator = LinkedHashMap<String, Summary>()

        messages.forEach { message ->
            if (!isVisibleChatMessage(message)) return@forEach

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
            val key = PeerIdentity.normalize(resolvedPartner)
            if (key.isBlank() || (!broadcast && key == localKey)) return@forEach

            val summary = accumulator.getOrPut(key) {
                Summary(peerId = resolvedPartner.trim())
            }

            if (message.createdAt >= summary.lastTimestamp) {
                summary.lastTimestamp = message.createdAt
                summary.lastMessage = preview(message)
            }
            if (!message.isOutgoing) {
                summary.unreadCount += if (message.createdAt > (reads[key] ?: 0L)) 1 else 0
                if (message.senderName.isNotBlank()) {
                    summary.lastIncomingSenderName = message.senderName.trim()
                }
            }
            if (message.trekId.isNotBlank()) {
                summary.trekIds += message.trekId.trim()
            }
        }

        return accumulator.map { (key, summary) ->
            val broadcast = key == PeerIdentity.normalize(Message.BROADCAST_DESTINATION)
            val peer = peerByKey[key]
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
                isOnline = if (broadcast) onlineKeys.isNotEmpty() else key in onlineKeys,
                isBroadcast = broadcast
            )
        }.sortedWith(
            compareByDescending<Conversation> { it.lastTimestamp }
                .thenBy { it.displayName.lowercase() }
        )
    }

    private fun isVisibleChatMessage(message: Message): Boolean =
        message.type == MessageType.TEXT ||
            message.type == MessageType.SOS ||
            message.type == MessageType.IMAGE_START

    private fun preview(message: Message): String {
        val body = when (message.type) {
            MessageType.IMAGE_START -> "📷 Photo"
            MessageType.SOS -> "SOS: ${message.payload}"
            else -> message.payload
        }.replace('\n', ' ').trim().take(PREVIEW_LIMIT)

        return if (message.isOutgoing) "You: $body" else body
    }

    private data class Summary(
        val peerId: String,
        var lastTimestamp: Long = Long.MIN_VALUE,
        var lastMessage: String = "",
        var unreadCount: Int = 0,
        var lastIncomingSenderName: String = "",
        val trekIds: MutableSet<String> = mutableSetOf()
    )
}
