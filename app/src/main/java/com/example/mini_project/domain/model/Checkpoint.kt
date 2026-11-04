package com.example.mini_project.domain.model

data class TrekCheckpoint(
    val checkpointId: String,
    val trekId: String,
    val sequenceNumber: Int,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val radiusMeters: Float = 20.0f,
    val creatorId: String,
    val creatorName: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class CheckpointCheckIn(
    val checkpointId: String,
    val trekId: String,
    val hikerId: String,
    val hikerName: String,
    val checkedInAt: Long = System.currentTimeMillis()
)
