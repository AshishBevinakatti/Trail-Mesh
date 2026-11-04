package com.example.mini_project.ui.screens.route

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
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.geo.HopDistanceCalculator
import com.example.mini_project.domain.geo.PeerDistance
import com.example.mini_project.domain.model.Route
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.ui.MainViewModel
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.mini_project.R
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import kotlinx.coroutines.delay

@Composable
fun RouteToFriendScreen(
    viewModel: MainViewModel,
    initialPeerId: String? = null,
    onBackClick: () -> Unit = {},
    onStartChat: (String) -> Unit,
    onViewOnMap: () -> Unit = {}
) {
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val routes by viewModel.routes.collectAsState()
    val peerRoutes by viewModel.peerRoutes.collectAsState()
    val myLocation by viewModel.myLocation.collectAsState()

    // Keep relative fix ages and 60-second freshness honest while this screen
    // stays open, even when no new location packet arrives.
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(5_000L)
        }
    }

    var selectedPeerId by remember { mutableStateOf(initialPeerId ?: peers.firstOrNull()?.peerId) }
    val selectedPeer = peers.find { it.peerId == selectedPeerId }
    val selectedDistance = selectedPeer?.let { peer ->
        PeerDistance.resolve(
            myLocation = myLocation,
            peerLocation = peer.location,
            fallback = peer.proximity,
            now = now
        )
    }

    // Resolve the freshest BFS route for the selected peer. The stored route
    // list is only a fallback: it is refreshed on discovery/loss, while
    // peerRoutes follows every topology gossip update.
    val activeRoute = remember(selectedPeerId, peerRoutes, routes, peers) {
        selectedPeerId?.let { id ->
            peerRoutes[id]
                ?: routes.find { it.destination == id && it.isValid }
                ?: selectedPeer?.takeIf { it.isDirectlyConnected }?.let {
                    Route.direct(localNodeId, it.peerId)
                }
        }
    }

    // Per-hop GPS distances for the resolved path. A relay that does not share
    // location makes only its own leg unknown; the rest stay visible.
    val pathDistance = remember(activeRoute, peers, myLocation, localNodeId, now) {
        activeRoute?.let { route ->
            val locations = buildMap<String, SharedLocation?> {
                put(localNodeId, myLocation)
                peers.forEach { peer -> put(peer.peerId, peer.location) }
            }
            HopDistanceCalculator.calculate(route.path, locations, now)
        }
    }

    val hopCount = activeRoute?.hopCount ?: if (selectedPeer?.isDirectlyConnected == true) 1 else 0
    val targetName = selectedPeer?.displayName ?: "Companion"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = if (selectedPeer != null) "Route to $targetName" else "Mesh Routing Path",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scenic Mountain Header Banner
            Card(
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_route),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )
            }

            // Route Stepper Card (Cream/White Card matching Screen 11)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.CreamWhite)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (selectedPeer == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No Companion Selected",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Select a companion from Nearby Hikers or Map to inspect their mesh routing path.",
                                fontSize = 12.sp,
                                color = Color(0xFF5A7578),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    } else {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = TrailMeshShapes.CardSmall,
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.MintSoft.copy(alpha = 0.5f)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.NatureGreenPrimary.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "⚠️ BLE MESH ROUTING PATH: Wireless relay hops, not a walking trail. Hop distances are straight-line GPS estimates.",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TrailMeshColors.NatureGreenPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Text(
                            text = if (activeRoute != null) "Reachable via $hopCount hop${if (hopCount > 1) "s" else ""}" else if (selectedPeer.isDirectlyConnected) "Direct BLE Link Active" else "Discovering Multi-hop Route...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = TrailMeshColors.TextDark
                        )

                        if (pathDistance != null && hopCount > 1) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append(pathDistance.summaryLabel())
                                    pathDistance.straightLineLabel()?.let { append(" • $it") }
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF5A7578)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        if (activeRoute != null && activeRoute.path.isNotEmpty()) {
                            val nodeNames = activeRoute.path.map { nodeId ->
                                when {
                                    nodeId == localNodeId -> "$localDisplayName (You)"
                                    nodeId == selectedPeer.peerId -> targetName
                                    else -> peers.find { it.peerId == nodeId }?.displayName ?: "Relay (${nodeId.take(4)})"
                                }
                            }

                            activeRoute.path.forEachIndexed { index, _ ->
                                val isFirst = index == 0
                                val isLast = index == activeRoute.path.size - 1

                                val leg = pathDistance?.legs?.getOrNull(index - 1)
                                val previousName = if (index == 1) "you" else nodeNames.getOrNull(index - 1)
                                val legText = when {
                                    isFirst -> null
                                    leg == null -> "Route leg pending"
                                    leg.hasGps -> "${GeoDistance.formatDistance(leg.meters!!)} from $previousName"
                                    else -> "GPS off on this leg"
                                }

                                val nodeSubtitle = when {
                                    isFirst -> activeTrekName ?: "Local Origin"
                                    isLast -> "$hopCount hop${if (hopCount > 1) "s" else ""} • ${legText ?: "route pending"}"
                                    else -> legText ?: "Relay"
                                }

                                val dotColor = when {
                                    isFirst -> TrailMeshColors.MountainBlueLight
                                    isLast -> TrailMeshColors.SunriseAmber
                                    else -> TrailMeshColors.NatureGreenLight
                                }

                                TimelineNodeItem(
                                    name = nodeNames[index],
                                    subtitle = nodeSubtitle,
                                    dotColor = dotColor,
                                    isLast = isLast
                                )
                            }
                        } else if (selectedPeer.isDirectlyConnected) {
                            TimelineNodeItem(
                                name = "$localDisplayName (You)",
                                subtitle = activeTrekName ?: "Local Origin",
                                dotColor = TrailMeshColors.MountainBlueLight,
                                isLast = false
                            )
                            TimelineNodeItem(
                                name = targetName,
                                subtitle = "1 hop • ${selectedDistance?.label ?: "Direct BLE connection"}",
                                dotColor = TrailMeshColors.NatureGreenLight,
                                isLast = true
                            )
                        } else {
                            TimelineNodeItem(
                                name = "$localDisplayName (You)",
                                subtitle = activeTrekName ?: "Local Origin",
                                dotColor = TrailMeshColors.MountainBlueLight,
                                isLast = false
                            )
                            TimelineNodeItem(
                                name = targetName,
                                subtitle = "Broadcasting discovery packets...",
                                dotColor = TrailMeshColors.SunriseAmber,
                                isLast = true
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Primary Button: Send Message (Mint Green Pill)
                    Button(
                        onClick = {
                            selectedPeerId?.let { onStartChat(it) }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.NatureGreenPrimary,
                            contentColor = Color.White
                        ),
                        shape = TrailMeshShapes.ButtonPill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Send Message",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Secondary Button: View on Map
                    Button(
                        onClick = onViewOnMap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.CreamPrimary,
                            contentColor = TrailMeshColors.TextDark
                        ),
                        shape = TrailMeshShapes.ButtonPill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hub,
                            contentDescription = null,
                            tint = TrailMeshColors.TextDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "View on Map",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineNodeItem(
    name: String,
    subtitle: String,
    dotColor: Color,
    isLast: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            // Node Dot
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(dotColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )

            // Connecting Vertical Line
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(38.dp)
                        .background(Color(0xFFCBD5E1))
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 16.dp)) {
            Text(
                text = name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = TrailMeshColors.TextDark
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color(0xFF5A7578)
            )
        }
    }
}
