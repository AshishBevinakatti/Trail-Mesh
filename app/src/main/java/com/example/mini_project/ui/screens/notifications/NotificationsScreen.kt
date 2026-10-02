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
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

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
    onBackClick: () -> Unit = {}
) {
    var selectedCategory by remember { mutableStateOf("ALL") }

    val notifications = remember {
        listOf(
            TrailNotification(
                id = "1",
                title = "Emergency SOS Alert",
                message = "High priority distress beacon received from Neha.",
                timestamp = "8:10 AM",
                category = "SYSTEM",
                icon = Icons.Default.Warning,
                iconBg = TrailMeshColors.EmergencyRed.copy(alpha = 0.2f),
                iconTint = TrailMeshColors.EmergencyRed
            ),
            TrailNotification(
                id = "2",
                title = "Companion Joined Trek",
                message = "John entered group code and linked to mesh.",
                timestamp = "8:05 AM",
                category = "SYSTEM",
                icon = Icons.Default.GroupAdd,
                iconBg = TrailMeshColors.MintSoft,
                iconTint = TrailMeshColors.NatureGreenPrimary
            ),
            TrailNotification(
                id = "3",
                title = "Message Delivered",
                message = "E2E delivery confirmed to Sam via 2 hops.",
                timestamp = "7:58 AM",
                category = "MESSAGES",
                icon = Icons.Default.DoneAll,
                iconBg = TrailMeshColors.MintSoft,
                iconTint = TrailMeshColors.NatureGreenPrimary
            ),
            TrailNotification(
                id = "4",
                title = "New Hiker Nearby",
                message = "Rahul is within direct BLE range (~12m).",
                timestamp = "7:45 AM",
                category = "SYSTEM",
                icon = Icons.Default.NearMe,
                iconBg = TrailMeshColors.SunriseWarm.copy(alpha = 0.2f),
                iconTint = TrailMeshColors.SunriseAmber
            ),
            TrailNotification(
                id = "5",
                title = "Mesh Route Updated",
                message = "Alternative relay established via Rahul.",
                timestamp = "7:30 AM",
                category = "SYSTEM",
                icon = Icons.Default.Route,
                iconBg = TrailMeshColors.MountainBlue.copy(alpha = 0.2f),
                iconTint = TrailMeshColors.MountainBlueLight
            )
        )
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
