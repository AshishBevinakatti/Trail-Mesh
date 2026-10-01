package com.example.mini_project.ui.screens.route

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.KeyboardArrowDown

import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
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
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.Route
import com.example.mini_project.ui.MainViewModel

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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Destination Selector Header
        Text(
            text = "Select Destination Peer",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        LazyColumn(
            modifier = Modifier.height(110.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(peers) { peer ->
                val isSelected = peer.peerId == selectedPeerId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedPeerId = peer.peerId },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = peer.displayName,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (peer.isDirectlyConnected) "Direct" else "Multi-hop",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Route Visualization Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ACTIVE MESH PATH",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Hop Count: ${activeRoute?.hopCount ?: 0}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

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
                                else -> peers.find { it.peerId == nodeId }?.displayName ?: "Relay ($nodeId)"
                            }

                            HopNodeItem(
                                name = nodeName,
                                nodeId = nodeId,
                                isSource = isSource,
                                isDestination = isDestination
                            )

                            if (index < activeRoute.path.size - 1) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Relays to",
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Current Route Found",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Destination is currently out of range and has no active relay. Messages will be stored in queue until a route is discovered.",
                            fontSize = 12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (selectedPeerId != null) {
            Button(
                onClick = { onStartChat(selectedPeerId ?: "") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)

                Spacer(modifier = Modifier.width(8.dp))
                Text("Chat with ${selectedPeer?.displayName ?: "Node"}")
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
        isSource -> Color(0xFFE3F2FD)
        isDestination -> Color(0xFFE8F5E9)
        else -> Color(0xFFFFF3E0)
    }

    val textColor = when {
        isSource -> Color(0xFF1565C0)
        isDestination -> Color(0xFF2E7D32)
        else -> Color(0xFFE65100)
    }

    val badgeLabel = when {
        isSource -> "ORIGIN"
        isDestination -> "DESTINATION"
        else -> "RELAY NODE"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, shape = RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = textColor)
                Text(text = "Node: $nodeId", fontSize = 10.sp, color = textColor.copy(alpha = 0.8f))
            }
            Text(text = badgeLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = textColor)
        }
    }
}
