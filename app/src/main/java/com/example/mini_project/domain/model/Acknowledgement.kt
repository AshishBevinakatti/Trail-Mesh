package com.example.mini_project.domain.model

data class Acknowledgement(
    val messageId: String,
    val senderId: String,       // Node sending the ACK
    val receiverId: String,     // Target node receiving the ACK
    val isEndToEnd: Boolean,    // true = Destination reached; false = Hop-ACK from next relay
    val status: MessageStatus = if (isEndToEnd) MessageStatus.DELIVERED else MessageStatus.FORWARDED,
    val timestamp: Long = System.currentTimeMillis()
)
