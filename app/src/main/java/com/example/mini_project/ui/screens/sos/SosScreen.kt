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
import androidx.compose.material.icons.filled.Route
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
import com.example.mini_project.domain.model.SosAckType
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.PhotoBackground
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton

@Composable
fun SosScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onViewRoute: (String) -> Unit = {}
) {
    val currentTime by androidx.compose.runtime.produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            value = System.currentTimeMillis()
        }
    }
    val sosIncidents by viewModel.sosIncidents.collectAsState()
    val sosAcks by viewModel.sosAcks.collectAsState()
    val localSosActive by viewModel.isLocalSosActive.collectAsState()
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

            // Giant Send/Cancel SOS Button (Screen 10 design)
            Button(
                onClick = {
                    if (localSosActive) {
                        viewModel.cancelSos()
                    } else {
                        showConfirmDialog = true
                    }
                },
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
                    text = if (localSosActive) "Cancel SOS" else "Send SOS",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (localSosActive) {
                Text(
                    text = "SOS is active. Beacons repeat every 20s. Escalation to the general emergency channel starts if nobody explicitly acknowledges in time.",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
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

            // Location Card: this build has no location permission by design,
            // so never display invented coordinates.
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
                            text = "Location not shared",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "This offline build does not request GPS. Describe your position in the SOS details.",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.7f)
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

            // Active SOS incidents — plain Column since the page scrolls.
            val openIncidents = sosIncidents.filter { it.isOpen }
            if (openIncidents.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    openIncidents.forEach { incident ->
                        val acks = sosAcks[incident.sosId].orEmpty()
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = TrailMeshShapes.CardMedium,
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.EmergencyBg),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.EmergencyRed)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (incident.origin) {
                                        "YOUR ACTIVE SOS"
                                    } else {
                                        "SOS FROM: ${incident.senderName.ifBlank { incident.senderId }}"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = TrailMeshColors.EmergencyRedBright
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = incident.message,
                                    fontSize = 13.sp,
                                    color = TrailMeshColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = buildString {
                                        append(incident.trekId)
                                        append(" • ")
                                        append(incident.status.name)
                                        if (incident.escalationBroadcastAt != null) {
                                            append(" • escalated to general channel")
                                        }
                                    },
                                    fontSize = 11.sp,
                                    color = TrailMeshColors.TextSecondary
                                )

                                if (incident.latitude != null && incident.longitude != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "📍 Location: %.4f, %.4f".format(incident.latitude, incident.longitude),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                }

                                if (incident.status == com.example.mini_project.domain.model.SosStatus.ACTIVE) {
                                    val remainingSec = ((incident.escalationDeadline - currentTime) / 1000).coerceAtLeast(0)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (remainingSec > 0)
                                            "⏱️ Escalation countdown: ${remainingSec / 60}:${"%02d".format(remainingSec % 60)}"
                                        else
                                            "⏱️ Escalation deadline reached (auto-broadcasting to nearby users)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (remainingSec < 30) TrailMeshColors.EmergencyRed else TrailMeshColors.SunriseAmber
                                    )
                                    if (acks.isEmpty()) {
                                        Text(
                                            text = "Emergency automatically escalates to nearby non-members if no trek companion acknowledges before deadline.",
                                            fontSize = 11.sp,
                                            color = TrailMeshColors.TextSecondary
                                        )
                                    }
                                } else if (incident.status == com.example.mini_project.domain.model.SosStatus.ESCALATED) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "⚠️ ESCALATED TO ALL NEARBY TRAILMESH USERS",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrailMeshColors.EmergencyRed
                                    )
                                }

                                if (acks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Acknowledged by " + acks.joinToString { ack ->
                                            val who = ack.responderName.ifBlank { ack.responderId }
                                            "$who (${ack.type.name.lowercase().replace('_', ' ')})"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrailMeshColors.NatureGreenPrimary
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                if (!incident.origin) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    viewModel.acknowledgeSos(
                                                        incident.sosId,
                                                        SosAckType.COMING,
                                                        "I'm coming to help — stay where you are!"
                                                    )
                                                    viewModel.stopSosAlarm()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = TrailMeshColors.NatureGreenPrimary
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("I'm coming", fontSize = 12.sp)
                                            }
                                            Button(
                                                onClick = {
                                                    viewModel.acknowledgeSos(
                                                        incident.sosId,
                                                        SosAckType.WITH_PERSON,
                                                        "I am physically with the person in distress."
                                                    )
                                                    viewModel.stopSosAlarm()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = TrailMeshColors.MountainBlue
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("With person", fontSize = 12.sp)
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    viewModel.acknowledgeSos(
                                                        incident.sosId,
                                                        SosAckType.SERVICES_CONTACTED,
                                                        "Emergency search & rescue services have been contacted."
                                                    )
                                                    viewModel.stopSosAlarm()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF6B46C1)
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Services notified", fontSize = 11.sp)
                                            }
                                            TextButton(
                                                onClick = {
                                                    viewModel.acknowledgeSos(
                                                        incident.sosId,
                                                        SosAckType.ACKNOWLEDGED,
                                                        "SOS seen. Help is being coordinated."
                                                    )
                                                    viewModel.stopSosAlarm()
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Acknowledge", color = TrailMeshColors.TextPrimary, fontSize = 12.sp)
                                            }
                                        }

                                        Button(
                                            onClick = { onViewRoute(incident.senderId) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.White,
                                                contentColor = TrailMeshColors.TextDark
                                            ),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Route,
                                                contentDescription = null,
                                                tint = TrailMeshColors.NatureGreenPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Route to Trekker", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.resolveSos(incident.sosId) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TrailMeshColors.NatureGreenPrimary
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Mark resolved", fontSize = 13.sp)
                                        }
                                        TextButton(
                                            onClick = { viewModel.cancelSos() }
                                        ) {
                                            Text("Cancel SOS", color = TrailMeshColors.EmergencyRedBright)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            TextButton(onClick = { viewModel.stopSosAlarm() }) {
                Text("Mute alarm", color = Color.White.copy(alpha = 0.8f))
            }
            }
        }
    }
}
