package com.example.mini_project.domain.model

data class Message(
    val messageId: String,
    val senderId: String,
    val senderName: String = "",
    val destinationId: String, // Target Peer ID or BROADCAST_ID
    val trekId: String,
    val type: MessageType = MessageType.TEXT,
    val payload: String,
    val priority: PacketPriority = PacketPriority.MEDIUM,
    val ttl: Int = 8,
    val createdAt: Long = System.currentTimeMillis(),
    val status: MessageStatus = MessageStatus.QUEUED,
    val retryCount: Int = 0,
    val hopCount: Int = 0,
    val isOutgoing: Boolean = true
) {
    companion object {
        const val BROADCAST_DESTINATION = "BROADCAST"
        const val DEFAULT_TTL = 8
        const val MAX_RETRIES = 5

        /** Chat history that is not owned by a trek lives in this namespace. */
        const val GENERAL_TREK_ID = "DEFAULT_TREK"

        fun isGeneralTrek(trekId: String?): Boolean =
            trekId.isNullOrBlank() || trekId.equals(GENERAL_TREK_ID, ignoreCase = true)
    }

    val isBroadcast: Boolean
        get() = destinationId == BROADCAST_DESTINATION

    val isGroupText: Boolean
        get() = isBroadcast && isOutgoing && type == MessageType.TEXT

    // Older builds wrote DELIVERED for outgoing group broadcasts without an ACK.
    val displayStatus: MessageStatus
        get() = if (isOutgoing && isBroadcast && status == MessageStatus.DELIVERED) {
            MessageStatus.BROADCAST_UNCONFIRMED
        } else status

    val isSos: Boolean
        get() = type == MessageType.SOS || priority == PacketPriority.HIGH

    val isImage: Boolean
        get() = type == MessageType.IMAGE_START ||
                type == MessageType.IMAGE_CHUNK ||
                type == MessageType.IMAGE_END
}
