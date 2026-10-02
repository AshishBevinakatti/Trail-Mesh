package com.example.mini_project.ui.screens.topology

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePineLight
import com.example.mini_project.ui.theme.AlpinePinePrimary
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteDark
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber
import com.example.mini_project.ui.theme.TrailAmberLight
import com.example.mini_project.ui.theme.TrailAmberSoft
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TopologyScreen(
    viewModel: MainViewModel,
    onNodeSelected: (String) -> Unit
) {
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val adjacencyList by viewModel.adjacencyList.collectAsState()

    // Build complete node map including local node
    val allNodeIds = remember(peers, localNodeId) {
        listOf(localNodeId) + peers.map { it.peerId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Topology Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = AlpinePineSoft)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(AlpinePinePrimary, shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Hub,
                        contentDescription = "Trail Map",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXPEDITION TRAIL MAP",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AlpinePinePrimary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Live Mesh Topology",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = AlpinePineDark
                    )
                    Text(
                        text = "${allNodeIds.size} hikers in network • Graph updates in real-time",
                        fontSize = 12.sp,
                        color = SlateGraniteMuted
                    )
                }
            }
        }

        // Tactical Visual Graph Canvas
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SlateGraniteDark)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val nodeCount = allNodeIds.size
                val nodePositions = remember(allNodeIds) {
                    val map = mutableMapOf<String, Offset>()
                    if (nodeCount == 1) {
                        map[localNodeId] = Offset(0.5f, 0.5f)
                    } else {
                        // Place local node in center, others in a ring around it
                        map[localNodeId] = Offset(0.5f, 0.5f)
                        val otherNodes = allNodeIds.filter { it != localNodeId }
                        otherNodes.forEachIndexed { index, id ->
                            val angle = (2 * Math.PI * index / otherNodes.size) - (Math.PI / 2)
                            val x = 0.5f + 0.36f * cos(angle).toFloat()
                            val y = 0.5f + 0.36f * sin(angle).toFloat()
                            map[id] = Offset(x, y)
                        }
                    }
                    map
                }

                Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    val w = size.width
                    val h = size.height

                    // Draw secondary edges from adjacency list first (background links)
                    adjacencyList.forEach { (src, targets) ->
                        val p1 = nodePositions[src]
                        targets.forEach { target ->
                            val p2 = nodePositions[target]
                            if (p1 != null && p2 != null && src != localNodeId && target != localNodeId) {
                                drawLine(
                                    color = Color(0xFF64B5F6).copy(alpha = 0.6f),
                                    start = Offset(p1.x * w, p1.y * h),
                                    end = Offset(p2.x * w, p2.y * h),
                                    strokeWidth = 3f
                                )
                            }
                        }
                    }

                    // Draw direct connections from local node
                    peers.filter { it.isDirectlyConnected }.forEach { peer ->
                        val p1 = nodePositions[localNodeId]
                        val p2 = nodePositions[peer.peerId]
                        if (p1 != null && p2 != null) {
                            drawLine(
                                color = AlpinePineLight,
                                start = Offset(p1.x * w, p1.y * h),
                                end = Offset(p2.x * w, p2.y * h),
                                strokeWidth = 5f
                            )
                        }
                    }

                    // Draw Node Circles
                    allNodeIds.forEach { id ->
                        val pos = nodePositions[id]
                        if (pos != null) {
                            val isLocal = id == localNodeId
                            val center = Offset(pos.x * w, pos.y * h)

                            if (isLocal) {
                                // Outer glow ring for local node
                                drawCircle(
                                    color = TrailAmber.copy(alpha = 0.25f),
                                    radius = 32f,
                                    center = center
                                )
                                drawCircle(
                                    color = TrailAmber,
                                    radius = 20f,
                                    center = center
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 20f,
                                    center = center,
                                    style = Stroke(width = 2.5f)
                                )
                            } else {
                                drawCircle(
                                    color = AlpinePineLight,
                                    radius = 16f,
                                    center = center
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 16f,
                                    center = center,
                                    style = Stroke(width = 2f)
                                )
                            }
                        }
                    }
                }

                // Legend at bottom
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .background(Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).background(TrailAmber, CircleShape))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("You", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).background(AlpinePineLight, CircleShape))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hikers", color = Color.White, fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(12.dp, 2.dp).background(AlpinePineLight))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Direct Link", color = Color.White, fontSize = 10.sp)
                    }
                }
            }
        }

        // Relay Links List
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Trail Relay Links",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SlateGranite
            )
            Text(
                text = "Who can reach whom",
                fontSize = 11.sp,
                color = SlateGraniteMuted
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Local node's direct neighbors
            item {
                TrailLinkRow(
                    nodeName = "$localDisplayName (You)",
                    isLocal = true,
                    neighbors = peers.filter { it.isDirectlyConnected }.map { it.displayName }
                )
            }

            // Other nodes in the mesh
            items(peers) { peer ->
                val directNeighbors = adjacencyList[peer.peerId]?.toList() ?: emptyList()
                val displayNeighbors = if (peer.isDirectlyConnected) {
                    listOf("$localDisplayName (You)") + directNeighbors
                } else {
                    directNeighbors
                }
                TrailLinkRow(
                    nodeName = peer.displayName,
                    isLocal = false,
                    neighbors = displayNeighbors
                )
            }
        }
    }
}

@Composable
private fun TrailLinkRow(nodeName: String, isLocal: Boolean, neighbors: List<String>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MountainBorder, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(
                        if (isLocal) TrailAmber else AlpinePineLight,
                        shape = CircleShape
                    )
            )

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = nodeName,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (isLocal) AlpinePineDark else SlateGranite,
                modifier = Modifier.width(130.dp)
            )

            Text(
                text = if (neighbors.isEmpty()) "• Out of direct range" else "➔ ${neighbors.joinToString(", ")}",
                fontSize = 12.sp,
                color = if (neighbors.isEmpty()) SlateGraniteMuted else AlpinePineDark,
                fontWeight = if (neighbors.isNotEmpty()) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}
