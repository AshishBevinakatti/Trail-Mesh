package com.example.mini_project.ui.screens.peers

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
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.ProximityBadge
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NearbyPeersScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onChatWithPeer: (String) -> Unit,
    onViewRouteToPeer: (String) -> Unit
) {
    val rawPeers by viewModel.peers.collectAsState()
    val peers = rawPeers.filter { !viewModel.peerManager.isSelfNode(it.peerId) }
    val isScanning by viewModel.isScanning.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()

    var isRadarView by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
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
                    .background(TrailMeshColors.SurfaceDark, shape = RoundedCornerShape(14.dp))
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
                        color = if (isRadarView) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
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
                        color = if (!isRadarView) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
                    )
                }
            }

            if (isRadarView) {
                // Circular Concentric Radar Canvas (Screen 6 design)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    RadarVisualizer(
                        peers = peers,
                        onNodeClick = { peerId -> onChatWithPeer(peerId) }
                    )
                }
            } else {
                // List View (Cards for each hiker)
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
                                tint = TrailMeshColors.TextMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No Hikers Detected",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Companions will appear when within Bluetooth range (~30m).",
                                fontSize = 12.sp,
                                color = TrailMeshColors.TextMuted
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
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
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
                            color = TrailMeshColors.TextPrimary
                        )
                        Text(
                            text = if (isScanning) "Updating via Bluetooth Low Energy..." else "Radio Standby",
                            fontSize = 12.sp,
                            color = TrailMeshColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarVisualizer(
    peers: List<Peer>,
    onNodeClick: (String) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = minOf(size.width, size.height) * 0.44f

            // 3 Concentric Radar Rings
            val ringCount = 3
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

            for (i in 1..ringCount) {
                val r = maxRadius * (i.toFloat() / ringCount)
                drawCircle(
                    color = TrailMeshColors.BorderSubtle.copy(alpha = 0.6f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.5f, pathEffect = if (i == 2) dashEffect else null)
                )
            }

            // Crosshair lines
            drawLine(
                color = TrailMeshColors.BorderSubtle.copy(alpha = 0.35f),
                start = Offset(center.x - maxRadius, center.y),
                end = Offset(center.x + maxRadius, center.y),
                strokeWidth = 1f
            )
            drawLine(
                color = TrailMeshColors.BorderSubtle.copy(alpha = 0.35f),
                start = Offset(center.x, center.y - maxRadius),
                end = Offset(center.x, center.y + maxRadius),
                strokeWidth = 1f
            )
        }

        // Center Node: "You" (Green circle with hiker icon)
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

        // Surrounding Hiker Nodes plotted around radar
        peers.forEachIndexed { index, peer ->
            // Distribute around radar circle with varied radius and angle
            val angle = (2 * Math.PI * index / maxOf(peers.size, 1)) - (Math.PI / 4)
            val radiusFactor = when {
                peer.rssi > -65 -> 0.35f
                peer.rssi > -80 -> 0.65f
                else -> 0.88f
            }

            // Approximate distance text based on RSSI
            val distLabel = when {
                peer.rssi > -65 -> "12 m"
                peer.rssi > -80 -> "28 m"
                else -> "45 m"
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                val xBias = (0.5f + (radiusFactor * 0.40f * cos(angle)).toFloat()).coerceIn(0.1f, 0.9f)
                val yBias = (0.5f + (radiusFactor * 0.40f * sin(angle)).toFloat()).coerceIn(0.1f, 0.9f)

                Box(
                    modifier = Modifier
                        .align(androidx.compose.ui.BiasAlignment(xBias * 2 - 1f, yBias * 2 - 1f))
                        .clickable { onNodeClick(peer.peerId) }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(TrailMeshColors.SurfaceCard, CircleShape)
                                .border(1.5.dp, TrailMeshColors.MintSoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = peer.displayName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = TrailMeshColors.MintSoft
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = peer.displayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                        Text(
                            text = distLabel,
                            fontSize = 10.sp,
                            color = TrailMeshColors.NatureGreenLight,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HikerRadarListRow(
    peer: Peer,
    onChat: () -> Unit,
    onRoute: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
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
                    .background(TrailMeshColors.SurfaceDark, CircleShape)
                    .border(1.dp, TrailMeshColors.BorderSubtle, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = peer.displayName.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = TrailMeshColors.MintSoft
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TrailMeshColors.TextPrimary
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
                    val linkType = when {
                        peer.isDirectlyConnected -> "Connected"
                        peer.rssi != 0 -> "Direct BLE"
                        else -> "Multi-hop"
                    }
                    Text(
                        text = "${peer.rssi} dBm • $linkType",
                        fontSize = 11.sp,
                        color = TrailMeshColors.TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                ProximityBadge(proximity = peer.proximity)
            }

            FilledTonalIconButton(
                onClick = onRoute,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = TrailMeshColors.SurfaceDark,
                    contentColor = TrailMeshColors.TextPrimary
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
