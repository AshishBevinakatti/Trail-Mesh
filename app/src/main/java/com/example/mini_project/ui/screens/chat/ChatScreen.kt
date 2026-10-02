package com.example.mini_project.ui.screens.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import com.example.mini_project.ui.components.MessageStatusBadge
import com.example.mini_project.ui.components.PriorityBadge
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePineLight
import com.example.mini_project.ui.theme.AlpinePinePrimary
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.FlareRed
import com.example.mini_project.ui.theme.FlareRedSoft
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber
import com.example.mini_project.ui.theme.TrailAmberSoft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    viewModel: MainViewModel,
    peerId: String,
    onViewRoute: () -> Unit
) {
    val context = LocalContext.current
    val peers by viewModel.peers.collectAsState()
    val allMessages by viewModel.messages.collectAsState()
    val targetPeer = peers.find { it.peerId == peerId }
    val peerName = targetPeer?.displayName ?: if (peerId == Message.BROADCAST_DESTINATION) "Trek Broadcast" else "Hiker $peerId"

    val chatMessages = allMessages.filter { msg ->
        (msg.destinationId == peerId && msg.isOutgoing) ||
        (msg.senderId == peerId && !msg.isOutgoing) ||
        (peerId == Message.BROADCAST_DESTINATION && msg.isBroadcast)
    }

    var textInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val bytes = context.contentResolver.openInputStream(it)?.use { input ->
                    input.readBytes()
                }
                if (bytes != null && bytes.isNotEmpty()) {
                    viewModel.sendImageTransfer(peerId, bytes)
                }
            } catch (e: Exception) {
                // Ignore or handle read error gracefully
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
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // Chat Header with route indicator
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MountainBorder)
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
                        .background(
                            if (targetPeer?.isDirectlyConnected == true) AlpinePineSoft else SlateGraniteLight,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = peerName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = if (targetPeer?.isDirectlyConnected == true) AlpinePineDark else SlateGraniteMuted
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = peerName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = SlateGranite
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    if (targetPeer?.isDirectlyConnected == true) AlpinePinePrimary else TrailAmber,
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (targetPeer?.isDirectlyConnected == true) "Direct BLE Link • Active" else "Multi-Hop Mesh Route",
                            fontSize = 11.sp,
                            color = if (targetPeer?.isDirectlyConnected == true) AlpinePinePrimary else TrailAmber,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Inspect Path button
                FilledTonalIconButton(
                    onClick = onViewRoute,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = SlateGraniteLight,
                        contentColor = SlateGranite
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Route,
                        contentDescription = "Inspect Mesh Route",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Message List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (chatMessages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp, horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .background(AlpinePineSoft, shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = null,
                                    tint = AlpinePinePrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Start Offline Trail Conversation",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = SlateGranite
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Messages transmit peer-to-peer over Bluetooth without internet or cellular reception.",
                                fontSize = 12.sp,
                                color = SlateGraniteMuted,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            items(chatMessages) { message ->
                MessageBubble(message = message)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Input Field, Photo Attach, and Send Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Photo Attach Button
            FilledTonalIconButton(
                onClick = { imagePickerLauncher.launch("image/*") },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = SlateGraniteLight,
                    contentColor = SlateGranite
                ),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = "Send Photo over Mesh",
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Offline message...", fontSize = 14.sp) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AlpinePinePrimary,
                    unfocusedBorderColor = MountainBorder
                ),
                modifier = Modifier.weight(1f),
                singleLine = false,
                maxLines = 3
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = {
                    if (textInput.isNotBlank()) {
                        viewModel.sendTextMessage(peerId, textInput)
                        textInput = ""
                    }
                },
                modifier = Modifier
                    .background(AlpinePinePrimary, shape = CircleShape)
                    .size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(message: Message) {
    val isOutgoing = message.isOutgoing
    val alignment = if (isOutgoing) Alignment.End else Alignment.Start
    val bgColor = when {
        message.isSos -> FlareRedSoft
        isOutgoing -> AlpinePinePrimary
        else -> SlateGraniteLight
    }
    val textColor = when {
        message.isSos -> FlareRed
        isOutgoing -> Color.White
        else -> SlateGranite
    }
    val metaColor = when {
        message.isSos -> FlareRed.copy(alpha = 0.8f)
        isOutgoing -> Color.White.copy(alpha = 0.75f)
        else -> SlateGraniteMuted
    }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (message.isSos) Modifier.border(1.dp, FlareRed, RoundedCornerShape(16.dp))
                    else Modifier
                )
                .background(
                    color = bgColor,
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isOutgoing) 16.dp else 4.dp,
                        bottomEnd = if (isOutgoing) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column {
                if (message.isSos) {
                    PriorityBadge(priority = message.priority)
                    Spacer(modifier = Modifier.height(6.dp))
                }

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
                        fontSize = 10.sp,
                        color = metaColor
                    )

                    if (message.hopCount > 0) {
                        Text(
                            text = "• ${message.hopCount} hop${if (message.hopCount > 1) "s" else ""}",
                            fontSize = 10.sp,
                            color = metaColor
                        )
                    }

                    if (isOutgoing) {
                        when (message.status) {
                            MessageStatus.DELIVERED -> {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = "Delivered",
                                    tint = if (isOutgoing && !message.isSos) AlpinePineSoft else AlpinePinePrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            MessageStatus.FORWARDED -> {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Relayed",
                                    tint = metaColor,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            MessageStatus.QUEUED, MessageStatus.SENDING, MessageStatus.RETRYING -> {
                                Icon(
                                    imageVector = Icons.Default.HourglassTop,
                                    contentDescription = "Queued",
                                    tint = metaColor,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            MessageStatus.FAILED -> {
                                Text("✕ Failed", fontSize = 10.sp, color = FlareRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
