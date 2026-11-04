package com.example.mini_project.map

import com.example.mini_project.map.catalog.KarnatakaTrekCatalog
import com.example.mini_project.map.model.OfflineRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMapTest {

    @Test
    fun testKarnatakaTrekCatalogLoaded() {
        val regions = KarnatakaTrekCatalog.REGIONS
        assertTrue("Catalog should contain regions", regions.isNotEmpty())

        val kudremukh = regions.find { it.id == "kudremukh" }
        assertNotNull("Kudremukh should be in catalog", kudremukh)
        assertTrue(kudremukh!!.estimatedTiles > 0)
        assertTrue(kudremukh.estimatedSizeMb > 0.0)

        // Kudremukh peak is at ~13.1292, 75.2678
        assertTrue(
            "Kudremukh region must contain peak coordinate",
            kudremukh.containsPoint(13.1292, 75.2678)
        )
        assertFalse(
            "Kudremukh region must not contain Bangalore coordinate",
            kudremukh.containsPoint(12.9716, 77.5946)
        )
    }

    @Test
    fun testOfflineRegionJsonSerialization() {
        val original = OfflineRegion(
            id = "test_custom_1",
            name = "Test Trail",
            description = "Test trail description",
            north = 13.5,
            south = 13.2,
            east = 75.8,
            west = 75.4,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 500,
            estimatedSizeMb = 8.0,
            isPredefined = false,
            downloadedAt = 1700000000000L,
            isDownloaded = true
        )

        val json = original.toJson()
        val parsed = OfflineRegion.fromJson(json)

        assertEquals(original.id, parsed.id)
        assertEquals(original.name, parsed.name)
        assertEquals(original.description, parsed.description)
        assertEquals(original.north, parsed.north, 0.0001)
        assertEquals(original.south, parsed.south, 0.0001)
        assertEquals(original.east, parsed.east, 0.0001)
        assertEquals(original.west, parsed.west, 0.0001)
        assertEquals(original.minZoom, parsed.minZoom)
        assertEquals(original.maxZoom, parsed.maxZoom)
        assertEquals(original.estimatedTiles, parsed.estimatedTiles)
        assertEquals(original.estimatedSizeMb, parsed.estimatedSizeMb, 0.001)
        assertEquals(original.isPredefined, parsed.isPredefined)
        assertEquals(original.downloadedAt, parsed.downloadedAt)
        assertEquals(original.isDownloaded, parsed.isDownloaded)
    }
}
