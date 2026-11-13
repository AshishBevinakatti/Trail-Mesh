package com.example.mini_project.ui.screens.topology

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.mini_project.map.ui.OfflineMapView
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.R
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TopologyScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onNodeSelected: (String) -> Unit
) {
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val adjacencyList by viewModel.adjacencyList.collectAsState()
    val myLocation by viewModel.myLocation.collectAsState()
    val activeTrek by viewModel.activeTrek.collectAsState()

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.startMapLocationTracking()
        }
    }

    LaunchedEffect(Unit) {
        if (PermissionUtils.hasLocationPermission(context)) {
            viewModel.startMapLocationTracking()
        } else {
            permissionLauncher.launch(PermissionUtils.getLocationPermissions())
        }
    }

    var isMapMode by remember { mutableStateOf(true) } // Map vs Topology
    var selectedPeerId by remember { mutableStateOf(peers.firstOrNull()?.peerId) }
    val selectedPeer = peers.find { it.peerId == selectedPeerId }

    val allNodeIds = remember(peers, localNodeId) {
        listOf(localNodeId) + peers.filter { !viewModel.peerManager.isSelfNode(it.peerId) }.map { it.peerId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = if (isMapMode) "Offline GPS Map" else "Trail Mesh Topology",
            onBackClick = onBackClick
        )

        // Map vs Topology Toggle Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TrailMeshColors.CreamPrimary)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.95f), shape = RoundedCornerShape(14.dp))
                    .padding(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clickable { isMapMode = true }
                        .background(
                            if (isMapMode) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Karnataka Map",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isMapMode) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                    )
                }

                Box(
                    modifier = Modifier
                        .clickable { isMapMode = false }
                        .background(
                            if (!isMapMode) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Mesh Topology",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!isMapMode) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            if (isMapMode) {
                OfflineMapView(
                    offlineMapManager = viewModel.offlineMapManager,
                    myLocation = myLocation,
                    localNodeId = localNodeId,
                    localDisplayName = localDisplayName,
                    peers = peers,
                    activeTrek = activeTrek,
                    checkpointManager = viewModel.checkpointManager,
                    onPeerSelected = onNodeSelected,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Topographic photo base under the mesh canvas
                Image(
                    painter = painterResource(id = R.drawable.bg_map),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Interactive Terrain & Mesh Map Canvas (Screen 7 design)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // 1. Topographic map background contour curves
                    val contourColor = Color.White.copy(alpha = 0.55f)
                    val strokeContour = Stroke(width = 1.5f)

                    // Draw topographic contour lines
                    for (i in 1..7) {
                        val path = Path().apply {
                            moveTo(0f, h * (0.12f * i))
                            cubicTo(
                                w * 0.25f, h * (0.12f * i - 0.05f),
                                w * 0.65f, h * (0.12f * i + 0.08f),
                                w, h * (0.12f * i - 0.03f)
                            )
                        }
                        drawPath(path, contourColor, style = strokeContour)
                    }

                    // Stylized mountain ridges
                    val ridgePath = Path().apply {
                        moveTo(w * 0.1f, h * 0.45f)
                        lineTo(w * 0.28f, h * 0.28f)
                        lineTo(w * 0.45f, h * 0.42f)
                        lineTo(w * 0.75f, h * 0.20f)
                        lineTo(w * 0.95f, h * 0.38f)
                    }
                    drawPath(ridgePath, Color.White.copy(alpha = 0.65f), style = Stroke(width = 2f))

                    // 2. Compute dynamic node coordinates
                    val nodeCount = allNodeIds.size
                    val nodePositions = mutableMapOf<String, Offset>()

                    if (nodeCount == 1) {
                        nodePositions[localNodeId] = Offset(0.5f, 0.5f)
                    } else {
                        nodePositions[localNodeId] = Offset(0.35f, 0.68f) // You (Bottom-left)
                        val otherNodes = allNodeIds.filter { it != localNodeId }
                        otherNodes.forEachIndexed { idx, id ->
                            val fixedX = when (idx % 4) {
                                0 -> 0.68f // Node offset 0
                                1 -> 0.78f // Node offset 1
                                2 -> 0.30f // Node offset 2
                                else -> 0.88f // Node offset 3
                            }
                            val fixedY = when (idx % 4) {
                                0 -> 0.58f
                                1 -> 0.42f
                                2 -> 0.38f
                                else -> 0.64f
                            }
                            nodePositions[id] = Offset(fixedX, fixedY)
                        }
                    }

                    // 3. Draw Links between nodes
                    // Direct connections (Green solid lines)
                    peers.filter { it.isDirectlyConnected }.forEach { peer ->
                        val p1 = nodePositions[localNodeId]
                        val p2 = nodePositions[peer.peerId]
                        if (p1 != null && p2 != null) {
                            drawLine(
                                color = TrailMeshColors.NatureGreenLight,
                                start = Offset(p1.x * w, p1.y * h),
                                end = Offset(p2.x * w, p2.y * h),
                                strokeWidth = 4f
                            )
                        }
                    }

                    // Relay links from adjacency list (Orange solid line)
                    adjacencyList.forEach { (src, targets) ->
                        val p1 = nodePositions[src]
                        targets.forEach { target ->
                            val p2 = nodePositions[target]
                            if (p1 != null && p2 != null && src != localNodeId && target != localNodeId) {
                                drawLine(
                                    color = TrailMeshColors.SunriseAmber,
                                    start = Offset(p1.x * w, p1.y * h),
                                    end = Offset(p2.x * w, p2.y * h),
                                    strokeWidth = 3f
                                )
                            }
                        }
                    }

                    // Possible multi-hop routes (Dotted line)
                    if (peers.size >= 2) {
                        val pFirst = nodePositions[peers.first().peerId]
                        val pLast = nodePositions[peers.last().peerId]
                        if (pFirst != null && pLast != null) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.85f),
                                start = Offset(pFirst.x * w, pFirst.y * h),
                                end = Offset(pLast.x * w, pLast.y * h),
                                strokeWidth = 2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )
                        }
                    }

                    // 4. Draw Nodes
                    allNodeIds.forEach { id ->
                        val pos = nodePositions[id]
                        if (pos != null) {
                            val isLocal = id == localNodeId
                            val peer = peers.find { it.peerId == id }
                            val isOffline = peer != null && !peer.isDirectlyConnected && (System.currentTimeMillis() - peer.lastSeen > 300000)
                            val center = Offset(pos.x * w, pos.y * h)

                            val nodeColor = when {
                                isLocal -> TrailMeshColors.MountainBlueLight // Blue for You
                                isOffline -> TrailMeshColors.EmergencyRed // Red for offline
                                peer?.isDirectlyConnected == true -> TrailMeshColors.NatureGreenLight // Green for connected
                                else -> TrailMeshColors.SunriseAmber // Orange for relay
                            }

                            // Outer ring halo
                            drawCircle(
                                color = nodeColor.copy(alpha = 0.25f),
                                radius = if (isLocal) 26f else 22f,
                                center = center
                            )

                            // Solid node
                            drawCircle(
                                color = nodeColor,
                                radius = if (isLocal) 16f else 13f,
                                center = center
                            )

                            // White border
                            drawCircle(
                                color = Color.White,
                                radius = if (isLocal) 16f else 13f,
                                center = center,
                                style = Stroke(width = 2f)
                            )
                        }
                    }
                }

                // Legend Box (Top Right matching Screen 7)
                Card(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .width(140.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LegendRow(color = TrailMeshColors.MountainBlueLight, label = "You")
                        LegendRow(color = TrailMeshColors.NatureGreenLight, label = "Hiker")
                        LegendRow(color = TrailMeshColors.SunriseAmber, label = "Relay Link", isLine = true)
                        LegendRow(color = Color(0xFF8A9A9B), label = "Possible Route", isDotted = true)
                        LegendRow(color = TrailMeshColors.EmergencyRed, label = "Offline")
                    }
                }

                // Bottom Selected Hiker Floating Card (Screen 7 design)
                if (selectedPeer != null) {
                    Card(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(16.dp),
                        shape = TrailMeshShapes.CardLarge,
                        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.CreamWhite)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Avatar
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(TrailMeshColors.MintSoft, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = selectedPeer.displayName.take(1).uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = TrailMeshColors.NatureGreenPrimary
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Selected Hiker",
                                        fontSize = 11.sp,
                                        color = Color(0xFF5A7578)
                                    )
                                    Text(
                                        text = selectedPeer.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = TrailMeshColors.TextDark
                                    )
                                    Text(
                                        text = if (selectedPeer.isDirectlyConnected) "Direct BLE Link • Active" else "Mesh Relayed Node",
                                        fontSize = 12.sp,
                                        color = TrailMeshColors.NatureGreenPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    selectedPeerId?.let { onNodeSelected(it) }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TrailMeshColors.NatureGreenPrimary,
                                    contentColor = Color.White
                                ),
                                shape = TrailMeshShapes.ButtonPill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = "View Route",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else if (peers.isEmpty()) {
                    Card(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(16.dp),
                        shape = TrailMeshShapes.CardMedium,
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Radar,
                                contentDescription = null,
                                tint = TrailMeshColors.NatureGreenPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Scanning Mesh Topology",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TrailMeshColors.TextDark
                                )
                                Text(
                                    text = "Nearby hikers and relay links will appear on the map as discovered.",
                                    fontSize = 12.sp,
                                    color = TrailMeshColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendRow(
    color: Color,
    label: String,
    isLine: Boolean = false,
    isDotted: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isLine) {
            Box(
                modifier = Modifier
                    .size(width = 12.dp, height = 3.dp)
                    .background(color, RoundedCornerShape(1.dp))
            )
        } else if (isDotted) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(modifier = Modifier.size(3.dp).background(color, CircleShape))
                Box(modifier = Modifier.size(3.dp).background(color, CircleShape))
                Box(modifier = Modifier.size(3.dp).background(color, CircleShape))
            }
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color, CircleShape)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = label,
            fontSize = 11.sp,
            color = TrailMeshColors.TextDark
        )
    }
}
