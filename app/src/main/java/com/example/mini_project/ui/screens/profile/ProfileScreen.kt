package com.example.mini_project.ui.screens.profile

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.mini_project.ui.MainViewModel
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.mini_project.R
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.TransferStatus
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {}
) {
    val localDisplayName by viewModel.userPreferences.displayNameFlow.collectAsState()
    val localNodeId by viewModel.userPreferences.nodeIdFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val peers by viewModel.peers.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val transfers by viewModel.transfers.collectAsState()

    var showEditDialog by remember { mutableStateOf(false) }
    var editNameInput by remember { mutableStateOf(localDisplayName) }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = {
                Text(
                    text = "Edit Profile Name",
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextDark
                )
            },
            text = {
                OutlinedTextField(
                    value = editNameInput,
                    onValueChange = { editNameInput = it },
                    label = { Text("Trail Display Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TrailMeshColors.NatureGreenPrimary,
                        unfocusedBorderColor = Color(0xFFE2E8F0),
                        focusedTextColor = TrailMeshColors.TextDark,
                        unfocusedTextColor = TrailMeshColors.TextDark
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editNameInput.isNotBlank()) {
                            viewModel.setDisplayName(editNameInput.trim())
                            showEditDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.NatureGreenPrimary)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = Color(0xFF5A7578))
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
            title = "My Profile",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Scenic Sunset Mountain Header Banner (Screen 14 design)
            Card(
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_profile),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )
            }

            // Avatar & Name Card
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .background(TrailMeshColors.MintSoft, CircleShape)
                    .border(2.dp, TrailMeshColors.NatureGreenPrimary, CircleShape)
                    .clickable {
                        editNameInput = localDisplayName
                        showEditDialog = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = localDisplayName.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    color = TrailMeshColors.NatureGreenPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.clickable {
                    editNameInput = localDisplayName
                    showEditDialog = true
                }
            ) {
                Text(
                    text = localDisplayName,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextDark
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Name",
                    tint = TrailMeshColors.NatureGreenPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = "Trekker-${localNodeId.removePrefix("TM-").takeLast(3).uppercase()} • ${activeTrekName ?: "Solo Trekker"}",
                fontSize = 13.sp,
                color = Color(0xFF5A7578)
            )

            Spacer(modifier = Modifier.height(8.dp))

            val completedImagesCount = transfers.count { it.status == TransferStatus.COMPLETED }
            val uptimeMillis = android.os.SystemClock.elapsedRealtime()
            val uptimeHours = java.util.concurrent.TimeUnit.MILLISECONDS.toHours(uptimeMillis)
            val uptimeMins = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(uptimeMillis) % 60
            val uptimeDisplay = if (uptimeHours > 0) "${uptimeHours}h ${uptimeMins}m" else "${uptimeMins}m"

            // 2x2 Stats Grid (Screen 14 design)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileStatCard(
                        title = "Messages",
                        value = "${messages.size}",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileStatCard(
                        title = "Images",
                        value = "$completedImagesCount",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val hikersMetCount = peers.count { !viewModel.peerManager.isSelfNode(it.peerId) }
                    ProfileStatCard(
                        title = "Hikers Met",
                        value = "$hikersMetCount",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileStatCard(
                        title = "Uptime",
                        value = uptimeDisplay,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Primary Button: Edit Profile (Soft mint pill)
            Button(
                onClick = {
                    editNameInput = localDisplayName
                    showEditDialog = true
                },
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
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = TrailMeshColors.MintDarkText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Edit Profile",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.MintDarkText
                )
            }
        }
    }
}

@Composable
private fun ProfileStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                color = Color(0xFF5A7578)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TrailMeshColors.TextDark
            )
        }
    }
}
