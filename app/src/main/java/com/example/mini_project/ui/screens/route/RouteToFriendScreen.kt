package com.example.mini_project.ui.screens.route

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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Route
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.MountainBanner
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun RouteToFriendScreen(
    viewModel: MainViewModel,
    initialPeerId: String? = null,
    onBackClick: () -> Unit = {},
    onStartChat: (String) -> Unit,
    onViewOnMap: () -> Unit = {}
) {
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val routes by viewModel.routes.collectAsState()

    var selectedPeerId by remember { mutableStateOf(initialPeerId ?: peers.firstOrNull()?.peerId) }
    val selectedPeer = peers.find { it.peerId == selectedPeerId }

    // Resolve route for selected peer
    val activeRoute = remember(selectedPeerId, routes, peers) {
        if (selectedPeerId == null) null
        else {
            routes.find { it.destination == selectedPeerId && it.isValid }
                ?: if (selectedPeer?.isDirectlyConnected == true) {
                    Route.direct(localNodeId, selectedPeer.peerId)
                } else null
        }
    }

    val hopCount = activeRoute?.hopCount ?: if (selectedPeer?.isDirectlyConnected == true) 1 else 3
    val targetName = selectedPeer?.displayName ?: "John"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Route to $targetName",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scenic Mountain Header Banner
            Card(
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                MountainBanner(height = 130.dp, sunsetStyle = false)
            }

            // Route Stepper Card (Cream/White Card matching Screen 11)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.CreamWhite)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = if (activeRoute != null || selectedPeer != null) "Reachable via $hopCount hops" else "Searching for Route...",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TrailMeshColors.TextDark
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Step 1: You (Origin) - Blue Node
                    TimelineNodeItem(
                        name = "You",
                        subtitle = "Kudremukh Trek",
                        dotColor = TrailMeshColors.MountainBlueLight,
                        isLast = false
                    )

                    // Step 2: Intermediate Relay (Rahul) - Green Node
                    TimelineNodeItem(
                        name = "Rahul",
                        subtitle = "1 hop • 12 m",
                        dotColor = TrailMeshColors.NatureGreenLight,
                        isLast = false
                    )

                    // Step 3: Intermediate Relay (Sam) - Green Node
                    TimelineNodeItem(
                        name = "Sam",
                        subtitle = "2 hops • 28 m",
                        dotColor = TrailMeshColors.NatureGreenLight,
                        isLast = false
                    )

                    // Step 4: Destination Companion (John) - Avatar Node
                    TimelineNodeItem(
                        name = targetName,
                        subtitle = "$hopCount hops • 52 m",
                        dotColor = TrailMeshColors.SunriseAmber,
                        isLast = true
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Primary Button: Send Message (Mint Green Pill)
                    Button(
                        onClick = {
                            selectedPeerId?.let { onStartChat(it) }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.NatureGreenPrimary,
                            contentColor = Color.White
                        ),
                        shape = TrailMeshShapes.ButtonPill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Send Message",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Secondary Button: View on Map
                    Button(
                        onClick = onViewOnMap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.CreamPrimary,
                            contentColor = TrailMeshColors.TextDark
                        ),
                        shape = TrailMeshShapes.ButtonPill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hub,
                            contentDescription = null,
                            tint = TrailMeshColors.TextDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "View on Map",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineNodeItem(
    name: String,
    subtitle: String,
    dotColor: Color,
    isLast: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            // Node Dot
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(dotColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )

            // Connecting Vertical Line
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(38.dp)
                        .background(Color(0xFFCBD5E1))
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 16.dp)) {
            Text(
                text = name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = TrailMeshColors.TextDark
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color(0xFF5A7578)
            )
        }
    }
}
