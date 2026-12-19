package com.example.mini_project.map.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.domain.model.Trek
import com.example.mini_project.domain.model.TrekCheckpoint
import com.example.mini_project.map.MapConfig
import com.example.mini_project.map.OfflineMapManager
import com.example.mini_project.map.overlay.MapMarkerHelper
import com.example.mini_project.mesh.checkpoint.CheckpointManager
import com.example.mini_project.ui.theme.TrailMeshColors
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

@Composable
fun OfflineMapView(
    offlineMapManager: OfflineMapManager,
    myLocation: SharedLocation?,
    localNodeId: String = "",
    localDisplayName: String,
    peers: List<Peer>,
    activeTrek: Trek? = null,
    checkpointManager: CheckpointManager? = null,
    onPeerSelected: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var isOfflineOnly by remember { mutableStateOf(false) }
    var showManagerSheet by remember { mutableStateOf(false) }
    var showCreateCpDialog by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var selectedCheckpointId by remember { mutableStateOf<String?>(null) }

    // Checkpoint & Descent state
    val checkpoints by (checkpointManager?.checkpoints?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val checkIns by (checkpointManager?.checkIns?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })
    val isDescentMode by (checkpointManager?.isDescentMode?.collectAsState() ?: remember { mutableStateOf(false) })

    // Breadcrumb trail points
    val breadcrumbPoints = remember { mutableStateListOf<GeoPoint>() }

    // Map Overlays
    var userMarker by remember { mutableStateOf<Marker?>(null) }
    var hasCenteredOnFirstFix by remember { mutableStateOf(false) }
    val peerMarkers = remember { mutableMapOf<String, Marker>() }
    val cpMarkers = remember { mutableMapOf<String, Marker>() }
    val cpRadiusCircles = remember { mutableMapOf<String, Polygon>() }
    var breadcrumbPolyline by remember { mutableStateOf<Polyline?>(null) }
    var descentPolyline by remember { mutableStateOf<Polyline?>(null) }

    // Total hikers in group (self + active peers)
    val totalHikers = 1 + peers.count { it.isDirectlyConnected || it.isAlive }

    // Selected checkpoint for Roll-Call Sheet
    val selectedCp = checkpoints.find { it.checkpointId == selectedCheckpointId }

    // Next descent waypoint
    val nextDescentCp = remember(isDescentMode, checkpoints, checkIns, localNodeId) {
        if (!isDescentMode || checkpoints.isEmpty()) null
        else {
            val descentList = checkpoints.sortedByDescending { it.sequenceNumber }
            descentList.firstOrNull { cp ->
                val list = checkIns[cp.checkpointId] ?: emptyList()
                list.none { it.hikerId == localNodeId }
            } ?: descentList.lastOrNull()
        }
    }

    val distanceToNextDescent = remember(nextDescentCp, myLocation) {
        if (nextDescentCp != null && myLocation != null && myLocation.isValid()) {
            GeoDistance.haversineMeters(
                myLocation.latitude,
                myLocation.longitude,
                nextDescentCp.latitude,
                nextDescentCp.longitude
            )
        } else null
    }

    // Append to breadcrumbs when user moves significantly (> 5 meters) with good accuracy
    LaunchedEffect(myLocation) {
        if (myLocation != null && myLocation.isValid() && myLocation.accuracyMeters <= 25f) {
            val newPt = GeoPoint(myLocation.latitude, myLocation.longitude)
            val lastPt = breadcrumbPoints.lastOrNull()
            if (lastPt == null || lastPt.distanceToAsDouble(newPt) >= 5.0) {
                breadcrumbPoints.add(newPt)
                mapViewRef?.let { map ->
                    breadcrumbPolyline?.setPoints(breadcrumbPoints.toList())
                    map.invalidate()
                }
            }
        }
    }

    // Update User Marker position, direction arrow, and camera follow on first fix
    LaunchedEffect(myLocation, mapViewRef) {
        val map = mapViewRef ?: return@LaunchedEffect
        if (myLocation != null && myLocation.isValid()) {
            val userPt = GeoPoint(myLocation.latitude, myLocation.longitude)
            if (!hasCenteredOnFirstFix) {
                map.controller.animateTo(userPt, 16.0, 1000L)
                hasCenteredOnFirstFix = true
            }

            val currentMarker = userMarker
            val markerIcon = MapMarkerHelper.createHikerMarkerDrawable(
                context = context,
                isSelf = true,
                bearing = myLocation.bearing
            )
            val snippetText = "Accuracy: ${String.format(Locale.US, "%.1f", myLocation.accuracyMeters)}m" +
                if (myLocation.bearing != null) " • Heading: ${myLocation.bearing.toInt()}°" else ""

            if (currentMarker == null) {
                val marker = Marker(map).apply {
                    position = userPt
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setFlat(true)
                    icon = markerIcon
                    title = "You ($localDisplayName)"
                    snippet = snippetText
                    rotation = myLocation.bearing ?: 0f
                }
                userMarker = marker
                map.overlays.add(marker)
            } else {
                currentMarker.apply {
                    position = userPt
                    setFlat(true)
                    icon = markerIcon
                    title = "You ($localDisplayName)"
                    snippet = snippetText
                    rotation = myLocation.bearing ?: 0f
                }
            }
            map.invalidate()
        }
    }

    // Update Peer Markers
    LaunchedEffect(peers, mapViewRef) {
        val map = mapViewRef ?: return@LaunchedEffect
        val validPeers = peers.filter { it.location != null && it.location.isValid() }
        val activeIds = validPeers.map { it.peerId }.toSet()

        val toRemove = peerMarkers.keys.filter { it !in activeIds }
        toRemove.forEach { id ->
            peerMarkers[id]?.let { map.overlays.remove(it) }
            peerMarkers.remove(id)
        }

        validPeers.forEach { peer ->
            val loc = peer.location!!
            val peerPt = GeoPoint(loc.latitude, loc.longitude)
            val existing = peerMarkers[peer.peerId]
            if (existing == null) {
                val marker = Marker(map).apply {
                    position = peerPt
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = MapMarkerHelper.createHikerMarkerDrawable(
                        context,
                        isSelf = false,
                        isDirect = peer.isDirectlyConnected
                    )
                    title = peer.displayName
                    snippet = "Battery: ${peer.batteryLevel}% • ${if (peer.isDirectlyConnected) "Direct Link" else "Mesh Relay"}"
                    setOnMarkerClickListener { _, _ ->
                        onPeerSelected(peer.peerId)
                        true
                    }
                }
                peerMarkers[peer.peerId] = marker
                map.overlays.add(marker)
            } else {
                existing.apply {
                    position = peerPt
                    title = peer.displayName
                    snippet = "Battery: ${peer.batteryLevel}% • ${if (peer.isDirectlyConnected) "Direct Link" else "Mesh Relay"}"
                    icon = MapMarkerHelper.createHikerMarkerDrawable(
                        context,
                        isSelf = false,
                        isDirect = peer.isDirectlyConnected
                    )
                }
            }
        }
        map.invalidate()
    }

    // Update Checkpoint Markers & Geofence Circles
    LaunchedEffect(checkpoints, checkIns, isDescentMode, mapViewRef) {
        val map = mapViewRef ?: return@LaunchedEffect
        val activeCpIds = checkpoints.map { it.checkpointId }.toSet()

        // Remove deleted checkpoints
        val toRemove = cpMarkers.keys.filter { it !in activeCpIds }
        toRemove.forEach { id ->
            cpMarkers[id]?.let { map.overlays.remove(it) }
            cpMarkers.remove(id)
            cpRadiusCircles[id]?.let { map.overlays.remove(it) }
            cpRadiusCircles.remove(id)
        }

        // Add or update checkpoint markers
        checkpoints.forEach { cp ->
            val pt = GeoPoint(cp.latitude, cp.longitude)
            val cIns = checkIns[cp.checkpointId] ?: emptyList()
            val hasLocalPassed = cIns.any { it.hikerId == localNodeId }

            // Marker
            val marker = cpMarkers.getOrPut(cp.checkpointId) {
                Marker(map).apply {
                    position = pt
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setOnMarkerClickListener { _, _ ->
                        selectedCheckpointId = cp.checkpointId
                        true
                    }
                    map.overlays.add(this)
                }
            }

            marker.apply {
                position = pt
                icon = MapMarkerHelper.createCheckpointMarkerDrawable(
                    context = context,
                    sequence = cp.sequenceNumber,
                    passedCount = cIns.size,
                    totalHikers = totalHikers,
                    hasLocalPassed = hasLocalPassed
                )
                title = "CP ${cp.sequenceNumber}: ${cp.name}"
                snippet = "Passed: ${cIns.size} hikers • Tap for Roll Call"
            }

            // Radius Geofence Circle
            val circle = cpRadiusCircles.getOrPut(cp.checkpointId) {
                Polygon(map).apply {
                    fillPaint.color = 0x20388E3C.toInt()
                    outlinePaint.color = 0x66388E3C.toInt()
                    outlinePaint.strokeWidth = 2f
                    map.overlays.add(0, this)
                }
            }
            circle.points = Polygon.pointsAsCircle(pt, cp.radiusMeters.toDouble())
        }

        // Descent line overlay
        if (isDescentMode && checkpoints.size >= 2) {
            val descentPts = checkpoints.sortedByDescending { it.sequenceNumber }.map {
                GeoPoint(it.latitude, it.longitude)
            }
            if (descentPolyline == null) {
                val poly = Polyline().apply {
                    outlinePaint.color = 0xFFE65100.toInt() // Amber trail
                    outlinePaint.strokeWidth = 5f
                    outlinePaint.isAntiAlias = true
                }
                descentPolyline = poly
                map.overlays.add(poly)
            }
            descentPolyline?.setPoints(descentPts)
        } else {
            descentPolyline?.let {
                map.overlays.remove(it)
                descentPolyline = null
            }
        }

        map.invalidate()
    }

    // Lifecycle handling for MapView
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewRef?.onPause()
                Lifecycle.Event.ON_DESTROY -> mapViewRef?.onDetach()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef?.onDetach()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapConfig.initialize(ctx)
                MapView(ctx).apply {
                    setTileSource(MapConfig.ESRI_WORLD_TOPO)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true

                    controller.setZoom(10.0)
                    controller.setCenter(GeoPoint(13.2, 75.3))

                    val polyline = Polyline().apply {
                        outlinePaint.color = 0xFF1976D2.toInt()
                        outlinePaint.strokeWidth = 6f
                        outlinePaint.isAntiAlias = true
                    }
                    breadcrumbPolyline = polyline
                    overlays.add(polyline)

                    setUseDataConnection(!isOfflineOnly)
                    mapViewRef = this
                }
            },
            update = { map ->
                map.setUseDataConnection(!isOfflineOnly)
            }
        )

        // Top Status Bar: Mode Indicator & Offline Maps Manager Trigger
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.BackgroundElevated.copy(alpha = 0.95f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isOfflineOnly) Icons.Default.WifiOff else Icons.Default.SignalCellularAlt,
                        contentDescription = null,
                        tint = if (isOfflineOnly) TrailMeshColors.NatureGreenLight else TrailMeshColors.MountainBlueLight,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = if (isOfflineOnly) "Strict Offline Mode" else "Online Tile Mode",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                        Text(
                            text = if (isOfflineOnly) "Only cached tiles; coverage may be incomplete" else "Loads tiles as you pan",
                            fontSize = 10.sp,
                            color = TrailMeshColors.TextSecondary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = isOfflineOnly,
                        onCheckedChange = { isOfflineOnly = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TrailMeshColors.NatureGreenLight,
                            checkedTrackColor = TrailMeshColors.NatureGreenLight.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    IconButton(
                        onClick = { showManagerSheet = true },
                        modifier = Modifier
                            .size(36.dp)
                            .background(TrailMeshColors.SurfaceCard, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.CloudDownload,
                            contentDescription = "Download Maps",
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Return Descent Mode Top HUD Banner
        AnimatedVisibility(
            visible = isDescentMode && nextDescentCp != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 70.dp, start = 16.dp, end = 16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = 0xFFE65100.toInt().let { Color(it) })
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "🏔️ RETRACE DESCENT",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            "Next: CP ${nextDescentCp?.sequenceNumber} (${nextDescentCp?.name})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    if (distanceToNextDescent != null) {
                        Text(
                            "${distanceToNextDescent.toInt()}m",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Map Control Floating Buttons (Right edge)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Leader Action: Mark Checkpoint FAB
            FloatingActionButton(
                onClick = {
                    if (myLocation != null && myLocation.isValid()) {
                        showCreateCpDialog = true
                    } else {
                        val isEnabled = com.example.mini_project.location.LocationTracker.isLocationEnabled(context)
                        val hasPerm = com.example.mini_project.ui.screens.permissions.PermissionUtils.hasLocationPermission(context)
                        val msg = when {
                            !hasPerm -> "Location permission required to mark checkpoint"
                            !isEnabled -> "Turn on GPS in phone settings to mark checkpoint"
                            else -> "Acquiring GPS fix… waiting for satellite lock"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                containerColor = TrailMeshColors.NatureGreenLight,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Flag, contentDescription = "Mark Checkpoint", modifier = Modifier.size(22.dp))
            }

            // Descent Retrace Mode Toggle
            if (checkpoints.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { checkpointManager?.toggleDescentMode() },
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    containerColor = if (isDescentMode) 0xFFE65100.toInt().let { Color(it) } else TrailMeshColors.BackgroundElevated,
                    contentColor = if (isDescentMode) Color.White else TrailMeshColors.TextPrimary
                ) {
                    Icon(Icons.Default.Route, contentDescription = "Descent Mode", modifier = Modifier.size(22.dp))
                }
            }

            // Erase All Checkpoints FAB
            if (checkpoints.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showClearAllDialog = true },
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    containerColor = TrailMeshColors.BackgroundElevated,
                    contentColor = TrailMeshColors.EmergencyRed
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Erase Checkpoints", modifier = Modifier.size(22.dp))
                }
            }

            // Re-center on My Location
            FloatingActionButton(
                onClick = {
                    if (myLocation != null && myLocation.isValid()) {
                        mapViewRef?.controller?.animateTo(
                            GeoPoint(myLocation.latitude, myLocation.longitude),
                            15.0,
                            1000L
                        )
                    } else {
                        val isEnabled = com.example.mini_project.location.LocationTracker.isLocationEnabled(context)
                        val hasPerm = com.example.mini_project.ui.screens.permissions.PermissionUtils.hasLocationPermission(context)
                        val msg = when {
                            !hasPerm -> "Location permission required. Enable in app permissions."
                            !isEnabled -> "Device location is OFF. Please turn on GPS in settings."
                            else -> "Acquiring GPS fix… ensure sky view if indoors."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                containerColor = TrailMeshColors.BackgroundElevated,
                contentColor = if (myLocation != null && myLocation.isValid())
                    TrailMeshColors.MountainBlueLight
                else
                    TrailMeshColors.TextMuted
            ) {
                Icon(
                    imageVector = if (myLocation != null && myLocation.isValid())
                        Icons.Default.MyLocation
                    else
                        Icons.Default.GpsNotFixed,
                    contentDescription = "Center Location",
                    modifier = Modifier.size(22.dp)
                )
            }

            // Zoom In
            FloatingActionButton(
                onClick = { mapViewRef?.controller?.zoomIn() },
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                containerColor = TrailMeshColors.BackgroundElevated,
                contentColor = TrailMeshColors.TextPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Zoom In", modifier = Modifier.size(22.dp))
            }

            // Zoom Out
            FloatingActionButton(
                onClick = { mapViewRef?.controller?.zoomOut() },
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                containerColor = TrailMeshColors.BackgroundElevated,
                contentColor = TrailMeshColors.TextPrimary
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom Out", modifier = Modifier.size(22.dp))
            }

            // Compass / Reset North
            FloatingActionButton(
                onClick = {
                    mapViewRef?.mapOrientation = 0f
                    mapViewRef?.invalidate()
                },
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                containerColor = TrailMeshColors.BackgroundElevated,
                contentColor = TrailMeshColors.TextPrimary
            ) {
                Icon(Icons.Default.Explore, contentDescription = "Reset North", modifier = Modifier.size(22.dp))
            }
        }

        // Bottom Overlay Info: GPS Stats (Altitude, Breadcrumbs, Speed)
        if (myLocation != null && myLocation.isValid()) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.BackgroundElevated.copy(alpha = 0.9f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("CHECKPOINTS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                        Text("${checkpoints.size}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.NatureGreenLight)
                    }
                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(TrailMeshColors.BorderSubtle))
                    Column {
                        Text("TRACK POINTS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                        Text("${breadcrumbPoints.size}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.MountainBlueLight)
                    }
                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(TrailMeshColors.BorderSubtle))
                    Column {
                        Text("ACCURACY", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                        Text("±${String.format(Locale.US, "%.0f", myLocation.accuracyMeters)}m", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextPrimary)
                    }
                }
            }
        }

        // Dialog: Create Checkpoint
        if (showCreateCpDialog && myLocation != null && myLocation.isValid()) {
            val trekId = activeTrek?.trekId ?: checkpointManager?.getEffectiveTrekId() ?: "DEFAULT_TREK"
            CreateCheckpointDialog(
                currentLocation = myLocation,
                nextSequence = checkpoints.size + 1,
                onDismiss = { showCreateCpDialog = false },
                onConfirm = { name, radius ->
                    showCreateCpDialog = false
                    checkpointManager?.createCheckpoint(
                        trekId = trekId,
                        name = name,
                        latitude = myLocation.latitude,
                        longitude = myLocation.longitude,
                        altitude = 0.0,
                        radiusMeters = radius,
                        creatorId = localNodeId,
                        creatorName = localDisplayName
                    )
                    Toast.makeText(context, "Checkpoint marked & broadcasted to group!", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Dialog: Erase All Checkpoints Confirmation
        if (showClearAllDialog) {
            AlertDialog(
                onDismissRequest = { showClearAllDialog = false },
                title = {
                    Text(
                        text = "Erase All Checkpoints?",
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.TextPrimary
                    )
                },
                text = {
                    Text(
                        text = "This will erase all ${checkpoints.size} checkpoint(s), roll-call records, and breadcrumb trails from this device.",
                        color = TrailMeshColors.TextSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showClearAllDialog = false
                            checkpointManager?.clearAllCheckpoints()
                            breadcrumbPoints.clear()
                            breadcrumbPolyline?.setPoints(emptyList())
                            mapViewRef?.invalidate()
                            Toast.makeText(context, "All checkpoints and trail data erased", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.EmergencyRed)
                    ) {
                        Text("Erase All", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearAllDialog = false }) {
                        Text("Cancel", color = TrailMeshColors.TextSecondary)
                    }
                },
                containerColor = TrailMeshColors.BackgroundElevated
            )
        }

        // Sheet: Roll-Call for Selected Checkpoint
        if (selectedCp != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable { selectedCheckpointId = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(modifier = Modifier.clickable(enabled = false) {}) {
                    CheckpointRollCallSheet(
                        checkpoint = selectedCp,
                        checkIns = checkIns[selectedCp.checkpointId] ?: emptyList(),
                        peers = peers,
                        localNodeId = localNodeId,
                        localDisplayName = localDisplayName,
                        myLocation = myLocation,
                        onClose = { selectedCheckpointId = null },
                        onDelete = { cpId ->
                            checkpointManager?.deleteCheckpoint(cpId)
                            selectedCheckpointId = null
                        },
                        onClearAll = {
                            showClearAllDialog = true
                            selectedCheckpointId = null
                        }
                    )
                }
            }
        }

        // Sheet: Offline Maps Manager
        if (showManagerSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable { showManagerSheet = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(modifier = Modifier.clickable(enabled = false) {}) {
                    OfflineMapManagerSheet(
                        offlineMapManager = offlineMapManager,
                        mapView = mapViewRef,
                        onClose = { showManagerSheet = false },
                        onNavigateToRegion = { region ->
                            showManagerSheet = false
                            val center = GeoPoint(
                                (region.north + region.south) / 2.0,
                                (region.east + region.west) / 2.0
                            )
                            mapViewRef?.controller?.animateTo(center, region.minZoom.toDouble() + 1.0, 1000L)
                        }
                    )
                }
            }
        }
    }
}
