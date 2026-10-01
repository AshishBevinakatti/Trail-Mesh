package com.example.mini_project.ui.screens.topology

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Hub,
                    contentDescription = "Topology Graph",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dynamic Mesh Topology",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "${allNodeIds.size} Vertices • Adjacency Graph Updates Live",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Visual Graph Canvas
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val nodeCount = allNodeIds.size
                val nodePositions = remember(allNodeIds) {
                    val map = mutableMapOf<String, Offset>()
                    if (nodeCount == 1) {
                        map[localNodeId] = Offset(0.5f, 0.5f)
                    } else {
                        // Place local node in center, others in a ring
                        map[localNodeId] = Offset(0.5f, 0.5f)
                        val otherNodes = allNodeIds.filter { it != localNodeId }
                        otherNodes.forEachIndexed { index, id ->
                            val angle = (2 * Math.PI * index / otherNodes.size) - (Math.PI / 2)
                            val x = 0.5f + 0.35f * cos(angle).toFloat()
                            val y = 0.5f + 0.35f * sin(angle).toFloat()
                            map[id] = Offset(x, y)
                        }
                    }
                    map
                }

                Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    val w = size.width
                    val h = size.height

                    // Draw Edges from Adjacency List or direct connected peers
                    peers.filter { it.isDirectlyConnected }.forEach { peer ->
                        val p1 = nodePositions[localNodeId]
                        val p2 = nodePositions[peer.peerId]
                        if (p1 != null && p2 != null) {
                            drawLine(
                                color = Color(0xFF4CAF50),
                                start = Offset(p1.x * w, p1.y * h),
                                end = Offset(p2.x * w, p2.y * h),
                                strokeWidth = 4f
                            )
                        }
                    }

                    // Draw secondary edges from adjacency list
                    adjacencyList.forEach { (src, targets) ->
                        val p1 = nodePositions[src]
                        targets.forEach { target ->
                            val p2 = nodePositions[target]
                            if (p1 != null && p2 != null && src != localNodeId && target != localNodeId) {
                                drawLine(
                                    color = Color(0xFF64B5F6),
                                    start = Offset(p1.x * w, p1.y * h),
                                    end = Offset(p2.x * w, p2.y * h),
                                    strokeWidth = 3f
                                )
                            }
                        }
                    }

                    // Draw Node Circles
                    allNodeIds.forEach { id ->
                        val pos = nodePositions[id]
                        if (pos != null) {
                            val isLocal = id == localNodeId
                            val center = Offset(pos.x * w, pos.y * h)
                            drawCircle(
                                color = if (isLocal) Color(0xFF1E88E5) else Color(0xFF43A047),
                                radius = if (isLocal) 24f else 18f,
                                center = center
                            )
                            drawCircle(
                                color = Color.White,
                                radius = if (isLocal) 24f else 18f,
                                center = center,
                                style = Stroke(width = 2f)
                            )
                        }
                    }
                }

                // Legend at bottom corner
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.5f), shape = RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Blue: You", color = Color(0xFF90CAF9), fontSize = 10.sp)
                    Text("Green: Mesh Link", color = Color(0xFFA5D6A7), fontSize = 10.sp)
                }
            }
        }

        // Adjacency List View
        Text(
            text = "Adjacency Table (Ad-Hoc Graph)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Local node's direct neighbors
            item {
                AdjacencyRow(
                    nodeId = "$localNodeId (You)",
                    neighbors = peers.filter { it.isDirectlyConnected }.map { it.displayName }
                )
            }

            // Other nodes in the mesh
            items(peers) { peer ->
                val directNeighbors = adjacencyList[peer.peerId]?.toList() ?: emptyList()
                val displayNeighbors = if (peer.isDirectlyConnected) {
                    listOf("You ($localDisplayName)") + directNeighbors
                } else {
                    directNeighbors
                }
                AdjacencyRow(
                    nodeId = peer.displayName,
                    neighbors = displayNeighbors
                )
            }
        }
    }
}

@Composable
private fun AdjacencyRow(nodeId: String, neighbors: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = nodeId,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.width(130.dp)
            )

            Text(
                text = if (neighbors.isEmpty()) "[No direct neighbors]" else "→ [${neighbors.joinToString(", ")}]",
                fontSize = 12.sp,
                color = if (neighbors.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF2E7D32)
            )
        }
    }
}
