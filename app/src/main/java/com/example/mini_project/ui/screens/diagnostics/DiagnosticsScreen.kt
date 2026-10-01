package com.example.mini_project.ui.screens.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel

@Composable
fun DiagnosticsScreen(viewModel: MainViewModel) {
    val nodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val displayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val routes by viewModel.routes.collectAsState()
    val isAdvertising by viewModel.isAdvertising.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val activeConnections by viewModel.activeConnectionsCount.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "TrailMesh Node Diagnostics",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Radio & BLE Subsystem Info
        item {
            DiagCard(title = "BLE Subsystem State") {
                DiagRow("Local Node ID", nodeId)
                DiagRow("Display Name", displayName)
                DiagRow("Active Trek ID", activeTrekId ?: "NONE")
                DiagRow("BLE Advertising", if (isAdvertising) "ACTIVE (Tx: High)" else "INACTIVE")
                DiagRow("BLE Scanning", if (isScanning) "ACTIVE (Balanced/Low Latency)" else "INACTIVE")
                DiagRow("Active GATT Links", "$activeConnections concurrent")
                DiagRow("Protocol", "TrailMesh ALP v1.0")
            }
        }

        // Routing & Topology Summary
        item {
            DiagCard(title = "Mesh Routing Table") {
                DiagRow("Known Routes", "${routes.size}")
                DiagRow("Direct Links", "${peers.count { it.isDirectlyConnected }}")
                DiagRow("Total Discovered Nodes", "${peers.size}")
            }
        }

        // Packet Queue & Store-and-Forward
        item {
            DiagCard(title = "Message Store & Forward") {
                DiagRow("Total Packets", "${messages.size}")
                DiagRow("Queued (Waiting Hop)", "${messages.count { it.status.name == "QUEUED" }}")
                DiagRow("Delivered (End-to-End)", "${messages.count { it.status.name == "DELIVERED" }}")
                DiagRow("Forwarded (Relayed)", "${messages.count { it.status.name == "FORWARDED" }}")
                DiagRow("Failed / Dropped", "${messages.count { it.status.name == "FAILED" }}")
            }
        }

        // Recent Packets Log
        item {
            Text(
                text = "Recent Packet Inspect (${messages.takeLast(10).size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        items(messages.takeLast(10).reversed()) { msg ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "ID: ${msg.messageId.take(12)}... • Type: ${msg.type} • Priority: ${msg.priority}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "From: ${msg.senderId} → To: ${msg.destinationId} • TTL: ${msg.ttl}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Status: ${msg.status} • Hops: ${msg.hopCount}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
    }
}
