package com.example.mini_project.map.model

import org.json.JSONObject
import org.osmdroid.util.BoundingBox

/**
 * Metadata for a pre-configured or user-defined offline map region.
 */
data class OfflineRegion(
    val id: String,
    val name: String,
    val description: String,
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val estimatedTiles: Int,
    val estimatedSizeMb: Double,
    val isPredefined: Boolean = true,
    val downloadedAt: Long = 0L,
    val isDownloaded: Boolean = false
) {
    fun toBoundingBox(): BoundingBox {
        return BoundingBox(north, east, south, west)
    }

    fun containsPoint(lat: Double, lon: Double): Boolean {
        return lat in south..north && lon in west..east
    }

    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("name", name)
            put("description", description)
            put("north", north)
            put("south", south)
            put("east", east)
            put("west", west)
            put("minZoom", minZoom)
            put("maxZoom", maxZoom)
            put("estimatedTiles", estimatedTiles)
            put("estimatedSizeMb", estimatedSizeMb)
            put("isPredefined", isPredefined)
            put("downloadedAt", downloadedAt)
            put("isDownloaded", isDownloaded)
        }
    }

    companion object {
        fun fromJson(json: JSONObject): OfflineRegion {
            return OfflineRegion(
                id = json.getString("id"),
                name = json.getString("name"),
                description = json.optString("description", ""),
                north = json.getDouble("north"),
                south = json.getDouble("south"),
                east = json.getDouble("east"),
                west = json.getDouble("west"),
                minZoom = json.optInt("minZoom", 10),
                maxZoom = json.optInt("maxZoom", 15),
                estimatedTiles = json.optInt("estimatedTiles", 0),
                estimatedSizeMb = json.optDouble("estimatedSizeMb", 0.0),
                isPredefined = json.optBoolean("isPredefined", true),
                downloadedAt = json.optLong("downloadedAt", 0L),
                isDownloaded = json.optBoolean("isDownloaded", false)
            )
        }
    }
}
