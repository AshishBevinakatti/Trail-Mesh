package com.example.mini_project.domain.model

data class Trek(
    val trekId: String,
    val trekName: String,
    val creatorId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "ACTIVE",
    val passkey: String? = null
)
