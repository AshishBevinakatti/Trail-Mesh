package com.example.mini_project.map

import android.content.Context
import com.example.mini_project.map.catalog.KarnatakaTrekCatalog
import com.example.mini_project.map.model.OfflineRegion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.MapView
import java.io.File

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(
        val regionId: String,
        val regionName: String,
        val progressPercent: Int,
        val currentTiles: Int,
        val totalTiles: Int,
        val currentZoom: Int
    ) : DownloadState()
    data class Completed(val regionId: String, val regionName: String) : DownloadState()
    data class Failed(val regionId: String, val error: String) : DownloadState()
}

class OfflineMapManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.IO)
    private val metaFile = File(appContext.filesDir, "offline_regions.json")

    private val _regions = MutableStateFlow<List<OfflineRegion>>(emptyList())
    val regions: StateFlow<List<OfflineRegion>> = _regions.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private var activeCacheManager: CacheManager? = null
    private var activeTask: CacheManager.CacheManagerTask? = null

    init {
        MapConfig.initialize(appContext)
        loadRegions()
    }

    private fun loadRegions() {
        val loaded = mutableMapOf<String, OfflineRegion>()
        // 1. Populate catalog
        KarnatakaTrekCatalog.REGIONS.forEach { region ->
            loaded[region.id] = region
        }

        // 2. Load persisted states from disk
        if (metaFile.exists()) {
            try {
                val jsonStr = metaFile.readText()
                val array = JSONArray(jsonStr)
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val r = OfflineRegion.fromJson(obj)
                    loaded[r.id] = r
                }
            } catch (e: Exception) {
                android.util.Log.w("OfflineMapManager", "Failed to parse offline regions: ${e.message}")
            }
        }

        _regions.value = loaded.values.toList()
    }

    private fun persistRegions() {
        try {
            val array = JSONArray()
            _regions.value.forEach { region ->
                array.put(region.toJson())
            }
            metaFile.writeText(array.toString())
        } catch (e: Exception) {
            android.util.Log.w("OfflineMapManager", "Failed to persist offline regions: ${e.message}")
        }
    }

    /**
     * Calculate tile count and estimated download size for any arbitrary bounding box.
     */
    fun estimateArea(
        north: Double,
        south: Double,
        east: Double,
        west: Double,
        minZoom: Int = 11,
        maxZoom: Int = 15
    ): Pair<Int, Double> {
        val bbox = BoundingBox(north, east, south, west)
        val dummyMapView = MapView(appContext)
        dummyMapView.setTileSource(MapConfig.ESRI_WORLD_TOPO)
        val cacheManager = CacheManager(dummyMapView)
        val tiles = cacheManager.possibleTilesInArea(bbox, minZoom, maxZoom)
        // Average OpenStreetMap tile size is approximately 16 KB
        val sizeMb = (tiles * 16.0) / 1024.0
        return Pair(tiles, (sizeMb * 10.0).toInt() / 10.0) // 1 decimal place
    }

    /**
     * Download a region (predefined or custom) with progress updates.
     */
    fun downloadRegion(region: OfflineRegion, mapView: MapView) {
        if (_downloadState.value is DownloadState.Downloading) {
            return
        }

        val bbox = region.toBoundingBox()
        val cacheManager = CacheManager(mapView)
        activeCacheManager = cacheManager

        val totalTiles = cacheManager.possibleTilesInArea(bbox, region.minZoom, region.maxZoom)

        _downloadState.value = DownloadState.Downloading(
            regionId = region.id,
            regionName = region.name,
            progressPercent = 0,
            currentTiles = 0,
            totalTiles = totalTiles,
            currentZoom = region.minZoom
        )

        val task = cacheManager.downloadAreaAsyncNoUI(
            appContext,
            bbox,
            region.minZoom,
            region.maxZoom,
            object : CacheManager.CacheManagerCallback {
                override fun onTaskComplete() {
                    scope.launch {
                        markRegionDownloaded(region.id, true)
                        _downloadState.value = DownloadState.Completed(region.id, region.name)
                        activeCacheManager = null
                        activeTask = null
                    }
                }

                override fun onTaskFailed(errors: Int) {
                    scope.launch {
                        _downloadState.value = DownloadState.Failed(
                            region.id,
                            "Download stopped with $errors tile error(s)."
                        )
                        activeCacheManager = null
                        activeTask = null
                    }
                }

                override fun updateProgress(
                    progress: Int,
                    currentZoomLevel: Int,
                    zoomMin: Int,
                    zoomMax: Int
                ) {
                    val percent = if (totalTiles > 0) {
                        ((progress.toDouble() / totalTiles.toDouble()) * 100).toInt().coerceIn(0, 100)
                    } else 0

                    _downloadState.value = DownloadState.Downloading(
                        regionId = region.id,
                        regionName = region.name,
                        progressPercent = percent,
                        currentTiles = progress,
                        totalTiles = totalTiles,
                        currentZoom = currentZoomLevel
                    )
                }

                override fun downloadStarted() {}

                override fun setPossibleTilesInArea(total: Int) {}
            }
        )
        activeTask = task
    }

    fun cancelActiveDownload() {
        activeTask?.let {
            it.cancel(true)
            activeTask = null
            activeCacheManager = null
            val current = _downloadState.value
            if (current is DownloadState.Downloading) {
                _downloadState.value = DownloadState.Failed(current.regionId, "Download cancelled by user.")
            }
        }
    }

    fun resetDownloadState() {
        _downloadState.value = DownloadState.Idle
    }

    private fun markRegionDownloaded(regionId: String, isDownloaded: Boolean) {
        _regions.update { current ->
            current.map { r ->
                if (r.id == regionId) {
                    r.copy(
                        isDownloaded = isDownloaded,
                        downloadedAt = if (isDownloaded) System.currentTimeMillis() else 0L
                    )
                } else r
            }
        }
        persistRegions()
    }

    /**
     * Add a custom trek bounding box region chosen by the user.
     */
    fun addCustomRegion(
        name: String,
        description: String,
        north: Double,
        south: Double,
        east: Double,
        west: Double,
        minZoom: Int = 11,
        maxZoom: Int = 15
    ): OfflineRegion {
        val (tiles, sizeMb) = estimateArea(north, south, east, west, minZoom, maxZoom)
        val customRegion = OfflineRegion(
            id = "custom_" + System.currentTimeMillis(),
            name = name.ifBlank { "Custom Trek Area" },
            description = description.ifBlank { "Custom offline trek region" },
            north = north,
            south = south,
            east = east,
            west = west,
            minZoom = minZoom,
            maxZoom = maxZoom,
            estimatedTiles = tiles,
            estimatedSizeMb = sizeMb,
            isPredefined = false,
            downloadedAt = 0L,
            isDownloaded = false
        )

        _regions.update { listOf(customRegion) + it }
        persistRegions()
        return customRegion
    }

    /**
     * Delete cached tiles for a region and remove custom region or reset predefined region state.
     */
    fun deleteRegion(regionId: String, mapView: MapView?) {
        val region = _regions.value.find { it.id == regionId } ?: return

        scope.launch {
            if (mapView != null) {
                try {
                    val cacheManager = CacheManager(mapView)
                    cacheManager.cleanAreaAsync(
                        appContext,
                        region.toBoundingBox(),
                        region.minZoom,
                        region.maxZoom
                    )
                } catch (e: Exception) {
                    android.util.Log.w("OfflineMapManager", "Clean area error: ${e.message}")
                }
            }

            _regions.update { current ->
                if (region.isPredefined) {
                    current.map {
                        if (it.id == regionId) it.copy(isDownloaded = false, downloadedAt = 0L) else it
                    }
                } else {
                    current.filter { it.id != regionId }
                }
            }
            persistRegions()
        }
    }

    /**
     * Check whether a given GPS point is covered by any downloaded region.
     */
    fun isPointCoveredOffline(lat: Double, lon: Double): Boolean {
        return _regions.value.any { it.isDownloaded && it.containsPoint(lat, lon) }
    }
}
