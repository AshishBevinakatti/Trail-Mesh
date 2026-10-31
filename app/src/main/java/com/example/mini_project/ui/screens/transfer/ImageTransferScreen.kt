package com.example.mini_project.ui.screens.transfer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.ImageTransfer
import com.example.mini_project.domain.model.TransferStatus
import com.example.mini_project.domain.model.TransferTransport
import com.example.mini_project.transfer.image.ImageStore
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ImageTransferScreen(
    viewModel: MainViewModel,
    peerId: String = "",
    trekId: String? = null,
    onBackClick: () -> Unit = {}
) {
    val peers by viewModel.peers.collectAsState()
    val transfers by viewModel.transfers.collectAsState()
    val localNodeId = viewModel.localNodeId
    val scope = viewModel.normalizeTrekScope(trekId)

    val targetPeer = peers.find { it.peerId == peerId }
    val peerName = targetPeer?.displayName
        ?: if (peerId.isNotBlank()) "Companion (${peerId.take(4)})" else "All Companions"

    val transfer = transfers
        .filter {
            it.trekId.equals(scope, ignoreCase = true) &&
                (it.senderId == peerId || it.receiverId == peerId)
        }
        .maxByOrNull { it.createdAt }

    val outgoing = transfer?.senderId == localNodeId
    val totalChunks = transfer?.totalChunks ?: 0
    val doneChunks = when {
        transfer == null -> 0
        // sentChunks is runtime-only; restored rows carry their progress in
        // receivedChunks (see ImageTransferRepository.save).
        outgoing -> maxOf(transfer.sentChunks, transfer.receivedChunks)
        else -> transfer.receivedChunks
    }
    val usesClassic = transfer?.transport == TransferTransport.CLASSIC
    val progress = when {
        transfer == null -> 0f
        usesClassic && transfer.totalBytes > 0 -> transfer.byteProgress
        totalChunks > 0 -> (doneChunks.toFloat() / totalChunks.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        TrailMeshTopBar(
            title = if (outgoing) "Sending Photo" else "Photo Transfer",
            subtitle = "To: $peerName",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val previewBitmap = rememberTransferBitmap(transfer?.filePath)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Compressing photo…",
                            fontSize = 14.sp,
                            color = Color(0xFF5A7578)
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val completed = transfer?.status == TransferStatus.COMPLETED
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(
                                    if (completed) TrailMeshColors.MintSoft
                                    else TrailMeshColors.MountainBlue.copy(alpha = 0.2f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (completed) Icons.Default.CheckCircle
                                else Icons.Default.Sync,
                                contentDescription = null,
                                tint = if (completed) TrailMeshColors.NatureGreenPrimary
                                else TrailMeshColors.MountainBlueLight,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = statusTitle(transfer, outgoing),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Text(
                                text = statusSubtitle(transfer, outgoing),
                                fontSize = 11.sp,
                                color = Color(0xFF5A7578)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    if (transfer != null) {
                        if (transfer.originalBytes > 0) {
                            Text(
                                text = "Original: ${formatBytes(transfer.originalBytes)}",
                                fontSize = 13.sp,
                                color = Color(0xFF5A7578)
                            )
                        }
                        Text(
                            text = "Compressed: ${formatBytes(transfer.totalBytes)}",
                            fontSize = 13.sp,
                            color = Color(0xFF5A7578)
                        )
                        if (transfer.transport != TransferTransport.UNKNOWN) {
                            Text(
                                text = if (usesClassic) "Transport: Bluetooth Classic"
                                else "Transport: BLE mesh",
                                fontSize = 13.sp,
                                color = Color(0xFF5A7578)
                            )
                        }
                        if (usesClassic) {
                            Text(
                                text = "Transfer: ${formatBytes(doneBytes(transfer))} / " +
                                    "${formatBytes(transfer.totalBytes)} (${(progress * 100).toInt()}%)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        } else if (totalChunks > 0) {
                            Text(
                                text = "Chunks: $doneChunks / $totalChunks (${(progress * 100).toInt()}%)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                        if (!transfer.lastError.isNullOrBlank() &&
                            transfer.status != TransferStatus.COMPLETED
                        ) {
                            Text(
                                text = transfer.lastError!!,
                                fontSize = 12.sp,
                                color = if (transfer.status == TransferStatus.FAILED)
                                    TrailMeshColors.EmergencyRed
                                else Color(0xFF5A7578)
                            )
                        }
                    } else {
                        Text(
                            text = "Waiting for transfer to start…",
                            fontSize = 13.sp,
                            color = Color(0xFF5A7578)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = TrailMeshColors.NatureGreenPrimary,
                        trackColor = Color(0xFFE2E8F0)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val cancelTransfer = transfer?.takeIf {
                outgoing &&
                    it.status != TransferStatus.COMPLETED &&
                    it.status != TransferStatus.FAILED
            }

            Button(
                onClick = {
                    if (cancelTransfer != null) {
                        viewModel.cancelImageTransfer(cancelTransfer.transferId)
                    } else {
                        onBackClick()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = if (cancelTransfer != null) TrailMeshColors.EmergencyRed
                    else TrailMeshColors.NatureGreenPrimary
                ),
                shape = TrailMeshShapes.ButtonPill,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (cancelTransfer != null) TrailMeshColors.EmergencyRed
                    else TrailMeshColors.NatureGreenPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (cancelTransfer != null) "Cancel transfer" else "Done",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun statusTitle(transfer: ImageTransfer?, outgoing: Boolean): String = when (transfer?.status) {
    null -> "Preparing photo…"
    TransferStatus.COMPLETED -> if (outgoing) "Photo delivered" else "Photo received"
    TransferStatus.FAILED -> "Transfer failed"
    TransferStatus.RETRYING -> "Retrying photo…"
    TransferStatus.INITIATED, TransferStatus.IN_PROGRESS ->
        if (outgoing) "Sending photo…" else "Receiving photo…"
}

private fun statusSubtitle(transfer: ImageTransfer?, outgoing: Boolean): String {
    val classic = transfer?.transport == TransferTransport.CLASSIC
    return when (transfer?.status) {
        null -> "Compressing for transfer"
        TransferStatus.COMPLETED -> when (transfer?.transport) {
            TransferTransport.CLASSIC -> "SHA-256 verified over Bluetooth Classic"
            TransferTransport.BLE -> "SHA-256 verified over BLE"
            TransferTransport.UNKNOWN, null -> "SHA-256 verified"
        }
        TransferStatus.FAILED -> transfer?.lastError ?: "The photo could not be delivered"
        TransferStatus.RETRYING -> "Waiting for a route to the receiver"
        TransferStatus.INITIATED, TransferStatus.IN_PROGRESS ->
            if (classic) {
                if (outgoing) "Sending bytes directly over Bluetooth Classic"
                else "Verifying photo received over Bluetooth Classic"
            } else {
                if (outgoing) "Sending MTU-safe chunks over BLE" else "Reassembling chunks over the mesh"
            }
    }
}

private fun doneBytes(transfer: ImageTransfer): Long {
    if (transfer.status == TransferStatus.COMPLETED) return transfer.totalBytes
    return transfer.bytesTransferred.coerceIn(0L, transfer.totalBytes)
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 KB"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

@Composable
private fun rememberTransferBitmap(path: String?): Bitmap? {
    val bitmap by produceState<Bitmap?>(initialValue = null, path) {
        value = if (path.isNullOrBlank() || !ImageStore.exists(path)) {
            null
        } else {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
        }
    }
    return bitmap
}
