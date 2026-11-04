package com.example.mini_project.map

import android.content.Context
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex
import java.io.File

object MapConfig {

    private var isInitialized = false

    /**
     * Esri World Topo Map:
     * - 100% Free, NO API Key needed, NO watermarks.
     * - NO 403 volunteer-server rate-limiting blocks.
     * - High-resolution topographic relief, contour elevations, roads, and trails.
     * - Efficient JPEG compression (~2.5 KB per tile) for fast offline downloads.
     */
    val ESRI_WORLD_TOPO: ITileSource = object : OnlineTileSourceBase(
        "EsriWorldTopo",
        0,
        18,
        256,
        ".jpg",
        arrayOf(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/",
            "https://services.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val zoom = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$zoom/$y/$x"
        }
    }

    fun initialize(context: Context) {
        if (isInitialized) return

        val appContext = context.applicationContext
        val config = Configuration.getInstance()

        try {
            val prefs = appContext.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
            config.load(appContext, prefs)
        } catch (e: Exception) {
            // Fallback if preferences fail
        }

        config.userAgentValue = "TrailMesh/1.7.1 (https://github.com/AshishBevinakatti/TrailMesh-Releases; contact@trailmesh.org)"
        config.userAgentHttpHeader = "User-Agent"

        val osmDir = File(appContext.filesDir, "osmdroid")
        if (!osmDir.exists()) {
            osmDir.mkdirs()
        }
        val tileCacheDir = File(appContext.cacheDir, "osmdroid_tiles")
        if (!tileCacheDir.exists()) {
            tileCacheDir.mkdirs()
        }

        // Increment cache version to purge old OSM 403 and Carto watermark tiles completely
        val prefs = appContext.getSharedPreferences("trailmesh_map_prefs", Context.MODE_PRIVATE)
        val cacheVersion = prefs.getInt("cache_version", 1)
        if (cacheVersion < 4) {
            try {
                tileCacheDir.deleteRecursively()
                tileCacheDir.mkdirs()
                File(osmDir, "tiles").deleteRecursively()
                prefs.edit().putInt("cache_version", 4).apply()
            } catch (e: Exception) {
                // Ignore cleanup error
            }
        }

        config.osmdroidBasePath = osmDir
        config.osmdroidTileCache = tileCacheDir

        // Performance & memory settings optimized for mobile off-grid use
        config.cacheMapTileCount = 16
        config.cacheMapTileOvershoot = 4
        config.tileDownloadThreads = 4

        isInitialized = true
    }
}
