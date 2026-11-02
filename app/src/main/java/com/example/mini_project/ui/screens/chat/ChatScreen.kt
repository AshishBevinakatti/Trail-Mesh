package com.example.mini_project.ui.screens.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.PeerIdentity
import com.example.mini_project.transfer.image.ImageQualityPreset
import com.example.mini_project.transfer.image.ImageStore
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.MountainBanner
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    peerId: String,
    trekId: String? = null,
    onBackClick: () -> Unit = {},
    onViewRoute: () -> Unit,
    onOpenImageTransfer: () -> Unit = {}
) {
    val context = LocalContext.current
    val livePeers by viewModel.peers.collectAsState()
    val allPeers by viewModel.allPeers.collectAsState()
    val allMessages by viewModel.messages.collectAsState()
    val chatScope = viewModel.normalizeTrekScope(trekId)
    val trimmedTargetId = peerId.trim()
    val isBroadcastChat = trimmedTargetId.equals(Message.BROADCAST_DESTINATION, ignoreCase = true)
    val resolvedTargetId = PeerIdentity.resolve(trimmedTargetId, allPeers)
        .ifBlank { trimmedTargetId }
    val targetPeer = allPeers.find {
        PeerIdentity.normalize(it.peerId) == PeerIdentity.normalize(resolvedTargetId) ||
            it.bluetoothAddress?.equals(trimmedTargetId, ignoreCase = true) == true
    }
    val targetPeerId = targetPeer?.peerId ?: resolvedTargetId
    val livePeer = livePeers.find {
        PeerIdentity.normalize(it.peerId) == PeerIdentity.normalize(targetPeerId)
    }
    // Only live discovery results may trigger a GATT connection; a saved
    // address from a previous session must not be treated as reachable.
    val targetPeerAddr = livePeer?.bluetoothAddress
    val targetKeys = setOf(
        PeerIdentity.normalize(trimmedTargetId),
        PeerIdentity.normalize(targetPeerId)
    )
    val targetAddresses = listOfNotNull(
        targetPeer?.bluetoothAddress,
        livePeer?.bluetoothAddress
    ).map { it.trim() }
    fun matchesTarget(rawId: String): Boolean {
        val id = rawId.trim()
        if (id.isBlank()) return false
        val resolvedKey = PeerIdentity.normalize(PeerIdentity.resolve(id, allPeers))
        return resolvedKey in targetKeys ||
            PeerIdentity.normalize(id) in targetKeys ||
            targetAddresses.any { it.equals(id, ignoreCase = true) }
    }
    val chatMessages = remember(
        allMessages,
        allPeers,
        targetKeys,
        targetAddresses,
        isBroadcastChat,
        chatScope
    ) {
        allMessages.filter { msg ->
            val sameScope = if (Message.isGeneralTrek(chatScope)) {
                Message.isGeneralTrek(msg.trekId)
            } else {
                msg.trekId.equals(chatScope, ignoreCase = true)
            }
            sameScope && if (isBroadcastChat) {
                msg.isBroadcast
            } else {
                (msg.isOutgoing && matchesTarget(msg.destinationId)) ||
                    (!msg.isOutgoing && matchesTarget(msg.senderId))
            }
        }
    }
    val savedSenderName = chatMessages.asReversed()
        .firstOrNull { !it.isOutgoing }
        ?.senderName
        ?.trim()
        .orEmpty()
    val targetName = targetPeer?.displayName?.trim().orEmpty()
    val peerName = when {
        isBroadcastChat -> "Trek Broadcast"
        targetName.isNotBlank() -> targetName
        savedSenderName.isNotBlank() -> savedSenderName
        else -> "Hiker $targetPeerId"
    }

    var textInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Photo composer state
    var selectedQuality by remember { mutableStateOf(ImageQualityPreset.BALANCED) }
    var showPhotoOptions by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var expandedImagePath by remember { mutableStateOf<String?>(null) }

    // Auto-connect only when the peer is currently discoverable. Persisted
    // Bluetooth addresses are intentionally not used for GATT connections.
    LaunchedEffect(peerId, targetPeerAddr) {
        if (targetPeerAddr != null) {
            viewModel.connectToPeer(targetPeerAddr)
        }
    }

    // Mark this chat as viewed: incoming messages skip their notification
    // while open, and any pending one for this peer is cleared on entry.
    androidx.compose.runtime.DisposableEffect(targetPeerId, chatScope) {
        viewModel.setActiveChat(targetPeerId, chatScope)
        onDispose { viewModel.setActiveChat(null) }
    }

    // Re-read the persisted rows when this chat opens or the app returns to
    // the foreground. Status events keep it live while the screen is open.
    LaunchedEffect(targetPeerId, chatScope) {
        viewModel.refreshMessages()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshMessages()
    }

    // Image-related errors ("larger than 5 MB", "no route", etc.)
    LaunchedEffect(Unit) {
        viewModel.imageEvents.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            viewModel.sendImageFromUri(targetPeerId, it, selectedQuality, chatScope)
            onOpenImageTransfer()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null) {
            viewModel.sendImageFromFile(targetPeerId, file.absolutePath, selectedQuality, chatScope)
            onOpenImageTransfer()
        } else {
            try { file?.delete() } catch (e: Exception) { /* temp cleanup */ }
        }
    }

    fun launchCamera() {
        try {
            val dir = File(context.cacheDir, "camera")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open camera: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    if (showPhotoOptions) {
        AlertDialog(
            onDismissRequest = { showPhotoOptions = false },
            title = { Text("Send a photo", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Image quality",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TrailMeshColors.TextDark
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageQualityPreset.values().forEach { preset ->
                            FilterChip(
                                selected = selectedQuality == preset,
                                onClick = { selectedQuality = preset },
                                label = { Text(preset.displayName, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text(
                        selectedQuality.description,
                        fontSize = 12.sp,
                        color = Color(0xFF5A7578)
                    )
                    Text(
                        "Photos are compressed before sending. Maximum source size: 5 MB.",
                        fontSize = 11.sp,
                        color = Color(0xFF8A9A9B)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = {
                                showPhotoOptions = false
                                launchCamera()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Take photo")
                        }
                        TextButton(
                            onClick = {
                                showPhotoOptions = false
                                imagePickerLauncher.launch("image/*")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Gallery")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPhotoOptions = false }) {
                    Text("Cancel", color = Color(0xFF5A7578))
                }
            }
        )
    }

    expandedImagePath?.let { path ->
        ImageViewerDialog(path = path, onDismiss = { expandedImagePath = null })
    }

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            // Opening the screen and receiving a new bubble while it is open
            // both advance the persistent read marker.
            viewModel.markConversationRead(targetPeerId, chatScope)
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
                    val statusText = when {
                        livePeer?.isDirectlyConnected == true -> "Online • 1 hop"
                        livePeer != null -> "Nearby • relaying"
                        else -> "Offline • messages will queue"
                    }
                    val statusColor = when {
                        livePeer?.isDirectlyConnected == true -> TrailMeshColors.NatureGreenPrimary
                        livePeer != null -> TrailMeshColors.SunriseAmber
                        else -> TrailMeshColors.StatusOffline
                    }
                    Text(
                        text = statusText,
                        fontSize = 12.sp,
                        color = statusColor,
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

            items(chatMessages, key = { it.messageId }) { message ->
                val canResend = !message.isImage && message.isOutgoing &&
                    (message.status == MessageStatus.QUEUED ||
                        message.status == MessageStatus.SENDING ||
                        message.status == MessageStatus.RETRYING ||
                        message.status == MessageStatus.FAILED)
                ShowcaseMessageBubble(
                    message = message,
                    onResend = if (canResend) ({ viewModel.resendMessage(message.messageId) }) else null,
                    onImageClick = { path -> expandedImagePath = path }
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
                onClick = { showPhotoOptions = true },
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
                        viewModel.sendTextMessage(targetPeerId, textInput, chatScope)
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
private fun ShowcaseMessageBubble(
    message: Message,
    onResend: (() -> Unit)? = null,
    onImageClick: ((String) -> Unit)? = null
) {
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
                if (message.isImage) {
                    val imagePath = message.payload
                    val bitmap = rememberChatBitmap(imagePath)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Shared photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(230.dp)
                                .height(170.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onImageClick?.invoke(imagePath) }
                        )
                    } else {
                        Text(
                            text = "📷 Photo unavailable",
                            fontSize = 14.sp,
                            color = textColor
                        )
                    }
                } else {
                    Text(
                        text = message.payload,
                        fontSize = 14.sp,
                        color = textColor,
                        lineHeight = 19.sp
                    )
                }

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
                        MessageDeliveryStatus(
                            status = message.status,
                            isBroadcast = message.isBroadcast,
                            metaColor = metaColor
                        )
                    }
                }
            }
        }
    }
}

private data class DeliveryStatusVisual(
    val icon: ImageVector,
    val description: String,
    val label: String?,
    val tint: Color
)

@Composable
private fun MessageDeliveryStatus(status: MessageStatus, isBroadcast: Boolean = false, metaColor: Color) {
    val visual = when (status) {
        MessageStatus.QUEUED -> DeliveryStatusVisual(
            icon = Icons.Default.Schedule,
            description = "Queued",
            label = "Queued",
            tint = metaColor
        )
        MessageStatus.SENDING -> DeliveryStatusVisual(
            icon = Icons.Default.Check,
            description = "Sent, awaiting delivery confirmation",
            label = "Sent",
            tint = metaColor
        )
        MessageStatus.FORWARDED -> DeliveryStatusVisual(
            icon = Icons.Default.Check,
            description = "Relayed through the mesh",
            label = "Relayed",
            tint = metaColor
        )
        MessageStatus.RETRYING -> DeliveryStatusVisual(
            icon = Icons.Default.Sync,
            description = "Retrying delivery",
            label = "Retrying",
            tint = metaColor
        )
        MessageStatus.DELIVERED -> if (isBroadcast) {
            // Broadcasts have no E2E ACK; show single check ("Sent") instead of false double-tick.
            DeliveryStatusVisual(
                icon = Icons.Default.Check,
                description = "Sent",
                label = "Sent",
                tint = metaColor
            )
        } else {
            DeliveryStatusVisual(
                icon = Icons.Default.DoneAll,
                description = "Delivered",
                label = null,
                tint = TrailMeshColors.NatureGreenPrimary
            )
        }
        MessageStatus.FAILED -> DeliveryStatusVisual(
            icon = Icons.Default.ErrorOutline,
            description = "Not delivered",
            label = "Failed",
            tint = TrailMeshColors.EmergencyRed
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = visual.icon,
            contentDescription = visual.description,
            tint = visual.tint,
            modifier = Modifier.size(13.dp)
        )
        visual.label?.let { label ->
            Text(
                text = label,
                fontSize = 10.sp,
                color = visual.tint,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun rememberChatBitmap(path: String?): Bitmap? {
    val bitmap by produceState<Bitmap?>(initialValue = null, path) {
        value = if (path.isNullOrBlank() || !ImageStore.exists(path)) {
            null
        } else {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
        }
    }
    return bitmap
}

@Composable
private fun ImageViewerDialog(path: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            val bitmap = rememberChatBitmap(path)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                )
            } else {
                Text("Photo unavailable", color = Color.White)
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text("Close", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
