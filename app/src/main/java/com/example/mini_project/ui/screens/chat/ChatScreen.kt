package com.example.mini_project.ui.screens.chat

import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.MountainBanner
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    peerId: String,
    onBackClick: () -> Unit = {},
    onViewRoute: () -> Unit,
    onOpenImageTransfer: () -> Unit = {}
) {
    val context = LocalContext.current
    val peers by viewModel.peers.collectAsState()
    val allMessages by viewModel.messages.collectAsState()
    val trimmedTargetId = peerId.trim()
    val targetPeer = peers.find {
        it.peerId.equals(trimmedTargetId, ignoreCase = true) ||
        it.bluetoothAddress?.equals(trimmedTargetId, ignoreCase = true) == true
    }
    val targetPeerId = targetPeer?.peerId ?: trimmedTargetId
    val targetPeerAddr = targetPeer?.bluetoothAddress
    val peerName = targetPeer?.displayName ?: if (trimmedTargetId == Message.BROADCAST_DESTINATION) "Trek Broadcast" else "Hiker $trimmedTargetId"

    // Normalized comparison: BLE padding/case can differ ("TM-ABC" vs "tm-abc ").
    // Fall back to prefix match for legacy truncated IDs.
    fun norm(id: String) = id.trim().uppercase()
    val normTarget = norm(trimmedTargetId)
    val normPeerId = norm(targetPeerId)
    val chatMessages = allMessages.filter { msg ->
        if (trimmedTargetId == Message.BROADCAST_DESTINATION) {
            msg.isBroadcast
        } else {
            val dest = msg.destinationId.trim()
            val sender = msg.senderId.trim()
            val matchesTarget = { id: String ->
                val n = norm(id)
                n == normTarget || n == normPeerId ||
                n.startsWith(normTarget) || normTarget.startsWith(n) ||
                n.startsWith(normPeerId) || normPeerId.startsWith(n) ||
                id.equals(trimmedTargetId, ignoreCase = true) ||
                id.equals(targetPeerId, ignoreCase = true) ||
                (targetPeerAddr != null && id.equals(targetPeerAddr, ignoreCase = true))
            }
            (msg.isOutgoing && matchesTarget(dest)) || (!msg.isOutgoing && matchesTarget(sender))
        }
    }

    var textInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Auto-connect to peer's Bluetooth GATT when entering chat
    LaunchedEffect(peerId, targetPeerAddr) {
        if (targetPeerAddr != null) {
            viewModel.connectToPeer(targetPeerAddr)
        } else if (trimmedTargetId != Message.BROADCAST_DESTINATION) {
            viewModel.connectToPeer(trimmedTargetId)
        }
    }

    // Mark this chat as viewed: incoming messages skip their notification
    // while open, and any pending one for this peer is cleared on entry.
    androidx.compose.runtime.DisposableEffect(targetPeerId) {
        viewModel.setActiveChat(targetPeerId)
        onDispose { viewModel.setActiveChat(null) }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val bytes = context.contentResolver.openInputStream(it)?.use { input ->
                    input.readBytes()
                }
                if (bytes != null && bytes.isNotEmpty()) {
                    viewModel.sendImageTransfer(targetPeerId, bytes)
                    onOpenImageTransfer()
                }
            } catch (e: Exception) {
                // Ignore or log error
            }
        }
    }

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        // Chat Header (Screen 8 design)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TrailMeshColors.TextDark
                    )
                }

                // Avatar
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(TrailMeshColors.MintSoft, CircleShape)
                        .border(1.5.dp, TrailMeshColors.NatureGreenPrimary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = peerName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TrailMeshColors.NatureGreenPrimary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peerName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TrailMeshColors.TextDark
                    )
                    Text(
                        text = if (targetPeer?.isDirectlyConnected == true) "Online • 1 hop" else "Online • Multi-hop",
                        fontSize = 12.sp,
                        color = TrailMeshColors.NatureGreenPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }

                FilledTonalIconButton(
                    onClick = onViewRoute,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = TrailMeshColors.MintSoft,
                        contentColor = TrailMeshColors.NatureGreenPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Route,
                        contentDescription = "Inspect Route",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Messages List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (chatMessages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Offline Trail Conversation",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Messages relay peer-to-peer over Bluetooth mesh without cellular service.",
                                fontSize = 12.sp,
                                color = Color(0xFF5A7578),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                }
            }

            items(chatMessages) { message ->
                val canResend = message.isOutgoing && (message.status == MessageStatus.QUEUED ||
                    message.status == MessageStatus.SENDING ||
                    message.status == MessageStatus.RETRYING ||
                    message.status == MessageStatus.FAILED)
                ShowcaseMessageBubble(
                    message = message,
                    onResend = if (canResend) ({ viewModel.resendMessage(message.messageId) }) else null
                )
            }
        }

        // Input Bar (Screen 8 design). imePadding keeps it above the keyboard
        // under edge-to-edge + adjustResize; without it the keyboard covers
        // the text field and send button.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Text Input
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Type a message...", color = Color(0xFF8A9A9B), fontSize = 14.sp) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TrailMeshColors.NatureGreenPrimary,
                    unfocusedBorderColor = Color(0xFFE2E8F0),
                    focusedTextColor = TrailMeshColors.TextDark,
                    unfocusedTextColor = TrailMeshColors.TextDark,
                    focusedContainerColor = TrailMeshColors.CreamPrimary,
                    unfocusedContainerColor = TrailMeshColors.CreamPrimary
                ),
                modifier = Modifier.weight(1f),
                singleLine = false,
                maxLines = 3
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Attachment Paperclip / Photo icon
            IconButton(
                onClick = { imagePickerLauncher.launch("image/*") },
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = "Attach Photo",
                    tint = TrailMeshColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Send Button (Dark teal circle)
            IconButton(
                onClick = {
                    if (textInput.isNotBlank()) {
                        viewModel.sendTextMessage(targetPeerId, textInput)
                        textInput = ""
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(TrailMeshColors.NatureGreenPrimary, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun ShowcaseMessageBubble(message: Message, onResend: (() -> Unit)? = null) {
    val isOutgoing = message.isOutgoing
    val alignment = if (isOutgoing) Alignment.End else Alignment.Start

    // Outgoing = light green, Incoming = white card on the cream canvas
    val bubbleBg = if (isOutgoing) TrailMeshColors.MintSoft else Color.White
    val textColor = if (isOutgoing) TrailMeshColors.MintDarkText else TrailMeshColors.TextDark
    val metaColor = if (isOutgoing) TrailMeshColors.MintDarkText.copy(alpha = 0.7f) else Color(0xFF5A7578)
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Box(
            modifier = Modifier
                .background(
                    color = bubbleBg,
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isOutgoing) 18.dp else 4.dp,
                        bottomEnd = if (isOutgoing) 4.dp else 18.dp
                    )
                )
                .then(
                    if (!isOutgoing) Modifier.border(
                        1.dp, Color(0xFFE2E8F0).copy(alpha = 0.8f),
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = 4.dp,
                            bottomEnd = 18.dp
                        )
                    ) else Modifier
                )
                .then(if (onResend != null) Modifier.clickable { onResend() } else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column {
                Text(
                    text = message.payload,
                    fontSize = 14.sp,
                    color = textColor,
                    lineHeight = 19.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = timeFormat.format(Date(message.createdAt)),
                        fontSize = 11.sp,
                        color = metaColor
                    )

                    if (isOutgoing) {
                        when (message.status) {
                            MessageStatus.DELIVERED -> {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = "Delivered",
                                    tint = TrailMeshColors.NatureGreenPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            MessageStatus.FORWARDED -> {
                                Text("• Relayed", fontSize = 10.sp, color = metaColor)
                            }
                            MessageStatus.QUEUED, MessageStatus.SENDING, MessageStatus.RETRYING -> {
                                Icon(
                                    imageVector = Icons.Default.HourglassTop,
                                    contentDescription = "Sending",
                                    tint = metaColor,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            MessageStatus.FAILED -> {
                                Text("• Failed — tap to resend", fontSize = 10.sp, color = TrailMeshColors.EmergencyRed)
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}
