package com.example.mini_project.ui.screens.peers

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.ProximityBadge
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePineLight
import com.example.mini_project.ui.theme.AlpinePinePrimary
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber
import com.example.mini_project.ui.theme.TrailAmberSoft

@Composable
fun NearbyPeersScreen(
    viewModel: MainViewModel,
    onChatWithPeer: (String) -> Unit,
    onViewRouteToPeer: (String) -> Unit
) {
    val peers by viewModel.peers.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val isAdvertising by viewModel.isAdvertising.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Trail Radar Status Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = AlpinePineSoft)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(
                            if (isScanning) AlpinePinePrimary else SlateGraniteMuted,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Default.Explore else Icons.AutoMirrored.Filled.BluetoothSearching,
                        contentDescription = "Trail Radar",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "TRAIL RADAR",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = AlpinePinePrimary,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    if (isScanning) AlpinePinePrimary else TrailAmber,
                                    shape = CircleShape
                                )
                        )
                    }

                    Text(
                        text = if (isScanning) "Listening for Nearby Hikers" else "Radar Radio Standby",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AlpinePineDark
                    )

                    Text(
                        text = "${peers.size} in range • Radio beacon: ${if (isAdvertising) "Broadcasting" else "Standby"}",
                        fontSize = 12.sp,
                        color = SlateGraniteMuted
                    )
                }
            }
        }

        // Section Title
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Hikers in Range (${peers.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SlateGranite
            )
            Text(
                text = "Auto-refreshed via BLE",
                fontSize = 11.sp,
                color = SlateGraniteMuted
            )
        }

        if (peers.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MountainBorder, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .background(AlpinePineSoft, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = AlpinePinePrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No Hikers Within Bluetooth Range",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = SlateGranite
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "When trekking companions come within ~30 meters with TrailMesh running, their devices will appear here automatically on your radar.",
                        fontSize = 13.sp,
                        color = SlateGraniteMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(peers) { peer ->
                    HikerListItem(
                        peer = peer,
                        activeTrekId = activeTrekId,
                        onChat = { onChatWithPeer(peer.peerId) },
                        onRoute = { onViewRouteToPeer(peer.peerId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HikerListItem(
    peer: Peer,
    activeTrekId: String?,
    onChat: () -> Unit,
    onRoute: () -> Unit
) {
    val isSameTrek = activeTrekId != null && peer.trekId == activeTrekId
    val secondsAgo = (System.currentTimeMillis() - peer.lastSeen) / 1000

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MountainBorder, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        if (peer.isDirectlyConnected) AlpinePineSoft else SlateGraniteLight,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = peer.displayName.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = if (peer.isDirectlyConnected) AlpinePineDark else SlateGraniteMuted
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = peer.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = SlateGranite
                    )
                    if (isSameTrek) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .background(AlpinePineSoft, shape = RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "TREK GROUP",
                                color = AlpinePineDark,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SignalCellularAlt,
                        contentDescription = null,
                        tint = if (peer.rssi > -70) AlpinePineLight else TrailAmber,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "${peer.rssi} dBm • ${if (peer.isDirectlyConnected) "Direct link" else "Multi-hop"}",
                        fontSize = 11.sp,
                        color = SlateGraniteMuted
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Heard: ${if (secondsAgo < 5) "just now" else "${secondsAgo}s ago"}",
                    fontSize = 10.sp,
                    color = SlateGraniteMuted.copy(alpha = 0.8f)
                )

                Spacer(modifier = Modifier.height(6.dp))
                ProximityBadge(proximity = peer.proximity)
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Action: View Trail Route
            FilledTonalIconButton(
                onClick = onRoute,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = SlateGraniteLight,
                    contentColor = SlateGranite
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Route,
                    contentDescription = "Trail Route",
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Action: Trail Chat
            FilledTonalIconButton(
                onClick = onChat,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = AlpinePineSoft,
                    contentColor = AlpinePineDark
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Trail Chat",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
