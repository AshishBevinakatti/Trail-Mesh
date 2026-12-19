package com.example.mini_project.map.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.map.OfflineMapManager
import com.example.mini_project.map.OfflineTileCoverage
import com.example.mini_project.map.model.OfflineRegion
import com.example.mini_project.ui.theme.TrailMeshColors
import kotlinx.coroutines.launch
import org.osmdroid.views.MapView

@Composable
fun OfflineMapManagerSheet(
    offlineMapManager: OfflineMapManager,
    mapView: MapView?,
    onClose: () -> Unit,
    onNavigateToRegion: (OfflineRegion) -> Unit
) {
    val regions by offlineMapManager.regions.collectAsState()
    val checking by offlineMapManager.checkingCache.collectAsState()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var regionName by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(offlineMapManager) {
        offlineMapManager.refreshCacheCoverage()
    }

    Card(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.BackgroundElevated)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Offline Maps (Karnataka)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextPrimary
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
            Text(
                "The current basemap does not support bulk offline downloads. " +
                    "Previously cached tiles can still display, but Android may remove them.",
                fontSize = 13.sp,
                color = TrailMeshColors.TextSecondary
            )
            if (feedback.isNotEmpty()) {
                Text(feedback, fontSize = 12.sp, color = TrailMeshColors.TextSecondary)
            }
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Saved Areas") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Custom Map Area") })
            }
            if (tab == 0) {
                TextButton(
                    onClick = { scope.launch { offlineMapManager.refreshCacheCoverage() } },
                    enabled = !checking && !busy
                ) {
                    Text(if (checking) "Checking cache…" else "Recheck cache")
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(regions, key = { it.id }) { region ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        region.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                    Text(region.description, fontSize = 12.sp, color = TrailMeshColors.TextSecondary)
                                    Text(
                                        when {
                                            checking -> "Checking cached coverage…"
                                            region.isDownloaded -> "Cached tiles found for zooms " +
                                                region.minZoom + "–" + region.maxZoom
                                            else -> "Full cached coverage not verified"
                                        },
                                        fontSize = 11.sp,
                                        color = TrailMeshColors.TextMuted
                                    )
                                }
                                Column {
                                    TextButton(onClick = { onNavigateToRegion(region) }) {
                                        Text("View")
                                    }
                                    if (!region.isPredefined) {
                                        TextButton(
                                            enabled = !busy,
                                            onClick = {
                                                scope.launch {
                                                    busy = true
                                                    try {
                                                        feedback = if (offlineMapManager.forgetCustomRegion(region.id)) {
                                                            "Bookmark removed. Cached tiles kept."
                                                        } else "Could not remove the bookmark."
                                                        offlineMapManager.refreshCacheCoverage()
                                                    } finally {
                                                        busy = false
                                                    }
                                                }
                                            }
                                        ) { Text("Forget") }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val bounds = mapView?.boundingBox
                if (bounds == null) {
                    Text("Map is not loaded yet.", color = TrailMeshColors.TextSecondary)
                } else {
                    val tiles = remember(bounds) { offlineMapManager.estimateTiles(bounds) }
                    Text("Bookmark the current view. This does not download any tiles.", fontSize = 13.sp)
                    Text("Estimated tiles at zooms 11–15: $tiles", fontSize = 12.sp)
                    OutlinedTextField(
                        value = regionName,
                        onValueChange = { regionName = it },
                        label = { Text("Trek / Trail Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    TextButton(
                        enabled = !busy && tiles in 1..OfflineTileCoverage.MAX_REGION_TILES,
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val saved = offlineMapManager.saveCustomRegion(regionName, bounds)
                                    feedback = if (saved) "Bookmark saved. No tiles downloaded." else
                                        "Could not save the bookmark."
                                    if (saved) {
                                        regionName = ""
                                        tab = 0
                                        offlineMapManager.refreshCacheCoverage()
                                    }
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    ) { Text("Save Area") }
                    if (tiles > OfflineTileCoverage.MAX_REGION_TILES) {
                        Text("Zoom in to select a smaller area.", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
