package com.example.mini_project.domain.model

enum class TrekPrivacy {
    INVITE_ONLY,
    OPEN
}

data class Trek(
    val trekId: String,
    val trekName: String,
    val creatorId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "ACTIVE",
    val passkey: String? = null,
    val description: String = "",
    val privacyMode: TrekPrivacy = TrekPrivacy.INVITE_ONLY,
    val ownerId: String = creatorId,
    val archived: Boolean = false
) {
    val isActive: Boolean get() = status.equals("ACTIVE", ignoreCase = true) && !archived
}
