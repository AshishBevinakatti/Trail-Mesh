package com.example.mini_project.ui.screens.peers

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.geo.HopDistanceCalculator
import com.example.mini_project.domain.geo.MeshPathDistance
import com.example.mini_project.domain.geo.PeerDistance
import com.example.mini_project.domain.geo.PeerDistanceDisplay
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.ProximityLevel
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.ProximityBadge
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NearbyPeersScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onChatWithPeer: (String) -> Unit,
    onViewRouteToPeer: (String) -> Unit
) {
    val context = LocalContext.current
    val rawPeers by viewModel.peers.collectAsState()
    val peers = rawPeers.filter { !viewModel.peerManager.isSelfNode(it.peerId) }
    val isScanning by viewModel.isScanning.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val myLocation by viewModel.myLocation.collectAsState()
    val peerRoutes by viewModel.peerRoutes.collectAsState()
    val locationSharingEnabled by viewModel.userPreferences.locationSharingEnabledFlow.collectAsState()
    val locationStatus by viewModel.locationStatus.collectAsState()
    val localNodeId = viewModel.localNodeId

    // Keep relative timestamps ("12s ago") moving even when no packet arrives.
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(5_000L)
        }
    }

    // GPS distance for every hop of every hiker's current BFS route. Routes are
    // recomputed by the ViewModel only when the topology changes; this block
    // only recomputes when positions or freshness change.
    val pathDistances = remember(peers, peerRoutes, myLocation, now, localNodeId) {
        val locations = buildMap<String, SharedLocation?> {
            put(localNodeId, myLocation)
            peers.forEach { peer -> put(peer.peerId, peer.location) }
        }
        peers.associate { peer ->
            val route = peerRoutes[peer.peerId]
                ?: if (peer.isDirectlyConnected) Route.direct(localNodeId, peer.peerId) else null
            peer.peerId to route?.let {
                HopDistanceCalculator.calculate(it.path, locations, now)
            }
        }
    }

    val localLocationFresh = myLocation?.isFresh(now) == true
    val anyPeerHasLocation = peers.any { it.location?.canBeUsedForDistance() == true }
    val anyPeerSharesGps = peers.any { it.location?.isFresh(now) == true }
    val allPeersShareGps = peers.isNotEmpty() && peers.all { it.location?.isFresh(now) == true }
    val deviceLocationEnabled = viewModel.isDeviceLocationEnabled()
    val locationPermissionBlocked =
        locationStatus == "Location permission is off." && !viewModel.hasLocationPermission()

    var isRadarView by remember { mutableStateOf(true) }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.retryLocationTracking()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (!viewModel.hasLocationPermission()) {
            viewModel.onLocationPermissionDenied()
        } else {
            viewModel.setLocationSharingEnabled(true)
            if (!viewModel.isDeviceLocationEnabled()) {
                try {
                    locationSettingsLauncher.launch(
                        Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                } catch (e: Exception) {
                    // The banner explains that device location is still off.
                }
            }
        }
    }

    fun enableLocationSharing() {
        if (!viewModel.hasFineLocationPermission()) {
            locationPermissionLauncher.launch(PermissionUtils.getLocationPermissions())
            return
        }
        viewModel.setLocationSharingEnabled(true)
        if (!viewModel.isDeviceLocationEnabled()) {
            try {
                locationSettingsLauncher.launch(
                    Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                )
            } catch (e: Exception) {
                // The banner explains that device location is still off.
            }
        }
    }

    fun openLocationSettings() {
        try {
            locationSettingsLauncher.launch(Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS))
        } catch (e: Exception) {
            // Some OEMs hide the location settings activity.
        }
    }

    val appSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // The user may have granted location from the app settings page.
        if (viewModel.hasLocationPermission()) {
            viewModel.setLocationSharingEnabled(true)
            if (!viewModel.isDeviceLocationEnabled()) {
                try {
                    locationSettingsLauncher.launch(
                        Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                } catch (e: Exception) {
                    // The banner explains that device location is still off.
                }
            }
        }
    }

    fun openAppSettings() {
        try {
            appSettingsLauncher.launch(
                Intent(
                    AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } catch (e: Exception) {
            // Some OEMs hide the app settings activity.
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        TrailMeshTopBar(
            title = "Nearby Hikers",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // View Mode Selector: Radar View vs List View
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, shape = RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isRadarView = true }
                        .background(
                            if (isRadarView) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Radar View",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRadarView) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isRadarView = false }
                        .background(
                            if (!isRadarView) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "List View",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!isRadarView) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                    )
                }
            }

            if (!locationSharingEnabled) {
                LocationSharingBanner(
                    title = when {
                        activeTrekId == null -> "Join a trek to see distance"
                        locationPermissionBlocked -> "Allow location access"
                        else -> "See real distance"
                    },
                    message = when {
                        activeTrekId == null ->
                            "Location sharing works inside an active trek."
                        locationPermissionBlocked ->
                            "Location permission is off. Allow it in app settings to share GPS distance."
                        else ->
                            "Share your GPS with the active trek. It is never sent to the internet."
                    },
                    actionLabel = when {
                        activeTrekId == null -> null
                        locationPermissionBlocked -> "Settings"
                        else -> "Enable"
                    },
                    onAction = if (locationPermissionBlocked) ::openAppSettings else ::enableLocationSharing
                )
            } else if (!localLocationFresh) {
                LocationSharingBanner(
                    title = when {
                        !deviceLocationEnabled -> "Turn on device location"
                        myLocation == null -> "Waiting for GPS fix"
                        else -> "GPS fix is stale"
                    },
                    message = when {
                        !deviceLocationEnabled ->
                            "TrailMesh needs your device location (GPS) to calculate distance. Showing signal bands until it is on."
                        myLocation == null ->
                            locationStatus ?: "Move outdoors for a better location fix."
                        else ->
                            "Waiting for a fresh fix. Distances are temporarily hidden."
                    },
                    actionLabel = if (!deviceLocationEnabled) "Settings" else null,
                    onAction = ::openLocationSettings
                )
            } else if (peers.isNotEmpty() && !anyPeerSharesGps) {
                LocationSharingBanner(
                    title = if (anyPeerHasLocation) {
                        "Waiting for a fresh hiker GPS fix"
                    } else {
                        "Hiker GPS is not shared"
                    },
                    message = if (anyPeerHasLocation) {
                        "Their last shared position is stale. Keep both phones open with location on."
                    } else {
                        "The other hiker must turn on Share location. Distance in metres needs GPS on both phones."
                    },
                    actionLabel = null,
                    onAction = {}
                )
            }

            if (isRadarView) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    RadarVisualizer(
                        peers = peers,
                        myLocation = myLocation,
                        now = now,
                        pathDistances = pathDistances,
                        onNodeClick = { peerId -> onChatWithPeer(peerId) }
                    )
                }
            } else {
                if (peers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Radar,
                                contentDescription = null,
                                tint = Color(0xFF8A9A9B),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No Hikers Detected",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Companions will appear when within Bluetooth range.",
                                fontSize = 12.sp,
                                color = Color(0xFF8A9A9B)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(peers) { peer ->
                            HikerRadarListRow(
                                peer = peer,
                                myLocation = myLocation,
                                now = now,
                                pathDistance = pathDistances[peer.peerId],
                                onChat = { onChatWithPeer(peer.peerId) },
                                onRoute = { onViewRouteToPeer(peer.peerId) }
                            )
                        }
                    }
                }
            }

            // Bottom Radar Status Card (Screen 6 design)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(TrailMeshColors.SunriseWarm.copy(alpha = 0.2f), shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Radar,
                            contentDescription = null,
                            tint = TrailMeshColors.SunriseAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Text(
                            text = "${peers.size} hikers in range",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = TrailMeshColors.TextDark
                        )
                        Text(
                            text = when {
                                !locationSharingEnabled -> "Signal estimate • location sharing off"
                                !localLocationFresh -> "GPS fix unavailable • signal estimate"
                                localLocationFresh && !anyPeerSharesGps ->
                                    "Waiting for hiker GPS • signal estimate"
                                localLocationFresh && !allPeersShareGps ->
                                    "GPS distance for sharing hikers • signal fallback"
                                isScanning -> "GPS distance active • updating via Bluetooth Low Energy…"
                                else -> "GPS distance active • radio standby"
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF5A7578)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationSharingBanner(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.MintSoft.copy(alpha = 0.55f)),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            TrailMeshColors.NatureGreenPrimary.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = null,
                tint = TrailMeshColors.NatureGreenPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextDark
                )
                Text(
                    text = message,
                    fontSize = 11.sp,
                    color = Color(0xFF5A7578)
                )
            }
            if (actionLabel != null) {
                TextButton(onClick = onAction) {
                    Text(
                        text = actionLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.NatureGreenPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun RadarVisualizer(
    peers: List<Peer>,
    myLocation: SharedLocation?,
    now: Long,
    pathDistances: Map<String, MeshPathDistance?>,
    onNodeClick: (String) -> Unit
) {
    val gpsLocations = peers.mapNotNull { peer ->
        peer.location?.takeIf { it.isFresh(now) }
    }
    // Use metre rings as soon as at least one hiker shares GPS. Hikers who are
    // not sharing are still plotted by signal band and labelled "Signal", so
    // the scale is never presented as their real distance.
    val gpsMode = myLocation?.isFresh(now) == true && gpsLocations.isNotEmpty()
    val radarRange = if (gpsMode && myLocation != null) {
        val furthest = gpsLocations.maxOf { GeoDistance.haversineMeters(myLocation, it) }
        maxOf(200.0, furthest * 1.2).coerceAtMost(5_000.0)
    } else {
        0.0
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = minOf(size.width, size.height) * 0.44f

            val ringCount = 3
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            val labels = if (gpsMode) {
                (1..ringCount).map { index ->
                    GeoDistance.formatDistance(radarRange * index / ringCount)
                }
            } else {
                listOf("Nearby", "Mid-range", "Distant")
            }
            val labelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.argb(170, 90, 117, 120)
                textSize = 10.sp.toPx()
            }

            for (i in 1..ringCount) {
                val r = maxRadius * (i.toFloat() / ringCount)
                drawCircle(
                    color = Color(0xFF9DB8BC).copy(alpha = 0.8f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.5f, pathEffect = if (i == 2) dashEffect else null)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    labels[i - 1],
                    center.x + 6.dp.toPx(),
                    center.y - r + 12.dp.toPx(),
                    labelPaint
                )
            }

            drawLine(
                color = Color(0xFF9DB8BC).copy(alpha = 0.5f),
                start = Offset(center.x - maxRadius, center.y),
                end = Offset(center.x + maxRadius, center.y),
                strokeWidth = 1f
            )
            drawLine(
                color = Color(0xFF9DB8BC).copy(alpha = 0.5f),
                start = Offset(center.x, center.y - maxRadius),
                end = Offset(center.x, center.y + maxRadius),
                strokeWidth = 1f
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(46.dp)
                .background(TrailMeshColors.NatureGreenPrimary, shape = CircleShape)
                .border(2.dp, TrailMeshColors.MintSoft, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                contentDescription = "You",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        peers.forEachIndexed { index, peer ->
            val local = myLocation
            val peerLocation = peer.location?.takeIf { it.isFresh(now) }
            val useGps = gpsMode && local != null && peerLocation != null
            val distanceLabel = PeerDistance.resolve(
                myLocation = myLocation,
                peerLocation = peer.location,
                fallback = peer.proximity,
                now = now
            )

            val fallbackAngle = (2 * Math.PI * index / maxOf(peers.size, 1)) - (Math.PI / 4)
            val gpsAngle = if (useGps) {
                Math.toRadians(GeoDistance.bearingDegrees(local!!, peerLocation!!))
            } else {
                fallbackAngle
            }
            val radiusFactor = if (useGps) {
                (GeoDistance.haversineMeters(local!!, peerLocation!!) / radarRange)
                    .coerceIn(0.12, 0.98)
                    .toFloat()
            } else {
                when (peer.proximity) {
                    ProximityLevel.NEAR -> 0.35f
                    ProximityLevel.MEDIUM -> 0.65f
                    ProximityLevel.FAR -> 0.88f
                    ProximityLevel.UNKNOWN -> 0.60f
                }
            }

            val xBias = if (useGps) {
                0.5f + radiusFactor * 0.40f * sin(gpsAngle).toFloat()
            } else {
                0.5f + radiusFactor * 0.40f * cos(gpsAngle).toFloat()
            }
            val yBias = if (useGps) {
                0.5f - radiusFactor * 0.40f * cos(gpsAngle).toFloat()
            } else {
                0.5f + radiusFactor * 0.40f * sin(gpsAngle).toFloat()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(
                            androidx.compose.ui.BiasAlignment(
                                (xBias * 2 - 1f).coerceIn(-0.9f, 0.9f),
                                (yBias * 2 - 1f).coerceIn(-0.9f, 0.9f)
                            )
                        )
                        .clickable { onNodeClick(peer.peerId) }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(TrailMeshColors.MintSoft, CircleShape)
                                .border(1.5.dp, TrailMeshColors.NatureGreenPrimary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = peer.displayName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = peer.displayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextDark
                        )
                        val hopCount = pathDistances[peer.peerId]?.hopCount ?: 0
                        val hopSuffix = if (hopCount > 1) " • $hopCount hops" else ""
                        Text(
                            text = if (distanceLabel.isGps) {
                                "${distanceLabel.label} away$hopSuffix"
                            } else {
                                "Signal: ${distanceLabel.label}$hopSuffix"
                            },
                            fontSize = 10.sp,
                            color = if (distanceLabel.isGps) {
                                TrailMeshColors.NatureGreenPrimary
                            } else {
                                Color(0xFF5A7578)
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                        if (distanceLabel.isGps && distanceLabel.detail != null) {
                            Text(
                                text = distanceLabel.detail,
                                fontSize = 8.sp,
                                color = Color(0xFF5A7578)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HikerRadarListRow(
    peer: Peer,
    myLocation: SharedLocation?,
    now: Long,
    pathDistance: MeshPathDistance?,
    onChat: () -> Unit,
    onRoute: () -> Unit
) {
    val distance: PeerDistanceDisplay = PeerDistance.resolve(
        myLocation = myLocation,
        peerLocation = peer.location,
        fallback = peer.proximity,
        now = now
    )
    val hopCount = pathDistance?.hopCount ?: 0
    val isMultiHop = hopCount > 1

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(TrailMeshColors.MintSoft, CircleShape)
                    .border(1.dp, Color(0xFFE2E8F0), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = peer.displayName.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = TrailMeshColors.NatureGreenPrimary
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TrailMeshColors.TextDark
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SignalCellularAlt,
                        contentDescription = null,
                        tint = TrailMeshColors.NatureGreenLight,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val linkText = when {
                        isMultiHop -> "$hopCount hops via mesh"
                        peer.isDirectlyConnected -> "${peer.rssi} dBm • Connected"
                        peer.rssi != 0 -> "${peer.rssi} dBm • Direct BLE"
                        else -> "Multi-hop • route pending"
                    }
                    Text(
                        text = linkText,
                        fontSize = 11.sp,
                        color = Color(0xFF5A7578)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                when {
                    isMultiHop && pathDistance != null && pathDistance.hasAnyGps -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = TrailMeshColors.NatureGreenPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = pathDistance.summaryLabel(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                        val detail = buildString {
                            pathDistance.straightLineLabel()?.let { append(it) }
                            pathDistance.worstAccuracyMeters?.let { accuracy ->
                                if (isNotEmpty()) append(" • ")
                                append("±$accuracy m")
                            }
                        }
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                fontSize = 10.sp,
                                color = Color(0xFF5A7578)
                            )
                        }
                    }
                    isMultiHop -> {
                        ProximityBadge(proximity = peer.proximity)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "GPS off on relays • signal only",
                            fontSize = 10.sp,
                            color = Color(0xFF8A9A9B)
                        )
                    }
                    peer.rssi == 0 && pathDistance == null -> {
                        ProximityBadge(proximity = peer.proximity)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Route still forming • signal only",
                            fontSize = 10.sp,
                            color = Color(0xFF8A9A9B)
                        )
                    }
                    distance.isGps -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = TrailMeshColors.NatureGreenPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${distance.label} away${distance.detail?.let { " • $it" }.orEmpty()}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                    }
                    else -> {
                        ProximityBadge(proximity = peer.proximity)
                        if (distance.isStale) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Shared location is stale",
                                fontSize = 10.sp,
                                color = Color(0xFF8A9A9B)
                            )
                        }
                    }
                }
            }

            FilledTonalIconButton(
                onClick = onRoute,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = TrailMeshColors.CreamPrimary,
                    contentColor = TrailMeshColors.TextDark
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Route,
                    contentDescription = "Trail Route",
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            FilledTonalIconButton(
                onClick = onChat,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = TrailMeshColors.MintSoft,
                    contentColor = TrailMeshColors.MintDarkText
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Chat",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
