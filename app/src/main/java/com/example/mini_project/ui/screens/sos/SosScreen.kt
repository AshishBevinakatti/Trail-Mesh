package com.example.mini_project.ui.screens.sos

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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Message
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.MessageStatusBadge

@Composable
fun SosScreen(viewModel: MainViewModel) {
    val activeSosList by viewModel.activeSosList.collectAsState()
    var selectedPreset by remember { mutableStateOf("Medical Injury: Need Assistance") }
    var customAlertText by remember { mutableStateOf("") }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val presets = listOf(
        "Medical Injury: Need Assistance",
        "Lost / Off-Trail: Cannot find route",
        "Severe Weather / Cold: Need urgent shelter",
        "Equipment Failure / Immobilized"
    )

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Broadcast Emergency SOS?") },
            text = {
                Text("This will send a HIGH-PRIORITY distress beacon over the BLE mesh. It preempts all normal traffic and alerts all reachable trek nodes.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val alert = if (customAlertText.isNotBlank()) customAlertText else selectedPreset
                        viewModel.triggerSos(alert)
                        showConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("BROADCAST SOS")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Red SOS Beacon Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color(0xFFD32F2F), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Distress",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "EMERGENCY DISTRESS BEACON",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color(0xFFC62828)
                )

                Text(
                    text = "Dispatches packet with PRIORITY: HIGH across all hops. Stored & forwarded automatically if relays are moving.",
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    color = Color(0xFFB71C1C)
                )
            }
        }

        // Preset Distress Options
        Text(
            text = "Select Distress Scenario",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEach { preset ->
                val isSelected = selectedPreset == preset && customAlertText.isBlank()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedPreset = preset
                            customAlertText = ""
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) Color(0xFFFFCDD2) else MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) Color(0xFFB71C1C) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = customAlertText,
            onValueChange = { customAlertText = it },
            label = { Text("Or Type Custom Emergency Details") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            maxLines = 2
        )

        Button(
            onClick = { showConfirmDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("TRIGGER HIGH PRIORITY SOS", fontWeight = FontWeight.Bold)
        }

        if (activeSosList.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Active Distress Beacons (${activeSosList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(activeSosList) { sosMsg ->
                    SosMessageCard(message = sosMsg)
                }
            }
        }
    }
}

@Composable
private fun SosMessageCard(message: Message) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FROM: ${message.senderName.ifBlank { message.senderId }}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFFE65100)
                )
                MessageStatusBadge(status = message.status)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message.payload,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "TTL: ${message.ttl} • Priority: HIGH • Hop Count: ${message.hopCount}",
                fontSize = 10.sp,
                color = Color(0xFFEF6C00)
            )
        }
    }
}
