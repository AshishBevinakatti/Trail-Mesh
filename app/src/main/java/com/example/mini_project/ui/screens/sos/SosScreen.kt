package com.example.mini_project.ui.screens.sos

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
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.mini_project.ui.theme.FlareRed
import com.example.mini_project.ui.theme.FlareRedDark
import com.example.mini_project.ui.theme.FlareRedSoft
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber

@Composable
fun SosScreen(viewModel: MainViewModel) {
    val activeSosList by viewModel.activeSosList.collectAsState()
    var selectedPreset by remember { mutableStateOf("🚨 Medical Injury: Hiker Needs Assistance") }
    var customAlertText by remember { mutableStateOf("") }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val presets = listOf(
        "🚨 Medical Injury: Hiker Needs Assistance",
        "🧭 Lost / Off-Trail: Cannot find route",
        "❄️ Severe Weather: Urgent shelter needed",
        "🧗 Gear Failure / Hiker Immobilized"
    )

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Text(
                    text = "Broadcast Emergency SOS?",
                    fontWeight = FontWeight.Bold,
                    color = FlareRed
                )
            },
            text = {
                Text(
                    text = "This will transmit a high-priority distress beacon across all nearby phones and multi-hop relays in your mesh. It overrides normal data traffic.",
                    fontSize = 13.sp,
                    color = SlateGranite
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val alert = if (customAlertText.isNotBlank()) customAlertText else selectedPreset
                        viewModel.triggerSos(alert)
                        showConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FlareRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("BROADCAST SOS FLARE", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = SlateGraniteMuted)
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
        // Red Emergency Beacon Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = FlareRedSoft)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(FlareRed, shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Emergency,
                        contentDescription = "Distress",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "EMERGENCY TRAIL FLARE",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = FlareRedDark
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = "Dispatches maximum-priority distress beacons over offline BLE mesh to all reachable companion nodes.",
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    color = FlareRedDark.copy(alpha = 0.85f),
                    lineHeight = 16.sp
                )
            }
        }

        // Preset Distress Options
        Text(
            text = "Select Emergency Scenario",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = SlateGranite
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
                        }
                        .then(
                            if (isSelected) Modifier.border(1.5.dp, FlareRed, RoundedCornerShape(12.dp))
                            else Modifier.border(1.dp, MountainBorder, RoundedCornerShape(12.dp))
                        ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) FlareRedSoft else MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) FlareRedDark else SlateGranite
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = customAlertText,
            onValueChange = { customAlertText = it },
            label = { Text("Or Type Specific Trail Emergency Details") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FlareRed,
                unfocusedBorderColor = MountainBorder
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            maxLines = 2
        )

        Button(
            onClick = { showConfirmDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FlareRed),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("BROADCAST HIGH PRIORITY SOS", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        if (activeSosList.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Active Distress Beacons on Trail (${activeSosList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = FlareRedDark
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
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FlareRed.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = FlareRedSoft)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(FlareRed, shape = CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "FROM: ${message.senderName.ifBlank { message.senderId }}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = FlareRedDark
                    )
                }
                MessageStatusBadge(status = message.status)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message.payload,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = SlateGranite
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Hops: ${message.hopCount} • Priority: HIGH (SOS)",
                fontSize = 11.sp,
                color = FlareRedDark.copy(alpha = 0.8f)
            )
        }
    }
}
