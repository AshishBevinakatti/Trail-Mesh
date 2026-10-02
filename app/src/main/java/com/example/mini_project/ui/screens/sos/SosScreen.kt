package com.example.mini_project.ui.screens.sos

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.R
import com.example.mini_project.domain.model.Message
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.PhotoBackground
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton

@Composable
fun SosScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {}
) {
    val activeSosList by viewModel.activeSosList.collectAsState()
    var customAlertText by remember { mutableStateOf("") }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf("Medical Injury: Need Assistance") }

    // Opening this screen means the user saw the alert: silence the alarm.
    LaunchedEffect(Unit) {
        viewModel.stopSosAlarm()
    }

    val presets = listOf(
        "Medical Injury: Need Assistance",
        "Lost / Off-Trail: Cannot find route",
        "Severe Weather: Need urgent shelter",
        "Equipment Failure / Immobilized"
    )

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Text(
                    text = "Broadcast Emergency SOS?",
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.EmergencyRed
                )
            },
            text = {
                Text(
                    text = "This will transmit a high-priority distress flare to all reachable trek members and intermediate relays. Normal traffic will be preempted.",
                    fontSize = 13.sp,
                    color = TrailMeshColors.TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val alert = if (customAlertText.isNotBlank()) customAlertText else selectedPreset
                        viewModel.triggerSos(alert)
                        showConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.EmergencyRed)
                ) {
                    Text("BROADCAST SOS")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = TrailMeshColors.TextSecondary)
                }
            }
        )
    }

    PhotoBackground(
        imageRes = R.drawable.bg_sos,
        topScrim = Color.Black.copy(alpha = 0.25f),
        bottomScrim = Color.Black.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
        // Transparent overlay header (back arrow only, over the photo)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Whole page scrolls: on small screens the beacon + cards + alert
        // list overflow, and the inner alert list can't nest a LazyColumn.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Glowing Red Beacon Canvas (Screen 10 design)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Outer glowing gradient
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                TrailMeshColors.EmergencyRed.copy(alpha = 0.45f),
                                TrailMeshColors.EmergencyRed.copy(alpha = 0.15f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.width * 0.40f
                        ),
                        radius = size.width * 0.40f,
                        center = center
                    )

                    // Concentric transmission arcs
                    for (i in 1..3) {
                        drawCircle(
                            color = TrailMeshColors.EmergencyRed.copy(alpha = 0.35f / i),
                            radius = 48.dp.toPx() + (i * 22.dp.toPx()),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                // Center Beacon Circle
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(TrailMeshColors.EmergencyRed, CircleShape)
                        .border(3.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Distress Beacon",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            // Headline & Description (Screen 10 design)
            Text(
                text = "Emergency SOS",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Text(
                text = "Send a high-priority distress\nflare to all trek members.",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            // Giant Send SOS Button (Screen 10 design)
            Button(
                onClick = { showConfirmDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrailMeshColors.EmergencyRed,
                    contentColor = Color.White
                ),
                shape = TrailMeshShapes.ButtonPill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Send SOS",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Last-pulse reach feedback: broadcast has no ACKs by design, so show
            // how many hikers the pulse was actually fanned out to.
            val lastReach by viewModel.lastBroadcastReach.collectAsState()
            if (lastReach >= 0) {
                Text(
                    text = if (lastReach > 0) "Last SOS pulse fanned out to $lastReach hiker(s). Repeats every 20s until cancelled."
                    else "Last SOS pulse reached nobody — no hikers in range.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (lastReach > 0) Color.White.copy(alpha = 0.9f) else TrailMeshColors.EmergencyRedBright,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Location Card (Screen 10 design)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.45f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(TrailMeshColors.MintSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = "Your Location (Approx.)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Sharing with group members",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                        Text(
                            text = "13.5321° N, 75.1023° E",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TrailMeshColors.MintLight
                        )
                    }
                }
            }

            // Add Details (Optional) Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDetailsSheet = !showDetailsSheet },
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.45f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Add Details (Optional)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }

                    if (showDetailsSheet) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = customAlertText,
                            onValueChange = { customAlertText = it },
                            placeholder = { Text("e.g. Sprained ankle near stream", color = TrailMeshColors.TextMuted) },
                            singleLine = false,
                            maxLines = 2,
                            shape = TrailMeshShapes.CardSmall,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TrailMeshColors.EmergencyRed,
                                unfocusedBorderColor = TrailMeshColors.BorderSubtle,
                                focusedTextColor = TrailMeshColors.TextPrimary,
                                unfocusedTextColor = TrailMeshColors.TextPrimary,
                                focusedContainerColor = TrailMeshColors.SurfaceCard,
                                unfocusedContainerColor = TrailMeshColors.SurfaceCard
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Active SOS List (if any) — plain Column since the page scrolls
            if (activeSosList.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeSosList.forEach { sosMsg ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = TrailMeshShapes.CardMedium,
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.EmergencyBg),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.EmergencyRed)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "SOS FROM: ${sosMsg.senderName.ifBlank { sosMsg.senderId }}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = TrailMeshColors.EmergencyRedBright
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = sosMsg.payload,
                                    fontSize = 13.sp,
                                    color = TrailMeshColors.TextPrimary
                                )
                                // Incoming SOS: answer it or silence the alarm right here.
                                if (!sosMsg.isOutgoing) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                viewModel.sendTextMessage(
                                                    sosMsg.senderId,
                                                    "I'm coming to help — stay where you are!"
                                                )
                                                viewModel.stopSosAlarm()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TrailMeshColors.NatureGreenPrimary
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("I'm coming", fontSize = 13.sp)
                                        }
                                        TextButton(
                                            onClick = { viewModel.stopSosAlarm() }
                                        ) {
                                            Text("Mute", color = TrailMeshColors.TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
