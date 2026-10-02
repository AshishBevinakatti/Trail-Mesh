package com.example.mini_project.ui.screens.trek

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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.ProximityBadge
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePineLight
import com.example.mini_project.ui.theme.AlpinePinePrimary
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.FlareRed
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber

@Composable
fun TrekDashboardScreen(
    viewModel: MainViewModel,
    onChatWithPeer: (String) -> Unit,
    onViewRouteToPeer: (String) -> Unit,
    onOpenTopology: () -> Unit,
    onLeaveTrek: () -> Unit
) {
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val trekMembers = peers.filter { it.trekId == activeTrekId || activeTrekId != null }

    var showLeaveDialog by remember { mutableStateOf(false) }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = {
                Text(
                    text = "Leave Trek Group?",
                    fontWeight = FontWeight.Bold,
                    color = SlateGranite
                )
            },
            text = {
                Text(
                    text = "Leaving this trek will isolate your mesh routing from these members until you join the group code again.",
                    fontSize = 13.sp,
                    color = SlateGraniteMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.leaveTrek()
                        showLeaveDialog = false
                        onLeaveTrek()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FlareRed)
                ) {
                    Text("Leave Group")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Stay in Group", color = SlateGraniteMuted)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Active Expedition Hero Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = AlpinePineSoft)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(AlpinePinePrimary, shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terrain,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = "ACTIVE EXPEDITION",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AlpinePinePrimary,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = activeTrekName ?: "No Active Trek",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = AlpinePineDark
                            )
                        }
                    }

                    IconButton(onClick = { showLeaveDialog = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Leave Trek",
                            tint = FlareRed
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.8f), shape = RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Group Code: ${activeTrekId ?: "N/A"}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = AlpinePineDark
                        )
                        Text(
                            text = "${trekMembers.size} Hikers Joined",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = SlateGraniteMuted
                        )
                    }
                }
            }
        }

        // Quick Action: View Mesh Map
        Button(
            onClick = onOpenTopology,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SlateGranite),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Hub, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Expedition Trail Map", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }

        // Members Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Companions in Group (${trekMembers.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SlateGranite
            )
        }

        if (trekMembers.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MountainBorder, RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(AlpinePineSoft, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = AlpinePinePrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Waiting for Companions to Join",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = SlateGranite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tell other trekking members to enter Group Code '${activeTrekId ?: ""}' on their phone to join this mesh.",
                        fontSize = 12.sp,
                        color = SlateGraniteMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 17.sp
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(trekMembers) { member ->
                    TrekMemberCard(
                        member = member,
                        onChat = { onChatWithPeer(member.peerId) },
                        onRoute = { onViewRouteToPeer(member.peerId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrekMemberCard(
    member: Peer,
    onChat: () -> Unit,
    onRoute: () -> Unit
) {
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
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(
                        if (member.isDirectlyConnected) AlpinePineSoft else SlateGraniteLight,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = member.displayName.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = if (member.isDirectlyConnected) AlpinePineDark else SlateGraniteMuted
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = SlateGranite
                )
                Text(
                    text = if (member.isDirectlyConnected) "Direct BLE Link • Active" else "Mesh Relayed",
                    fontSize = 11.sp,
                    color = if (member.isDirectlyConnected) AlpinePinePrimary else SlateGraniteMuted
                )
                Spacer(modifier = Modifier.height(4.dp))
                ProximityBadge(proximity = member.proximity)
            }

            // Action: Route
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
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Action: Chat
            FilledTonalIconButton(
                onClick = onChat,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = AlpinePineSoft,
                    contentColor = AlpinePineDark
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Direct Chat",
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
