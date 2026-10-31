package com.example.mini_project.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Conversation
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.PeerIdentity
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ChatFilter(val label: String) {
    ALL("All"),
    CURRENT_TREK("Current Trek"),
    UNREAD("Unread")
}

@Composable
fun ChatsScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onOpenChat: (String, String) -> Unit
) {
    val conversations by viewModel.conversations.collectAsState()
    val allPeers by viewModel.allPeers.collectAsState()
    val livePeers by viewModel.peers.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val activeScope = activeTrekId?.let { viewModel.normalizeTrekScope(it) }

    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showNewChat by remember { mutableStateOf(false) }

    val unreadTotal = conversations.sumOf { it.unreadCount }
    val filtered = conversations.filter { conversation ->
        val matchesSearch = searchQuery.isBlank() ||
            conversation.displayName.contains(searchQuery, ignoreCase = true) ||
            conversation.peerId.contains(searchQuery, ignoreCase = true) ||
            conversation.trekId.contains(searchQuery, ignoreCase = true)
        val matchesFilter = when (selectedFilter) {
            ChatFilter.ALL -> true
            ChatFilter.CURRENT_TREK -> activeScope != null &&
                conversation.trekId.equals(activeScope, ignoreCase = true)
            ChatFilter.UNREAD -> conversation.unreadCount > 0
        }
        matchesSearch && matchesFilter
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        TrailMeshTopBar(
            title = "Chats",
            subtitle = if (unreadTotal > 0) {
                "$unreadTotal unread"
            } else {
                "${conversations.size} conversation${if (conversations.size == 1) "" else "s"}"
            },
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = { showNewChat = true }) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New chat",
                        tint = TrailMeshColors.TextDark
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search hikers or IDs", fontSize = 13.sp, color = Color(0xFF8A9A9B)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = Color(0xFF8A9A9B)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChatFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, fontSize = 12.sp) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                EmptyChatsCard(
                    hasAnyConversation = conversations.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.conversationId }) { conversation ->
                        ConversationCard(
                            conversation = conversation,
                            activeTrekId = activeScope,
                            onClick = { onOpenChat(conversation.peerId, conversation.trekId) }
                        )
                    }
                }
            }
        }
    }

    if (showNewChat) {
        NewChatDialog(
            allPeers = allPeers,
            livePeers = livePeers,
            localNodeId = viewModel.localNodeId,
            onDismiss = { showNewChat = false },
            onSelect = { peerId ->
                showNewChat = false
                onOpenChat(
                    peerId,
                    activeScope ?: Message.GENERAL_TREK_ID
                )
            }
        )
    }
}

@Composable
private fun ConversationCard(
    conversation: Conversation,
    activeTrekId: String?,
    onClick: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val timestampLabel = remember(conversation.lastTimestamp) {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = conversation.lastTimestamp }
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        ) {
            timeFormat.format(Date(conversation.lastTimestamp))
        } else {
            dateFormat.format(Date(conversation.lastTimestamp))
        }
    }
    val statusColor = if (conversation.isOnline) {
        TrailMeshColors.StatusOnline
    } else {
        TrailMeshColors.StatusOffline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(46.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TrailMeshColors.MintSoft, CircleShape)
                        .border(1.5.dp, TrailMeshColors.NatureGreenPrimary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (conversation.isBroadcast) "T" else conversation.displayName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TrailMeshColors.NatureGreenPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .align(Alignment.BottomEnd)
                        .background(statusColor, CircleShape)
                        .border(2.dp, Color.White, CircleShape)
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
                        text = conversation.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TrailMeshColors.TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timestampLabel,
                        fontSize = 11.sp,
                        color = Color(0xFF8A9A9B)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.lastMessage.ifBlank { "No messages yet" },
                        fontSize = 12.sp,
                        color = Color(0xFF5A7578),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (conversation.unreadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .background(TrailMeshColors.NatureGreenPrimary, CircleShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = conversation.unreadCount.coerceAtMost(99).toString(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = buildString {
                        append(
                            if (Message.isGeneralTrek(conversation.trekId)) "General"
                            else if (conversation.trekId.equals(activeTrekId, ignoreCase = true)) {
                                "Current trek"
                            } else {
                                conversation.trekId
                            }
                        )
                        append(" • ")
                        append(if (conversation.isOnline) "Nearby" else "Offline history")
                    },
                    fontSize = 10.sp,
                    color = statusColor
                )
            }
        }
    }
}

@Composable
private fun EmptyChatsCard(
    hasAnyConversation: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Color(0xFFE2E8F0).copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Chat,
                contentDescription = null,
                tint = Color(0xFF8A9A9B),
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (hasAnyConversation) "No chats match" else "No conversations yet",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = TrailMeshColors.TextDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasAnyConversation) {
                    "Try another filter or search term."
                } else {
                    "Start a chat with a nearby hiker or send a message to the whole trek."
                },
                fontSize = 12.sp,
                color = Color(0xFF5A7578),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun NewChatDialog(
    allPeers: List<Peer>,
    livePeers: List<Peer>,
    localNodeId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val liveKeys = livePeers.map { PeerIdentity.normalize(it.peerId) }.toSet()
    val localKey = PeerIdentity.normalize(localNodeId)
    val candidates = allPeers
        .filter { PeerIdentity.normalize(it.peerId) != localKey }
        .sortedWith(
            compareByDescending<Peer> {
                PeerIdentity.normalize(it.peerId) in liveKeys
            }.thenByDescending { it.lastSeen }
                .thenBy { it.displayName.lowercase() }
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start a chat", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    NewChatRow(
                        name = "Trek Broadcast",
                        subtitle = if (liveKeys.isEmpty()) "No hikers nearby" else "Everyone in range",
                        icon = Icons.Default.Groups,
                        onClick = { onSelect(Message.BROADCAST_DESTINATION) }
                    )
                }

                if (candidates.isEmpty()) {
                    item {
                        Text(
                            text = "No hikers discovered yet. You can still message the whole trek.",
                            fontSize = 12.sp,
                            color = Color(0xFF8A9A9B),
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(candidates, key = { it.peerId }) { peer ->
                        val online = PeerIdentity.normalize(peer.peerId) in liveKeys
                        NewChatRow(
                            name = peer.displayName,
                            subtitle = if (online) "Nearby • ${peer.peerId}" else "Offline • ${peer.peerId}",
                            icon = Icons.Default.Person,
                            onClick = { onSelect(peer.peerId) }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF5A7578))
            }
        }
    )
}

@Composable
private fun NewChatRow(
    name: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(TrailMeshColors.MintSoft, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TrailMeshColors.NatureGreenPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = TrailMeshColors.TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = Color(0xFF8A9A9B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
