package com.example.mini_project.ui.screens.diagnostics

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessageDetailsScreen(
    viewModel: MainViewModel,
    messageId: String = "",
    onBackClick: () -> Unit = {}
) {
    val messages by viewModel.messages.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val message = messages.find { it.messageId == messageId } ?: messages.lastOrNull()
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Message Details",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // White Diagnostics Timeline Card (Screen 12 design)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.CreamWhite)
            ) {
                if (message == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Message Selected",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = TrailMeshColors.TextDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "No message history found in local mesh database.",
                            fontSize = 12.sp,
                            color = Color(0xFF5A7578),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    val displayStatus = message.displayStatus
                    val targetPeer = peers.find { it.peerId == message.destinationId }
                    val destinationLabel = if (message.isBroadcast) "To: All Companions (Broadcast)" else "To: ${targetPeer?.displayName ?: message.destinationId.take(8)}"
                    val messageTitle = when (message.type) {
                        MessageType.SOS -> "Emergency Distress Flare"
                        MessageType.IMAGE_START, MessageType.IMAGE_CHUNK, MessageType.IMAGE_END -> "Image Attachment"
                        else -> if (message.payload.length > 25) "${message.payload.take(25)}..." else message.payload.ifBlank { "Text Message" }
                    }
                    val formattedTime = timeFormat.format(Date(message.createdAt))

                    Column(modifier = Modifier.padding(20.dp)) {
                        // Header with status circle
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(
                                        if (displayStatus == MessageStatus.DELIVERED) TrailMeshColors.MintSoft
                                        else if (message.status == MessageStatus.FAILED) Color(0xFFFDE8E8)
                                        else TrailMeshColors.SunriseWarm.copy(alpha = 0.2f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (displayStatus == MessageStatus.DELIVERED) Icons.Default.Check
                                    else if (message.status == MessageStatus.FAILED) Icons.Default.Warning
                                    else Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = if (displayStatus == MessageStatus.DELIVERED) TrailMeshColors.NatureGreenPrimary
                                    else if (message.status == MessageStatus.FAILED) TrailMeshColors.EmergencyRed
                                    else TrailMeshColors.SunriseAmber,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column {
                                Text(
                                    text = messageTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = TrailMeshColors.TextDark
                                )
                                Text(
                                    text = destinationLabel,
                                    fontSize = 12.sp,
                                    color = Color(0xFF5A7578)
                                )
                                Text(
                                    text = "ID: ${message.messageId.take(12)}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF708887)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Step 1: Queued
                        DiagnosticStepItem(
                            title = "Created & Queued",
                            timestamp = formattedTime,
                            subtitle = "Packet buffered in local mesh outbound queue",
                            subtitleColor = TrailMeshColors.NatureGreenPrimary,
                            dotColor = TrailMeshColors.NatureGreenLight,
                            isLast = false
                        )

                        // Step 2: Radio Dispatch
                        DiagnosticStepItem(
                            title = "BLE Radio Dispatch",
                            timestamp = formattedTime,
                            subtitle = when {
                                message.isBroadcast && message.isOutgoing -> "Group fan-out does not confirm individual receipt"
                                message.status != MessageStatus.QUEUED -> "Transmitted over BLE GATT/L2CAP link"
                                else -> "Awaiting next transmission window"
                            },
                            subtitleColor = if (message.status != MessageStatus.QUEUED) TrailMeshColors.NatureGreenPrimary else TrailMeshColors.SunriseWarm,
                            dotColor = if (message.status != MessageStatus.QUEUED) TrailMeshColors.MountainBlueLight else TrailMeshColors.SunriseWarm,
                            isLast = false
                        )

                        // Step 3: Mesh Routing & Hops
                        if (message.hopCount > 0) {
                            DiagnosticStepItem(
                                title = "Mesh Relays",
                                timestamp = formattedTime,
                                subtitle = "Forwarded through ${message.hopCount} mesh relay hop(s)",
                                subtitleColor = TrailMeshColors.NatureGreenPrimary,
                                dotColor = TrailMeshColors.NatureGreenLight,
                                isLast = false
                            )
                        } else if (!message.isBroadcast) {
                            DiagnosticStepItem(
                                title = "Direct Transmission",
                                timestamp = formattedTime,
                                subtitle = "Single hop direct transmission to destination",
                                subtitleColor = TrailMeshColors.NatureGreenPrimary,
                                dotColor = TrailMeshColors.MountainBlueLight,
                                isLast = false
                            )
                        }

                        // Step 4: Final Status
                        when (displayStatus) {
                            MessageStatus.BROADCAST_UNCONFIRMED -> {
                                DiagnosticStepItem(
                                    title = "Group delivery unconfirmed",
                                    timestamp = formattedTime,
                                    subtitle = "There is no end-to-end confirmation for a broadcast",
                                    subtitleColor = TrailMeshColors.SunriseWarm,
                                    dotColor = TrailMeshColors.SunriseWarm,
                                    isLast = true
                                )
                            }
                            MessageStatus.DELIVERED -> {
                                DiagnosticStepItem(
                                    title = "Delivered",
                                    timestamp = formattedTime,
                                    subtitle = "End-to-End Delivery Confirmed by Destination",
                                    subtitleColor = TrailMeshColors.NatureGreenPrimary,
                                    dotColor = TrailMeshColors.NatureGreenPrimary,
                                    isLast = true
                                )
                            }
                            MessageStatus.FAILED -> {
                                DiagnosticStepItem(
                                    title = "Delivery Failed",
                                    timestamp = formattedTime,
                                    subtitle = if (message.isGroupText) "No successful group radio send"
                                        else "Max retries (${Message.MAX_RETRIES}) reached without ACK",
                                    subtitleColor = TrailMeshColors.EmergencyRed,
                                    dotColor = TrailMeshColors.EmergencyRed,
                                    isLast = true
                                )
                            }
                            MessageStatus.RETRYING -> {
                                DiagnosticStepItem(
                                    title = "Retrying Transmission",
                                    timestamp = formattedTime,
                                    subtitle = "Retry attempt ${message.retryCount} of ${Message.MAX_RETRIES}",
                                    subtitleColor = TrailMeshColors.SunriseWarm,
                                    dotColor = TrailMeshColors.SunriseWarm,
                                    isLast = true
                                )
                            }
                            else -> {
                                DiagnosticStepItem(
                                    title = "In Transit",
                                    timestamp = formattedTime,
                                    subtitle = "Propagating through mesh network...",
                                    subtitleColor = TrailMeshColors.SunriseWarm,
                                    dotColor = TrailMeshColors.SunriseWarm,
                                    isLast = true
                                )
                            }
                        }

                        if (message.status == MessageStatus.FAILED) {
                            Spacer(modifier = Modifier.height(18.dp))

                            Button(
                                onClick = {
                                    if (message.isGroupText) {
                                        viewModel.resendMessage(message.messageId)
                                    } else {
                                        viewModel.sendTextMessage(
                                            message.destinationId,
                                            message.payload,
                                            message.trekId
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TrailMeshColors.CreamPrimary,
                                    contentColor = TrailMeshColors.TextDark
                                ),
                                shape = TrailMeshShapes.ButtonPill,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = TrailMeshColors.TextDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Retry Delivery",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticStepItem(
    title: String,
    timestamp: String,
    subtitle: String,
    subtitleColor: Color,
    dotColor: Color,
    isLast: Boolean
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .background(dotColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )

            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(42.dp)
                        .background(Color(0xFFCBD5E1))
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = TrailMeshColors.TextDark
                )
                Text(
                    text = timestamp,
                    fontSize = 11.sp,
                    color = Color(0xFF708887)
                )
            }
            Text(
                text = subtitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = subtitleColor
            )
        }
    }
}
