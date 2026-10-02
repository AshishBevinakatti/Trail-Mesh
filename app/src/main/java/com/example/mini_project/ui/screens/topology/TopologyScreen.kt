package com.example.mini_project.ui.screens.topology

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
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

    var isMapMode by remember { mutableStateOf(true) } // Map vs Topology
    var selectedPeerId by remember { mutableStateOf(peers.firstOrNull()?.peerId) }
    val selectedPeer = peers.find { it.peerId == selectedPeerId }

    val allNodeIds = remember(peers, localNodeId) {
        listOf(localNodeId) + peers.map { it.peerId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Trail Mesh Map",
            onBackClick = onBackClick
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // Interactive Terrain & Mesh Map Canvas (Screen 7 design)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // 1. Topographic map background contour curves
                if (isMapMode) {
                    val contourColor = Color(0xFF0F2D33).copy(alpha = 0.7f)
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
                    drawPath(ridgePath, TrailMeshColors.BorderSubtle.copy(alpha = 0.3f), style = Stroke(width = 2f))
                }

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
                            0 -> 0.68f // Rahul
                            1 -> 0.78f // Sam
                            2 -> 0.30f // Neha
                            else -> 0.88f // John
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
                            color = TrailMeshColors.TextMuted,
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

            // Top Toggle Tabs & Legend Overlay (Top Left & Center)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Map vs Topology Toggle Pills
                Row(
                    modifier = Modifier
                        .background(TrailMeshColors.SurfaceDark.copy(alpha = 0.9f), shape = RoundedCornerShape(14.dp))
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clickable { isMapMode = true }
                            .background(
                                if (isMapMode) TrailMeshColors.MintSoft else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Map",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMapMode) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clickable { isMapMode = false }
                            .background(
                                if (!isMapMode) TrailMeshColors.MintSoft else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Topology",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isMapMode) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
                        )
                    }
                }

                // Legend Box (Top Right matching Screen 7)
                Card(
                    modifier = Modifier.width(140.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceDark.copy(alpha = 0.92f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LegendRow(color = TrailMeshColors.MountainBlueLight, label = "You")
                        LegendRow(color = TrailMeshColors.NatureGreenLight, label = "Hiker")
                        LegendRow(color = TrailMeshColors.SunriseAmber, label = "Relay Link", isLine = true)
                        LegendRow(color = TrailMeshColors.TextMuted, label = "Possible Route", isDotted = true)
                        LegendRow(color = TrailMeshColors.EmergencyRed, label = "Offline")
                    }
                }
            }

            // Bottom Selected Hiker Floating Card (Screen 7 design)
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
                                .background(TrailMeshColors.SurfaceDark, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (selectedPeer?.displayName ?: "John").take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = TrailMeshColors.MintSoft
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
                                text = selectedPeer?.displayName ?: "John",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Text(
                                text = if (selectedPeer?.isDirectlyConnected == true) "Direct BLE Link • Active" else "Reachable • 3 hops",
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
            color = TrailMeshColors.TextPrimary
        )
    }
}
