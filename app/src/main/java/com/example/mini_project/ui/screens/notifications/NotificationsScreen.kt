package com.example.mini_project.ui.screens.notifications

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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TrailNotification(
    val id: String,
    val title: String,
    val message: String,
    val timestamp: String,
    val category: String, // "MESSAGES" or "SYSTEM"
    val icon: ImageVector,
    val iconBg: Color,
    val iconTint: Color
)

@Composable
fun NotificationsScreen(
    viewModel: MainViewModel? = null,
    onBackClick: () -> Unit = {}
) {
    var selectedCategory by remember { mutableStateOf("ALL") }
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    val messages = viewModel?.messages?.collectAsState()?.value ?: emptyList()
    val peers = viewModel?.peers?.collectAsState()?.value ?: emptyList()

    val notifications = remember(messages, peers) {
        val list = mutableListOf<TrailNotification>()

        // 1. SOS Alerts
        messages.filter { it.isSos }.forEach { sosMsg ->
            val senderLabel = if (sosMsg.senderName.isNotBlank()) sosMsg.senderName else "Companion (${sosMsg.senderId.take(4)})"
            list.add(
                TrailNotification(
                    id = "sos_${sosMsg.messageId}",
                    title = "Emergency SOS Alert",
                    message = "Distress flare received from $senderLabel: ${sosMsg.payload.take(40)}",
                    timestamp = timeFormat.format(Date(sosMsg.createdAt)),
                    category = "SYSTEM",
                    icon = Icons.Default.Warning,
                    iconBg = TrailMeshColors.EmergencyRed.copy(alpha = 0.2f),
                    iconTint = TrailMeshColors.EmergencyRed
                )
            )
        }

        // 2. Peer discovery alerts
        peers.forEach { peer ->
            list.add(
                TrailNotification(
                    id = "peer_${peer.peerId}",
                    title = "Nearby Companion in Range",
                    message = "${peer.displayName} is in BLE range (${peer.proximity.name.lowercase().replaceFirstChar { it.uppercase() }}).",
                    timestamp = timeFormat.format(Date(peer.lastSeen)),
                    category = "SYSTEM",
                    icon = Icons.Default.NearMe,
                    iconBg = TrailMeshColors.SunriseWarm.copy(alpha = 0.2f),
                    iconTint = TrailMeshColors.SunriseAmber
                )
            )
        }

        // 3. Regular chat messages
        messages.filter { !it.isSos }.takeLast(10).reversed().forEach { msg ->
            val isOut = msg.isOutgoing
            list.add(
                TrailNotification(
                    id = "msg_${msg.messageId}",
                    title = if (isOut) "Message Sent" else "Message Received",
                    message = if (isOut) "Outbound: ${msg.payload.take(40)}" else "Inbound: ${msg.payload.take(40)}",
                    timestamp = timeFormat.format(Date(msg.createdAt)),
                    category = "MESSAGES",
                    icon = if (isOut) Icons.Default.DoneAll else Icons.AutoMirrored.Filled.Chat,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary
                )
            )
        }

        list
    }

    val filteredList = when (selectedCategory) {
        "MESSAGES" -> notifications.filter { it.category == "MESSAGES" }
        "SYSTEM" -> notifications.filter { it.category == "SYSTEM" }
        else -> notifications
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Notifications",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Filter Pills (All, Messages, System)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TrailMeshColors.SurfaceDark, shape = RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                listOf("ALL" to "All", "MESSAGES" to "Messages", "SYSTEM" to "System").forEach { (key, label) ->
                    val isSelected = selectedCategory == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedCategory = key }
                            .background(
                                if (isSelected) TrailMeshColors.MintSoft else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
                        )
                    }
                }
            }

            if (filteredList.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TrailMeshShapes.CardMedium,
                    colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsNone,
                            contentDescription = null,
                            tint = TrailMeshColors.TextMuted,
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Notifications",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = TrailMeshColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "SOS flares, incoming mesh messages, and companion discovery alerts will appear here in real time.",
                            fontSize = 12.sp,
                            color = TrailMeshColors.TextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                // Notification Cards
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filteredList) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = TrailMeshShapes.CardMedium,
                        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard),
                        border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(item.iconBg, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = item.iconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                    Text(
                                        text = item.timestamp,
                                        fontSize = 11.sp,
                                        color = TrailMeshColors.TextMuted
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.message,
                                    fontSize = 12.sp,
                                    color = TrailMeshColors.TextSecondary,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
}
