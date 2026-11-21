package com.example.mini_project.ui.screens.trek

import android.widget.Toast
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.window.Dialog
import android.content.Intent
import com.example.mini_project.ui.common.QrCodeGenerator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.conversation.ConversationBuilder
import com.example.mini_project.domain.model.MemberEventType
import com.example.mini_project.domain.model.MemberPresence
import com.example.mini_project.domain.model.MemberStatus
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TrekDashboardScreen(
    viewModel: MainViewModel,
    onChatWithPeer: (String) -> Unit,
    onViewRouteToPeer: (String) -> Unit,
    onOpenTopology: () -> Unit,
    onLeaveTrek: () -> Unit,
    onTriggerSos: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val activeTrek by viewModel.activeTrek.collectAsState()
    val memberPresences by viewModel.memberPresences.collectAsState()
    val memberEvents by viewModel.memberEvents.collectAsState()
    val inviteCode = remember(activeTrekId) { viewModel.getTrekInvite(activeTrekId) }

    val allMessages by viewModel.messages.collectAsState()
    val allPeers by viewModel.allPeers.collectAsState()
    val livePeers by viewModel.peers.collectAsState()
    val conversationReads by viewModel.conversationReads.collectAsState()

    val trekConversations = remember(allMessages, allPeers, livePeers, conversationReads, activeTrekId) {
        if (activeTrekId.isNullOrBlank()) emptyList()
        else ConversationBuilder.build(
            messages = allMessages,
            peers = allPeers,
            onlinePeerIds = livePeers.map { it.peerId }.toSet(),
            localNodeId = localNodeId,
            readMarkers = conversationReads,
            trekScope = activeTrekId
        )
    }

    var selectedTab by remember { mutableStateOf(0) } // 0 = Members, 1 = Chats, 2 = Invites
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showEnlargedQr by remember { mutableStateOf(false) }
    var selectedMemberForDetails by remember { mutableStateOf<MemberPresence?>(null) }

    val qrBitmap = remember(inviteCode) {
        inviteCode?.let { QrCodeGenerator.generateQrImageBitmap(it, sizePx = 512) }
    }

    val trekTitle = activeTrekName ?: "No Active Trek"
    val totalCount = if (activeTrekId != null) (memberPresences.size + 1) else 1

    if (showEnlargedQr && qrBitmap != null) {
        Dialog(onDismissRequest = { showEnlargedQr = false }) {
            Card(
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = trekTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = TrailMeshColors.TextDark,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = "Scan with TrailMesh to Join",
                        fontSize = 12.sp,
                        color = Color(0xFF5A7578)
                    )
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "Trek QR Code",
                        modifier = Modifier
                            .size(260.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                    )
                    Text(
                        text = "Trek ID: ${activeTrekId.orEmpty()}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.NatureGreenPrimary
                    )
                    Button(
                        onClick = { showEnlargedQr = false },
                        colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.NatureGreenPrimary),
                        shape = TrailMeshShapes.ButtonPill,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = {
                Text(
                    text = "Leave Trek Group?",
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextDark
                )
            },
            text = {
                Text(
                    text = "Leaving this group will broadcast a departure notification to reachable companions and disconnect your mesh routing from these members until you join again.",
                    fontSize = 13.sp,
                    color = Color(0xFF5A7578)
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
                    Text("Cancel", color = Color(0xFF5A7578))
                }
            }
        )
    }

    if (showInviteDialog) {
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = {
                Text(
                    text = "Invite Companions",
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextDark
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (activeTrekId != null && inviteCode != null) {
                        Text(
                            text = trekTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = TrailMeshColors.NatureGreenPrimary
                        )

                        if (qrBitmap != null) {
                            Box(
                                modifier = Modifier
                                    .size(175.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                                    .clickable {
                                        showInviteDialog = false
                                        showEnlargedQr = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "Trek QR Code",
                                    modifier = Modifier.fillMaxSize().padding(6.dp)
                                )
                            }
                            Text(
                                text = "Tap QR to enlarge for companion scanning",
                                fontSize = 11.sp,
                                color = Color(0xFF5A7578)
                            )
                        }

                        // Code Box with Copy
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
                                .clickable {
                                    clipboardManager.setText(AnnotatedString(inviteCode))
                                    Toast.makeText(context, "Copied invite code", Toast.LENGTH_SHORT).show()
                                }
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = inviteCode,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrailMeshColors.NatureGreenPrimary,
                                    letterSpacing = 0.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = TrailMeshColors.NatureGreenPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        // Action Buttons: Copy and Share
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(inviteCode))
                                    Toast.makeText(context, "Copied invite code", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.MintSoft),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = TrailMeshColors.MintDarkText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy", color = TrailMeshColors.MintDarkText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "TrailMesh Trek Invite: $trekTitle")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my trek '$trekTitle' on TrailMesh!\n\nInvite Code:\n$inviteCode\n\nOpen TrailMesh -> Join a Trek -> Paste code or scan my QR code."
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Trek Invite"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.MintSoft),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    tint = TrailMeshColors.MintDarkText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share", color = TrailMeshColors.MintDarkText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Instructions
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TrailMeshColors.CreamPrimary, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("How companions join:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextDark)
                            Text("1. Open TrailMesh on companion's device", fontSize = 10.sp, color = Color(0xFF5A7578))
                            Text("2. Tap 'Join a Trek' on Home screen", fontSize = 10.sp, color = Color(0xFF5A7578))
                            Text("3. Tap 'Scan QR' or paste this invite code", fontSize = 10.sp, color = Color(0xFF5A7578))
                        }
                    } else {
                        Text(
                            text = "You are not currently in an active trek group. Create a trek from Home to generate an invitation code.",
                            fontSize = 13.sp,
                            color = Color(0xFF5A7578)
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

    if (selectedMemberForDetails != null) {
        val member = selectedMemberForDetails!!
        val secondsAgo = member.lastSeen?.let {
            ((System.currentTimeMillis() - it) / 1000).coerceAtLeast(0)
        }
        val (statusText, statusColor) = when (member.status) {
            MemberStatus.ONLINE -> "Online • Direct Link" to TrailMeshColors.StatusOnline
            MemberStatus.RELAYED -> "Online • Relayed via Mesh" to TrailMeshColors.StatusRelay
            MemberStatus.SUSPECTED_DISCONNECTED -> "Away • ${secondsAgo ?: 0}s" to TrailMeshColors.StatusAway
            MemberStatus.DISCONNECTED -> "Disconnected • ${(secondsAgo ?: 0) / 60}m ago" to TrailMeshColors.StatusOffline
            MemberStatus.LEFT_TREK -> "Left Trek" to TrailMeshColors.StatusOffline
        }

        AlertDialog(
            onDismissRequest = { selectedMemberForDetails = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(TrailMeshColors.MintSoft, CircleShape)
                            .border(1.dp, Color(0xFFE2E8F0), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = member.displayName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = TrailMeshColors.NatureGreenPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = member.displayName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = TrailMeshColors.TextDark
                        )
                        Text(
                            text = "Node ID: ${member.peerId}",
                            fontSize = 12.sp,
                            color = Color(0xFF8A9A9B)
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Connectivity:", fontSize = 12.sp, color = Color(0xFF5A7578))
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Routing Path:", fontSize = 12.sp, color = Color(0xFF5A7578))
                        Text(
                            text = if (member.isRelayReachable) "Multi-hop Relay" else "Direct BLE Link",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TrailMeshColors.TextDark
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Last Seen:", fontSize = 12.sp, color = Color(0xFF5A7578))
                        Text(
                            text = if (secondsAgo != null) {
                                if (secondsAgo < 60) "${secondsAgo}s ago" else "${secondsAgo / 60}m ago"
                            } else "Never",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TrailMeshColors.TextDark
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Location:", fontSize = 12.sp, color = Color(0xFF5A7578))
                        Text(
                            text = if (member.lastKnownLatitude != null && member.lastKnownLongitude != null) {
                                "%.4f, %.4f".format(member.lastKnownLatitude, member.lastKnownLongitude)
                            } else {
                                "Not shared (BLE only)"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TrailMeshColors.TextDark
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val id = member.peerId
                            selectedMemberForDetails = null
                            onChatWithPeer(id)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.NatureGreenPrimary)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat")
                    }
                    Button(
                        onClick = {
                            val id = member.peerId
                            selectedMemberForDetails = null
                            onViewRouteToPeer(id)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.MountainBlue)
                    ) {
                        Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Route")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMemberForDetails = null }) {
                    Text("Close", color = Color(0xFF5A7578))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Trek Dashboard",
            actions = {
                IconButton(onClick = onTriggerSos) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Emergency SOS",
                        tint = TrailMeshColors.EmergencyRed
                    )
                }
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
            // Group Hero Header (Avatar badge + Title + Trek ID + SOS Action)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.White, CircleShape)
                        .border(1.5.dp, TrailMeshColors.NatureGreenPrimary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Terrain,
                        contentDescription = null,
                        tint = TrailMeshColors.NatureGreenPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = trekTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = TrailMeshColors.TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeTrekId != null) {
                        Text(
                            text = "Trek ID: $activeTrekId",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.NatureGreenPrimary
                        )
                    }
                    val desc = activeTrek?.description
                    if (!desc.isNullOrBlank()) {
                        Text(
                            text = desc,
                            fontSize = 11.sp,
                            color = Color(0xFF5A7578),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (activeTrekId != null) "$totalCount members • Active" else "Solo Trekker • Offline",
                        fontSize = 12.sp,
                        color = if (activeTrekId != null) TrailMeshColors.NatureGreenPrimary else Color(0xFF8A9A9B),
                        fontWeight = FontWeight.Medium
                    )
                }

                // Header SOS Trigger
                Button(
                    onClick = onTriggerSos,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TrailMeshColors.EmergencyRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SOS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Segmented Tabs: 3 Tabs (Members, Chats, Invites)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, shape = RoundedCornerShape(14.dp))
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
                        text = "Members ($totalCount)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedTab == 0) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                    )
                }

                // Tab 1: Chats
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
                    val unreadTrek = trekConversations.sumOf { it.unreadCount }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Chats",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedTab == 1) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                        )
                        if (unreadTrek > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(TrailMeshColors.NatureGreenPrimary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$unreadTrek",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Tab 2: Invites
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTab = 2 }
                        .background(
                            if (selectedTab == 2) TrailMeshColors.MintSoft else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Invites",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedTab == 2) TrailMeshColors.MintDarkText else Color(0xFF5A7578)
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Members Tab
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Local Node
                        item {
                            MemberCardRow(
                                name = "$localDisplayName (You)",
                                roleSubtitle = if (activeTrekId != null) "Group Creator" else "Solo Trekker",
                                statusText = "Online",
                                statusColor = TrailMeshColors.StatusOnline,
                                onClick = null,
                                onChat = null,
                                onRoute = null
                            )
                        }

                        if (memberPresences.isEmpty() && activeTrekId != null) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = TrailMeshShapes.CardMedium,
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "No other members joined yet",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TrailMeshColors.TextDark
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Share the trek invite code using the button below so companions can link to your offline mesh.",
                                            fontSize = 12.sp,
                                            color = Color(0xFF5A7578),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        // Presence is computed from direct beacons + fresh gossip.
                        items(memberPresences, key = { it.peerId }) { member ->
                            val secondsAgo = member.lastSeen?.let {
                                ((System.currentTimeMillis() - it) / 1000).coerceAtLeast(0)
                            }
                            val (statusLabel, statusColor) = when (member.status) {
                                MemberStatus.ONLINE -> "Online" to TrailMeshColors.StatusOnline
                                MemberStatus.RELAYED -> "Relayed" to TrailMeshColors.StatusRelay
                                MemberStatus.SUSPECTED_DISCONNECTED ->
                                    "Away • ${secondsAgo ?: 0}s" to TrailMeshColors.StatusAway
                                MemberStatus.DISCONNECTED ->
                                    "Offline • ${(secondsAgo ?: 0) / 60}m" to TrailMeshColors.StatusOffline
                                MemberStatus.LEFT_TREK -> "Left trek" to TrailMeshColors.StatusOffline
                            }

                            MemberCardRow(
                                name = member.displayName,
                                roleSubtitle = when (member.status) {
                                    MemberStatus.ONLINE -> "Direct link"
                                    MemberStatus.RELAYED -> "Relayed via mesh"
                                    else -> "Mesh member"
                                },
                                statusText = statusLabel,
                                statusColor = statusColor,
                                onClick = { selectedMemberForDetails = member },
                                onChat = { onChatWithPeer(member.peerId) },
                                onRoute = { onViewRouteToPeer(member.peerId) }
                            )
                        }

                        if (memberEvents.isNotEmpty()) {
                            item {
                                Text(
                                    text = "RECENT MEMBER ACTIVITY",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrailMeshColors.NatureGreenPrimary,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(memberEvents.take(5), key = { it.eventId }) { event ->
                                val label = when (event.type) {
                                    MemberEventType.DISCONNECTED -> "Disconnected"
                                    MemberEventType.RECONNECTED -> "Reconnected"
                                    MemberEventType.LEFT_TREK -> "Left the trek"
                                }
                                val secondsAgo = ((System.currentTimeMillis() - event.timestamp) / 1000)
                                    .coerceAtLeast(0)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = TrailMeshShapes.CardMedium,
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        Color(0xFFE2E8F0).copy(alpha = 0.7f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = event.actorName.ifBlank { event.actorId },
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TrailMeshColors.TextDark
                                            )
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                color = Color(0xFF5A7578)
                                            )
                                        }
                                        Text(
                                            text = if (secondsAgo < 60) "${secondsAgo}s ago"
                                            else "${secondsAgo / 60}m ago",
                                            fontSize = 11.sp,
                                            color = Color(0xFF8A9A9B)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Trek-Specific Chats Tab
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (trekConversations.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = TrailMeshShapes.CardMedium,
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Chat,
                                            contentDescription = null,
                                            tint = TrailMeshColors.NatureGreenPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "No Trek Chats Yet",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = TrailMeshColors.TextDark
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Messages sent within this trek are cryptographically isolated from other treks and general chat. Select a member in the Members tab to begin.",
                                            fontSize = 12.sp,
                                            color = Color(0xFF5A7578),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(trekConversations, key = { it.conversationId }) { conv ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onChatWithPeer(conv.peerId) },
                                    shape = TrailMeshShapes.CardMedium,
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .background(TrailMeshColors.MintSoft, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = conv.displayName.take(1).uppercase(),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = TrailMeshColors.NatureGreenPrimary
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = conv.displayName,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = TrailMeshColors.TextDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (conv.lastTimestamp > 0) {
                                                    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                                                        .format(Date(conv.lastTimestamp))
                                                    Text(
                                                        text = timeStr,
                                                        fontSize = 11.sp,
                                                        color = Color(0xFF8A9A9B)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = conv.lastMessage.ifBlank { "No messages" },
                                                fontSize = 12.sp,
                                                color = Color(0xFF5A7578),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (conv.unreadCount > 0) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .background(TrailMeshColors.NatureGreenPrimary, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${conv.unreadCount}",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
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
                2 -> {
                    // Invites Tab: Live QR Code & Sharing
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(Color.White, TrailMeshShapes.CardLarge)
                            .border(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f), TrailMeshShapes.CardLarge)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (activeTrekId != null && inviteCode != null) {
                            Text(
                                text = "Trek Invite QR Code",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            if (qrBitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .size(185.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                                        .clickable { showEnlargedQr = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = qrBitmap,
                                        contentDescription = "Trek Invite QR Code",
                                        modifier = Modifier.fillMaxSize().padding(6.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showEnlargedQr = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomIn,
                                        contentDescription = "Enlarge QR",
                                        tint = TrailMeshColors.NatureGreenPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Tap to enlarge for trail scanning",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TrailMeshColors.NatureGreenPrimary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Code Display Box
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(TrailMeshColors.CreamPrimary, RoundedCornerShape(10.dp))
                                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
                                    .clickable {
                                        clipboardManager.setText(AnnotatedString(inviteCode))
                                        Toast.makeText(context, "Copied invite code", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = inviteCode,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrailMeshColors.NatureGreenPrimary,
                                        letterSpacing = 0.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = TrailMeshColors.NatureGreenPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Dual Action Buttons: Copy & Share
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(inviteCode))
                                        Toast.makeText(context, "Copied invite code to clipboard", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.MintSoft),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TrailMeshColors.MintDarkText, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy Code", color = TrailMeshColors.MintDarkText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "TrailMesh Trek Invite: $trekTitle")
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Join my trek '$trekTitle' on TrailMesh!\n\nInvite Code:\n$inviteCode\n\nOpen TrailMesh -> Join a Trek -> Paste code or scan my QR code."
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Trek Invite"))
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.MintSoft),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, tint = TrailMeshColors.MintDarkText, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Share", color = TrailMeshColors.MintDarkText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = TrailMeshColors.NatureGreenPrimary,
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "No Active Trek Group",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Create a trek to generate an invite code and QR code for companions.",
                                fontSize = 13.sp,
                                color = Color(0xFF5A7578),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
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
    onClick: (() -> Unit)? = null,
    onChat: (() -> Unit)? = null,
    onRoute: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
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
                    .background(TrailMeshColors.MintSoft, CircleShape)
                    .border(1.dp, Color(0xFFE2E8F0), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TrailMeshColors.NatureGreenPrimary
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TrailMeshColors.TextDark
                )
                Text(
                    text = roleSubtitle,
                    fontSize = 11.sp,
                    color = Color(0xFF8A9A9B)
                )
            }

            // Quick actions if not self
            if (onChat != null || onRoute != null) {
                if (onChat != null) {
                    IconButton(
                        onClick = onChat,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = "Chat",
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onRoute != null) {
                    IconButton(
                        onClick = onRoute,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Route,
                            contentDescription = "Route",
                            tint = TrailMeshColors.MountainBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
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
