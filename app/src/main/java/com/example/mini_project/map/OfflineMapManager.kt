package com.example.mini_project.map

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.example.mini_project.map.catalog.KarnatakaTrekCatalog
import com.example.mini_project.map.model.OfflineRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.modules.SqlTileWriter
import android.util.AtomicFile
import java.io.File
import java.util.UUID

class OfflineMapManager(context: Context) {
    private val appContext = context.applicationContext
    private val metaFile = AtomicFile(File(appContext.filesDir, "offline_regions.json"))
    private val cacheCheck = Mutex()

    private val _regions = MutableStateFlow(KarnatakaTrekCatalog.REGIONS)
    val regions: StateFlow<List<OfflineRegion>> = _regions.asStateFlow()

    private val _checkingCache = MutableStateFlow(false)
    val checkingCache: StateFlow<Boolean> = _checkingCache.asStateFlow()

    init {
        MapConfig.initialize(appContext)
    }

    /**
     * Check again whenever the sheet opens or the user explicitly refreshes.
     * Android/osmdroid may evict this cache. It is not a durable offline pack.
     */
    suspend fun refreshCacheCoverage() = cacheCheck.withLock {
        _checkingCache.value = true
        try {
            _regions.value = withContext(Dispatchers.IO) {
                val regions = loadSavedRegions()
                val database = File(
                    Configuration.getInstance().osmdroidTileCache,
                    SqlTileWriter.DATABASE_FILENAME
                )
                if (!database.isFile) return@withContext regions
                try {
                    SQLiteDatabase.openDatabase(
                        database.path, null,
                        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                    ).use { db ->
                        regions.map { region ->
                            region.copy(isDownloaded = hasCompleteCache(db, region))
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Unable to verify cached coverage", e)
                    regions
                }
            }
        } finally {
            _checkingCache.value = false
        }
    }

    private fun loadSavedRegions(): List<OfflineRegion> {
        val loaded = KarnatakaTrekCatalog.REGIONS.associateBy { it.id }.toMutableMap()
        try {
            if (metaFile.baseFile.exists()) {
                val array = JSONArray(metaFile.readFully().decodeToString())
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val region = runCatching { OfflineRegion.fromJson(item) }.getOrNull() ?: continue
                    loaded[region.id] = region
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read the saved region list", e)
        }
        // Preserve region bounds/names and the original file, but never trust disk flags.
        return loaded.values.map { it.copy(isDownloaded = false) }
    }

    fun estimateTiles(
        bounds: org.osmdroid.util.BoundingBox,
        minZoom: Int = 11,
        maxZoom: Int = 15
    ): Int = (minZoom..maxZoom).sumOf { zoom ->
        val rect = CacheManager.getTilesRect(bounds, zoom)
        rect.width().toLong() * rect.height()
    }.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    suspend fun saveCustomRegion(name: String, bounds: org.osmdroid.util.BoundingBox): Boolean =
        cacheCheck.withLock {
            withContext(Dispatchers.IO) {
                val tiles = estimateTiles(bounds)
                if (tiles !in 1..OfflineTileCoverage.MAX_REGION_TILES) return@withContext false
                val region = OfflineRegion(
                    id = "custom_" + UUID.randomUUID(),
                    name = name.trim().ifBlank { "Custom Trek Area" },
                    description = "Custom map area (zooms 11–15)",
                    north = bounds.latNorth,
                    south = bounds.latSouth,
                    east = bounds.lonEast,
                    west = bounds.lonWest,
                    minZoom = 11,
                    maxZoom = 15,
                    estimatedTiles = tiles,
                    estimatedSizeMb = 0.0,
                    isPredefined = false
                )
                val updated = listOf(region) + loadSavedRegions()
                if (!persistRegions(updated)) return@withContext false
                _regions.value = updated
                true
            }
        }

    /** Forget a bookmark, not the tiles shared by this and other regions. */
    suspend fun forgetCustomRegion(regionId: String): Boolean = cacheCheck.withLock {
        withContext(Dispatchers.IO) {
            val saved = loadSavedRegions()
            if (saved.none { it.id == regionId && !it.isPredefined }) return@withContext false
            val updated = saved.filterNot { it.id == regionId }
            if (!persistRegions(updated)) return@withContext false
            _regions.value = updated
            true
        }
    }

    private fun persistRegions(regions: List<OfflineRegion>): Boolean {
        val array = JSONArray()
        regions.forEach { array.put(it.copy(isDownloaded = false).toJson()) }
        val output = try {
            metaFile.startWrite()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to save region definitions", e)
            return false
        }
        return try {
            output.write(array.toString().encodeToByteArray())
            metaFile.finishWrite(output)
            true
        } catch (e: Exception) {
            metaFile.failWrite(output)
            Log.w(TAG, "Unable to save region definitions", e)
            false
        }
    }

    private fun hasCompleteCache(db: SQLiteDatabase, region: OfflineRegion): Boolean {
        val source = MapConfig.ESRI_WORLD_TOPO
        if (region.minZoom !in source.minimumZoomLevel..source.maximumZoomLevel ||
            region.maxZoom !in region.minZoom..source.maximumZoomLevel ||
            region.south !in -85.05112878..85.05112878 ||
            region.north !in region.south..85.05112878 ||
            region.west !in -180.0..180.0 || region.east !in -180.0..180.0
        ) return false

        val bounds = region.toBoundingBox()
        val tileCount = estimateTiles(bounds, region.minZoom, region.maxZoom)
        if (tileCount !in 1..OfflineTileCoverage.MAX_REGION_TILES) return false

        // Match osmdroid 6.1.18's exact download bounds and SQLite key encoding.
        val keys = CacheManager.getTilesCoverage(bounds, region.minZoom, region.maxZoom)
            .map { SqlTileWriter.getIndex(it) }
        return OfflineTileCoverage.isComplete(keys) { batch ->
            val placeholders = batch.joinToString(",") { "?" }
            val args = (listOf(source.name()) + batch.map { it.toString() }).toTypedArray()
            // The configured Esri service returns JPEG. A header check filters empty
            // rows and clear non-tile data without loading every blob into app memory.
            db.rawQuery(
                "SELECT COUNT(*) FROM tiles " +
                    "WHERE provider = ? AND key IN ($placeholders) " +
                    "AND length(tile) > 3 AND substr(tile, 1, 3) = X'FFD8FF'",
                args
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        }
    }

    private companion object {
        const val TAG = "OfflineMapManager"
    }
}
