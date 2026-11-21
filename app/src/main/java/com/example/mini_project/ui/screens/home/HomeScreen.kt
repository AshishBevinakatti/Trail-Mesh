package com.example.mini_project.ui.screens.home

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.R
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.MainTrekHeroCard
import com.example.mini_project.ui.components.PhotoBackground
import com.example.mini_project.ui.components.QuickActionGridCard
import com.example.mini_project.ui.components.StatusMetricPill
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onCreateTrek: () -> Unit,
    onJoinTrek: () -> Unit,
    onViewPeers: () -> Unit,
    onViewTopology: () -> Unit,
    onTriggerSos: () -> Unit,
    onOpenTrekDashboard: () -> Unit,
    onOpenChats: () -> Unit,
    onOpenMyTreks: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsState()
    val conversations by viewModel.generalConversations.collectAsState()
    val batteryLevel by viewModel.batteryOptimizer.batteryLevel.collectAsState()
    val powerMode by viewModel.batteryOptimizer.powerMode.collectAsState()
    val effectiveTrekId = activeTrekId ?: com.example.mini_project.domain.model.Message.GENERAL_TREK_ID
    val isEncrypted = viewModel.cryptoForTrek(effectiveTrekId).isEncryptionEnabled
    val unreadCount = conversations.sumOf { it.unreadCount }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    val trekNameDisplay = activeTrekName ?: "No Active Trek"
    val isGroupActive = activeTrekId != null
    val trekMembers = if (isGroupActive) peers.filter { it.trekId == activeTrekId && !viewModel.peerManager.isSelfNode(it.peerId) } else emptyList()
    val memberCount = if (isGroupActive) trekMembers.size + 1 else 1

    PhotoBackground(
        imageRes = R.drawable.bg_home,
        topScrim = Color.Black.copy(alpha = 0.30f),
        bottomScrim = Color.Black.copy(alpha = 0.10f)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // 1. Top Greeting Header Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onOpenProfile() }
                ) {
                    // Profile Avatar Circle
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(Color.White.copy(alpha = 0.92f), CircleShape)
                            .border(1.5.dp, TrailMeshColors.MintSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = localDisplayName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = TrailMeshColors.NatureGreenPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = "Good Morning,",
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "$localDisplayName!",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color.White.copy(alpha = 0.92f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = TrailMeshColors.TextDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Main Trek Hero Card (Mountain landscape banner + White overlay)
        item {
            MainTrekHeroCard(
                trekName = trekNameDisplay,
                memberCount = memberCount,
                statusText = if (isGroupActive) "Active Trek" else "Solo Trekker",
                onClick = onOpenTrekDashboard
            )
        }

        // 3. Status Metric Pills Row (Bluetooth ON + 3 Nearby)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left: Bluetooth Status Pill
                StatusMetricPill(
                    label = "Bluetooth",
                    value = if (isBluetoothEnabled) "ON" else "OFF",
                    icon = if (isBluetoothEnabled) Icons.Default.Bluetooth else Icons.Default.BluetoothDisabled,
                    iconBgColor = if (isBluetoothEnabled) TrailMeshColors.MintSoft else TrailMeshColors.EmergencyBg,
                    iconTint = if (isBluetoothEnabled) TrailMeshColors.NatureGreenPrimary else TrailMeshColors.EmergencyRed,
                    onClick = {
                        if (!isBluetoothEnabled) {
                            try {
                                enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            } catch (e: Exception) {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                // Right: Nearby Peers Pill
                StatusMetricPill(
                    label = "Nearby",
                    value = "${peers.size} in range",
                    icon = Icons.Default.Radar,
                    iconBgColor = TrailMeshColors.SunriseWarm.copy(alpha = 0.2f),
                    iconTint = TrailMeshColors.SunriseAmber,
                    onClick = onViewPeers,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. 2x2 Quick Action Grid (Chat, Trek Map, Hikers, SOS Flare)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Row 1: Chat + Trek Map
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionGridCard(
                        title = "Chat",
                        subtitle = when {
                            unreadCount > 0 -> "$unreadCount unread"
                            conversations.isNotEmpty() ->
                                "${conversations.size} conversation${if (conversations.size == 1) "" else "s"}"
                            else -> "No messages yet"
                        },
                        icon = Icons.AutoMirrored.Filled.Chat,
                        iconBgColor = TrailMeshColors.MountainBlue.copy(alpha = 0.15f),
                        iconTint = TrailMeshColors.MountainBlue,
                        badgeCount = unreadCount.takeIf { it > 0 },
                        onClick = onOpenChats,
                        modifier = Modifier.weight(1f)
                    )

                    QuickActionGridCard(
                        title = "Trek Map",
                        subtitle = "Live Topology",
                        icon = Icons.Default.Hub,
                        iconBgColor = TrailMeshColors.MintSoft,
                        iconTint = TrailMeshColors.NatureGreenPrimary,
                        onClick = onViewTopology,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 2: Hikers + SOS Flare
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionGridCard(
                        title = "Hikers",
                        subtitle = "Group Members",
                        icon = Icons.Default.Groups,
                        iconBgColor = TrailMeshColors.MountainBlue.copy(alpha = 0.15f),
                        iconTint = TrailMeshColors.MountainBlue,
                        onClick = onOpenTrekDashboard,
                        modifier = Modifier.weight(1f)
                    )

                    QuickActionGridCard(
                        title = "SOS Flare",
                        subtitle = "Emergency",
                        icon = Icons.Default.Warning,
                        iconBgColor = TrailMeshColors.EmergencyRed.copy(alpha = 0.15f),
                        iconTint = TrailMeshColors.EmergencyRed,
                        cardBgColor = Color(0xFFFFF5F5), // Soft red container
                        titleColor = TrailMeshColors.EmergencyRed,
                        subtitleColor = TrailMeshColors.EmergencyRed.copy(alpha = 0.8f),
                        onClick = onTriggerSos,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 5. Trekking Group Actions (Create Trek / Join Trek)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "EXPEDITION MANAGEMENT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.NatureGreenPrimary,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCreateTrek,
                            colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.NatureGreenPrimary),
                            shape = TrailMeshShapes.ButtonPrimary,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Trek", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = onJoinTrek,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            shape = TrailMeshShapes.ButtonPrimary,
                            border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.NatureGreenPrimary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, tint = TrailMeshColors.NatureGreenPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Join Trek", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.NatureGreenPrimary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenMyTreks)
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "My Treks",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.NatureGreenPrimary
                        )
                    }
                }
            }
        }

        // 6. Mesh Subsystem Status & Battery Awareness
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BatteryChargingFull,
                            contentDescription = null,
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (batteryLevel >= 0) {
                                "Battery: $batteryLevel% • ${
                                    when (powerMode) {
                                        com.example.mini_project.resource.battery.PowerMode.ACTIVE_HIKING -> "Active"
                                        com.example.mini_project.resource.battery.PowerMode.LOW_POWER -> "Low power"
                                        com.example.mini_project.resource.battery.PowerMode.EMERGENCY_SOS -> "Emergency SOS"
                                    }
                                }"
                            } else {
                                "Battery: Not available"
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF5A7578)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isEncrypted) "AES-128-GCM" else "Encryption disabled",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TrailMeshColors.TextDark
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
        }
        }
    }
}
