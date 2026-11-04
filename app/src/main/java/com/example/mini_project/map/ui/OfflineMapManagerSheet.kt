package com.example.mini_project.map.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.map.DownloadState
import com.example.mini_project.map.OfflineMapManager
import com.example.mini_project.map.model.OfflineRegion
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import org.osmdroid.views.MapView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OfflineMapManagerSheet(
    offlineMapManager: OfflineMapManager,
    mapView: MapView?,
    onClose: () -> Unit,
    onNavigateToRegion: (OfflineRegion) -> Unit
) {
    val regions by offlineMapManager.regions.collectAsState()
    val downloadState by offlineMapManager.downloadState.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Karnataka Hotspots, 1: Custom Map View
    var customRegionName by remember { mutableStateOf("") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.85f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.BackgroundElevated)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Offline Maps (Karnataka)",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.TextPrimary
                    )
                    Text(
                        text = "Download trail maps before heading off-grid",
                        fontSize = 12.sp,
                        color = TrailMeshColors.TextSecondary
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = TrailMeshColors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Active Download Banner
            AnimatedVisibility(visible = downloadState !is DownloadState.Idle) {
                when (val state = downloadState) {
                    is DownloadState.Downloading -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.MountainBlueLight.copy(alpha = 0.2f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Downloading ${state.regionName}...",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrailMeshColors.MountainBlue
                                    )
                                    Text(
                                        text = "${state.progressPercent}%",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrailMeshColors.MountainBlue
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { state.progressPercent / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = TrailMeshColors.MountainBlue,
                                    trackColor = Color.White
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Tiles: ${state.currentTiles} / ${state.totalTiles}",
                                        fontSize = 11.sp,
                                        color = TrailMeshColors.MountainBlue
                                    )
                                    Button(
                                        onClick = { offlineMapManager.cancelActiveDownload() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TrailMeshColors.EmergencyRed,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(6.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                            horizontal = 8.dp,
                                            vertical = 2.dp
                                        ),
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text("Cancel", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    is DownloadState.Completed -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.NatureGreenLight.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = TrailMeshColors.NatureGreenLight
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "${state.regionName} is ready offline!",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                }
                                IconButton(
                                    onClick = { offlineMapManager.resetDownloadState() },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = TrailMeshColors.TextSecondary)
                                }
                            }
                        }
                    }
                    is DownloadState.Failed -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.EmergencyRed.copy(alpha = 0.15f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    state.error,
                                    fontSize = 12.sp,
                                    color = TrailMeshColors.EmergencyRed,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { offlineMapManager.resetDownloadState() },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = TrailMeshColors.EmergencyRed)
                                }
                            }
                        }
                    }
                    else -> {}
                }
            }

            // Tab Row
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = TrailMeshColors.SurfaceCard,
                contentColor = TrailMeshColors.NatureGreenPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Karnataka Treks", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Custom Map Area", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                // Pre-configured Karnataka Hotspots
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(regions) { region ->
                        RegionDownloadCard(
                            region = region,
                            isDownloading = downloadState is DownloadState.Downloading &&
                                    (downloadState as DownloadState.Downloading).regionId == region.id,
                            onDownloadClick = {
                                if (mapView != null) {
                                    offlineMapManager.downloadRegion(region, mapView)
                                }
                            },
                            onDeleteClick = {
                                offlineMapManager.deleteRegion(region.id, mapView)
                            },
                            onViewOnMap = {
                                onNavigateToRegion(region)
                            }
                        )
                    }
                }
            } else {
                // Custom Area Download Tab
                val currentBox = mapView?.boundingBox
                if (currentBox == null) {
                    Text(
                        "Map view is not loaded yet.",
                        fontSize = 13.sp,
                        color = TrailMeshColors.TextSecondary
                    )
                } else {
                    val (estTiles, estSizeMb) = remember(currentBox) {
                        offlineMapManager.estimateArea(
                            north = currentBox.latNorth,
                            south = currentBox.latSouth,
                            east = currentBox.lonEast,
                            west = currentBox.lonWest,
                            minZoom = 11,
                            maxZoom = 15
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = "Download Current View Area",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                        Text(
                            text = "Pan and zoom the map behind to select the trail boundaries. All detail zoom levels (11–15) will be cached for offline tracking.",
                            fontSize = 12.sp,
                            color = TrailMeshColors.TextSecondary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "Bounding Box Coordinates:",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TrailMeshColors.TextPrimary
                                )
                                Text(
                                    "Lat: ${String.format(Locale.US, "%.4f", currentBox.latSouth)} to ${String.format(Locale.US, "%.4f", currentBox.latNorth)}",
                                    fontSize = 11.sp,
                                    color = TrailMeshColors.TextSecondary
                                )
                                Text(
                                    "Lon: ${String.format(Locale.US, "%.4f", currentBox.lonWest)} to ${String.format(Locale.US, "%.4f", currentBox.lonEast)}",
                                    fontSize = 11.sp,
                                    color = TrailMeshColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row {
                                    Text(
                                        "Estimated: ",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                    Text(
                                        "$estTiles tiles (~$estSizeMb MB)",
                                        fontSize = 12.sp,
                                        color = TrailMeshColors.NatureGreenLight,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = customRegionName,
                            onValueChange = { customRegionName = it },
                            label = { Text("Trek / Trail Name") },
                            placeholder = { Text("e.g., Tadiandamol West Trail") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                val region = offlineMapManager.addCustomRegion(
                                    name = customRegionName,
                                    description = "Custom area (Zooms 11-15)",
                                    north = currentBox.latNorth,
                                    south = currentBox.latSouth,
                                    east = currentBox.lonEast,
                                    west = currentBox.lonWest
                                )
                                customRegionName = ""
                                selectedTab = 0
                                offlineMapManager.downloadRegion(region, mapView)
                            },
                            enabled = downloadState !is DownloadState.Downloading && estTiles > 0 && estTiles < 15000,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TrailMeshColors.NatureGreenPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Download Area for Offline Use")
                        }

                        if (estTiles >= 15000) {
                            Text(
                                "Selected area is too large (>15,000 tiles). Please zoom in closer to your specific trek area to save bandwidth and storage.",
                                fontSize = 11.sp,
                                color = TrailMeshColors.EmergencyRed,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RegionDownloadCard(
    region: OfflineRegion,
    isDownloading: Boolean,
    onDownloadClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onViewOnMap: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (region.isDownloaded)
                TrailMeshColors.NatureGreenLight.copy(alpha = 0.12f)
            else
                TrailMeshColors.SurfaceCard
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = region.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                        if (region.isDownloaded) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TrailMeshColors.NatureGreenLight)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "OFFLINE READY",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Text(
                        text = region.description,
                        fontSize = 11.sp,
                        color = TrailMeshColors.TextSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                if (region.isDownloaded) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = TrailMeshColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${region.estimatedTiles} tiles • ~${region.estimatedSizeMb} MB (Zooms ${region.minZoom}–${region.maxZoom})",
                    fontSize = 11.sp,
                    color = TrailMeshColors.TextMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onViewOnMap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.MountainBlueLight,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp,
                            vertical = 4.dp
                        ),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("View", fontSize = 11.sp)
                    }

                    if (!region.isDownloaded) {
                        Button(
                            onClick = onDownloadClick,
                            enabled = !isDownloading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TrailMeshColors.NatureGreenPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp,
                                vertical = 4.dp
                            ),
                            modifier = Modifier.height(30.dp)
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Download", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
