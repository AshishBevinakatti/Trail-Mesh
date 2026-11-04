package com.example.mini_project.mesh.checkpoint

import com.example.mini_project.domain.model.CheckpointCheckIn
import com.example.mini_project.domain.model.TrekCheckpoint
import org.json.JSONObject

object CheckpointProtocol {

    fun encodeCheckpoint(checkpoint: TrekCheckpoint): ByteArray {
        val json = JSONObject().apply {
            put("id", checkpoint.checkpointId)
            put("trekId", checkpoint.trekId)
            put("seq", checkpoint.sequenceNumber)
            put("name", checkpoint.name)
            put("lat", checkpoint.latitude)
            put("lon", checkpoint.longitude)
            put("alt", checkpoint.altitude)
            put("rad", checkpoint.radiusMeters.toDouble())
            put("cId", checkpoint.creatorId)
            put("cName", checkpoint.creatorName)
            put("time", checkpoint.createdAt)
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeCheckpoint(bytes: ByteArray): TrekCheckpoint? {
        return try {
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            TrekCheckpoint(
                checkpointId = json.getString("id"),
                trekId = json.getString("trekId"),
                sequenceNumber = json.getInt("seq"),
                name = json.getString("name"),
                latitude = json.getDouble("lat"),
                longitude = json.getDouble("lon"),
                altitude = json.optDouble("alt", 0.0),
                radiusMeters = json.optDouble("rad", 20.0).toFloat(),
                creatorId = json.getString("cId"),
                creatorName = json.getString("cName"),
                createdAt = json.optLong("time", System.currentTimeMillis())
            )
        } catch (e: Exception) {
            null
        }
    }

    fun encodeCheckIn(checkIn: CheckpointCheckIn): ByteArray {
        val json = JSONObject().apply {
            put("cpId", checkIn.checkpointId)
            put("trekId", checkIn.trekId)
            put("hId", checkIn.hikerId)
            put("hName", checkIn.hikerName)
            put("time", checkIn.checkedInAt)
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeCheckIn(bytes: ByteArray): CheckpointCheckIn? {
        return try {
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            CheckpointCheckIn(
                checkpointId = json.getString("cpId"),
                trekId = json.getString("trekId"),
                hikerId = json.getString("hId"),
                hikerName = json.getString("hName"),
                checkedInAt = json.optLong("time", System.currentTimeMillis())
            )
        } catch (e: Exception) {
            null
        }
    }
}
