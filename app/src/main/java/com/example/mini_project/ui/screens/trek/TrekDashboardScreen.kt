package com.example.mini_project.ui.screens.trek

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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun TrekDashboardScreen(
    viewModel: MainViewModel,
    onChatWithPeer: (String) -> Unit,
    onViewRouteToPeer: (String) -> Unit,
    onOpenTopology: () -> Unit,
    onLeaveTrek: () -> Unit
) {
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val trekMembers: List<Peer> = if (activeTrekId != null) peers.filter { it.trekId == activeTrekId && !viewModel.peerManager.isSelfNode(it.peerId) } else emptyList()

    var selectedTab by remember { mutableStateOf(0) } // 0 = Members, 1 = Invites
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }

    val trekTitle = activeTrekName ?: "No Active Trek"
    val totalCount = if (activeTrekId != null) (trekMembers.size + 1) else 1

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = {
                Text(
                    text = "Leave Trek Group?",
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = "Leaving this group will disconnect your mesh routing from these members until you join the group code again.",
                    fontSize = 13.sp,
                    color = TrailMeshColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.leaveTrek()
                        showLeaveDialog = false
                        onLeaveTrek()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.EmergencyRed)
                ) {
                    Text("Leave Group")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Cancel", color = TrailMeshColors.TextSecondary)
                }
            }
        )
    }

    if (showInviteDialog) {
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = {
                Text(
                    text = "Invite Companion to Trek",
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeTrekId != null) {
                        Text(
                            text = "Share this Group ID with nearby companions:",
                            fontSize = 13.sp,
                            color = TrailMeshColors.TextSecondary
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TrailMeshColors.SurfaceDark, RoundedCornerShape(10.dp))
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeTrekId ?: "",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrailMeshColors.MintLight,
                                letterSpacing = 2.sp
                            )
                        }
                        Text(
                            text = "They should enter this code in their 'Join Trek' screen.",
                            fontSize = 11.sp,
                            color = TrailMeshColors.TextMuted
                        )
                    } else {
                        Text(
                            text = "You are not currently in a trek group. Create a new trek from Home to generate an invite code.",
                            fontSize = 13.sp,
                            color = TrailMeshColors.TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showInviteDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.NatureGreenPrimary)
                ) {
                    Text("Done")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Group / Members",
            actions = {
                IconButton(onClick = { showLeaveDialog = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = "Leave Trek",
                        tint = TrailMeshColors.EmergencyRedBright
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Group Hero Header (Avatar badge + Title + Member count)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(TrailMeshColors.SurfaceCard, CircleShape)
                        .border(1.5.dp, TrailMeshColors.MintSoft, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Terrain,
                        contentDescription = null,
                        tint = TrailMeshColors.MintSoft,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = trekTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = TrailMeshColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (activeTrekId != null) "$totalCount members • Active" else "Solo Trekker • Offline",
                        fontSize = 13.sp,
                        color = if (activeTrekId != null) TrailMeshColors.NatureGreenLight else TrailMeshColors.TextMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Segmented Tabs: Members vs Invites (Matching Screen 5)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TrailMeshColors.SurfaceDark, shape = RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                // Tab 0: Members
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = 0 }
                        .background(
                            if (selectedTab == 0) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Members",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedTab == 0) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
                    )
                }

                // Tab 1: Invites
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = 1 }
                        .background(
                            if (selectedTab == 1) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Invites",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedTab == 1) TrailMeshColors.MintDarkText else TrailMeshColors.TextSecondary
                    )
                }
            }

            if (selectedTab == 0) {
                // Members List (Screen 5 design)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Local Node (Ash (You))
                    item {
                        MemberCardRow(
                            name = "$localDisplayName (You)",
                            roleSubtitle = if (activeTrekId != null) "Group Owner" else "Solo Trekker",
                            statusText = "Online",
                            statusColor = TrailMeshColors.StatusOnline,
                            onClick = {}
                        )
                    }

                    if (trekMembers.isEmpty() && activeTrekId != null) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = TrailMeshShapes.CardMedium,
                                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceDark),
                                border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No other members joined yet",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Share the trek ID using the Invite button below so companions can link to your mesh.",
                                        fontSize = 12.sp,
                                        color = TrailMeshColors.TextSecondary,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Other Trek Members from actual peer list
                    items(trekMembers) { member ->
                        val secondsAgo = (System.currentTimeMillis() - member.lastSeen) / 1000
                        // Gossip-fresh far peers are reachable via relay even though
                        // never directly seen: label by routability, not beacon age.
                        val (statusLabel, statusColor) = when {
                            member.isDirectlyConnected -> "Online" to TrailMeshColors.StatusOnline
                            viewModel.peerManager.isGossipFresh(member.peerId) -> "Relayed" to TrailMeshColors.StatusRelay
                            secondsAgo < 180L -> "Away • ${secondsAgo / 60} min" to TrailMeshColors.StatusAway
                            else -> "Offline • ${secondsAgo / 60} min" to TrailMeshColors.StatusOffline
                        }

                        MemberCardRow(
                            name = member.displayName,
                            roleSubtitle = if (member.isDirectlyConnected) "Direct link" else "Relayed",
                            statusText = statusLabel,
                            statusColor = statusColor,
                            onClick = { onChatWithPeer(member.peerId) }
                        )
                    }
                }
            } else {
                // Invites Tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(TrailMeshColors.SurfaceCard, TrailMeshShapes.CardLarge)
                        .border(1.dp, TrailMeshColors.BorderSubtle, TrailMeshShapes.CardLarge)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = TrailMeshColors.MintSoft,
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (activeTrekId != null) "Group Invite Code" else "No Active Trek Group",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TrailMeshColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (activeTrekId != null) activeTrekId ?: "" else "Create a trek to generate an invite code for companions.",
                        fontSize = if (activeTrekId != null) 22.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.MintLight,
                        letterSpacing = 2.sp
                    )
                }
            }

            // Bottom CTA: Invite Member (Soft mint pill button)
            Button(
                onClick = { showInviteDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrailMeshColors.MintSoft,
                    contentColor = TrailMeshColors.MintDarkText
                ),
                shape = TrailMeshShapes.ButtonPill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GroupAdd,
                    contentDescription = null,
                    tint = TrailMeshColors.MintDarkText,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Invite Member",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.MintDarkText
                )
            }
        }
    }
}

@Composable
private fun MemberCardRow(
    name: String,
    roleSubtitle: String,
    statusText: String,
    statusColor: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(TrailMeshColors.SurfaceDark, CircleShape)
                    .border(1.dp, TrailMeshColors.BorderSubtle, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TrailMeshColors.MintSoft
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TrailMeshColors.TextPrimary
                )
                Text(
                    text = roleSubtitle,
                    fontSize = 11.sp,
                    color = TrailMeshColors.TextMuted
                )
            }

            // Status Indicator Pill (Dot + text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(statusColor, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
        }
    }
}
