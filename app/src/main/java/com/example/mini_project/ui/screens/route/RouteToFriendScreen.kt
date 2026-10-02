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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Route
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePineLight
import com.example.mini_project.ui.theme.AlpinePinePrimary
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber
import com.example.mini_project.ui.theme.TrailAmberSoft

@Composable
fun RouteToFriendScreen(
    viewModel: MainViewModel,
    initialPeerId: String? = null,
    onStartChat: (String) -> Unit
) {
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val routes by viewModel.routes.collectAsState()

    var selectedPeerId by remember { mutableStateOf(initialPeerId ?: peers.firstOrNull()?.peerId) }
    val selectedPeer = peers.find { it.peerId == selectedPeerId }

    // Resolve route for selected peer
    val activeRoute = remember(selectedPeerId, routes, peers) {
        if (selectedPeerId == null) null
        else {
            // First check cached routes
            routes.find { it.destination == selectedPeerId && it.isValid }
                ?: if (selectedPeer?.isDirectlyConnected == true) {
                    Route.direct(localNodeId, selectedPeer.peerId)
                } else null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Destination Selector Header
        Text(
            text = "Select Hiker to Locate Path",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = SlateGranite
        )

        if (peers.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MountainBorder, RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = "No hikers detected in range yet. Open Trail Radar to scan for companions.",
                    fontSize = 13.sp,
                    color = SlateGraniteMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.height(115.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(peers) { peer ->
                    val isSelected = peer.peerId == selectedPeerId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPeerId = peer.peerId }
                            .then(
                                if (isSelected) Modifier.border(1.5.dp, AlpinePinePrimary, RoundedCornerShape(10.dp))
                                else Modifier.border(1.dp, MountainBorder, RoundedCornerShape(10.dp))
                            ),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) AlpinePineSoft else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(
                                        if (isSelected) AlpinePinePrimary else SlateGraniteLight,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = peer.displayName.take(1).uppercase(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (isSelected) Color.White else SlateGranite
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Text(
                                text = peer.displayName,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp,
                                color = if (isSelected) AlpinePineDark else SlateGranite,
                                modifier = Modifier.weight(1f)
                            )

                            Box(
                                modifier = Modifier
                                    .background(
                                        if (peer.isDirectlyConnected) AlpinePineLight.copy(alpha = 0.2f) else TrailAmberSoft,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (peer.isDirectlyConnected) "Direct (1 Hop)" else "Multi-hop Relay",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (peer.isDirectlyConnected) AlpinePineDark else TrailAmber
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Mesh Route Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MountainBorder, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = null,
                            tint = AlpinePinePrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "TRAIL MESH PATH",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AlpinePinePrimary,
                            letterSpacing = 1.sp
                        )
                    }

                    Text(
                        text = if (activeRoute != null) "Hops: ${activeRoute.hopCount}" else "Standby",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = SlateGraniteMuted
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (activeRoute != null && activeRoute.path.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        activeRoute.path.forEachIndexed { index, nodeId ->
                            val isSource = index == 0
                            val isDestination = index == activeRoute.path.size - 1
                            val nodeName = when {
                                isSource -> "You ($localDisplayName)"
                                isDestination -> selectedPeer?.displayName ?: "Destination ($nodeId)"
                                else -> peers.find { it.peerId == nodeId }?.displayName ?: "Relay Companion ($nodeId)"
                            }

                            HopNodeItem(
                                name = nodeName,
                                nodeId = nodeId,
                                isSource = isSource,
                                isDestination = isDestination
                            )

                            if (index < activeRoute.path.size - 1) {
                                Box(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = "Forwarded to",
                                        tint = AlpinePinePrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .background(SlateGraniteLight, shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Route,
                                contentDescription = null,
                                tint = SlateGraniteMuted,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No Direct Route Discovered Yet",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = SlateGranite
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "This hiker is currently beyond direct radio reach and has no relay in range. Any message you send will be stored safely and forwarded as soon as a relay appears.",
                            fontSize = 12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = SlateGraniteMuted,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (selectedPeerId != null) {
            Button(
                onClick = { onStartChat(selectedPeerId ?: "") },
                colors = ButtonDefaults.buttonColors(containerColor = AlpinePinePrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Trail Chat with ${selectedPeer?.displayName ?: "Companion"}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun HopNodeItem(
    name: String,
    nodeId: String,
    isSource: Boolean,
    isDestination: Boolean
) {
    val bgColor = when {
        isSource -> AlpinePineSoft
        isDestination -> Color(0xFFE8F5E9)
        else -> TrailAmberSoft
    }

    val textColor = when {
        isSource -> AlpinePineDark
        isDestination -> Color(0xFF1B5E20)
        else -> TrailAmber
    }

    val badgeLabel = when {
        isSource -> "YOUR PHONE (ORIGIN)"
        isDestination -> "DESTINATION HIKER"
        else -> "RELAY HIKER"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isSource || isDestination) Icons.Default.Person else Icons.AutoMirrored.Filled.DirectionsWalk,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = textColor
                    )
                    Text(
                        text = "ID: ${nodeId.take(12)}",
                        fontSize = 10.sp,
                        color = textColor.copy(alpha = 0.75f)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.7f), shape = RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeLabel,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
        }
    }
}
