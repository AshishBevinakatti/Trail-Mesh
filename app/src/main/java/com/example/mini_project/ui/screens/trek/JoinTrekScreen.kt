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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.mini_project.security.TrekInvites
import com.example.mini_project.R
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun JoinTrekScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onTrekJoined: () -> Unit
) {
    val context = LocalContext.current
    var trekIdInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }

    val peers by viewModel.peers.collectAsState()
    val discoveredTrek = peers.firstOrNull { it.trekId != null }

    if (showQrScanner) {
        QrScannerDialog(
            onDismissRequest = { showQrScanner = false },
            onQrScanned = { payload ->
                trekIdInput = payload
                errorMessage = null
                val parsed = TrekInvites.parse(payload)
                if (parsed != null) {
                    Toast.makeText(
                        context,
                        "Scanned Trek ID: ${parsed.trekId}",
                        Toast.LENGTH_SHORT
                    ).show()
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
            title = "Join a Trek",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scenic Mountain Illustration Header
            Card(
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_join_trek),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )
            }

            // Input Section: Enter Trek ID
            Column {
                Text(
                    text = "Enter a Trek ID or scan QR",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF5A7578)
                )
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = trekIdInput,
                    onValueChange = {
                        trekIdInput = it
                        errorMessage = null
                    },
                    trailingIcon = {
                        IconButton(onClick = { showQrScanner = true }) {
                            Icon(
                                imageVector = Icons.Default.QrCode,
                                contentDescription = "Scan QR",
                                tint = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                    },
                    singleLine = true,
                    shape = TrailMeshShapes.CardMedium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TrailMeshColors.NatureGreenPrimary,
                        unfocusedBorderColor = Color(0xFFE2E8F0),
                        focusedTextColor = TrailMeshColors.TextDark,
                        unfocusedTextColor = TrailMeshColors.TextDark,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Scan QR Code Box Area
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Or scan QR code",
                    fontSize = 12.sp,
                    color = Color(0xFF8A9A9B)
                )
                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .background(Color.White, shape = TrailMeshShapes.CardMedium)
                        .border(1.5.dp, Color(0xFFE2E8F0), shape = TrailMeshShapes.CardMedium)
                        .clickable { showQrScanner = true },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "QR Scanner",
                            tint = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap to scan",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF5A7578)
                        )
                    }
                }
            }

            // Discovered / Preview Trek Card (Shown when a nearby peer advertises a trek)
            if (discoveredTrek != null && !discoveredTrek.trekId.isNullOrBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            trekIdInput = discoveredTrek.trekId ?: ""
                        },
                    shape = TrailMeshShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = TrailMeshColors.CreamWhite)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Leader avatar
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(TrailMeshColors.MintSoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = discoveredTrek.displayName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = TrailMeshColors.MintSoft
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${discoveredTrek.displayName}'s Trek",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Text(
                                text = "Discovered via ${discoveredTrek.displayName}",
                                fontSize = 12.sp,
                                color = Color(0xFF5A7578)
                            )
                            Text(
                                text = "Code: ${discoveredTrek.trekId}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage ?: "",
                    color = TrailMeshColors.EmergencyRedBright,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Primary Button: Join Trek (Soft mint pill)
            Button(
                onClick = {
                    if (trekIdInput.isBlank()) {
                        errorMessage = "Please enter a valid Trek ID."
                    } else {
                        val trekName = if (discoveredTrek != null && discoveredTrek.trekId.equals(trekIdInput.trim(), ignoreCase = true)) {
                            "${discoveredTrek.displayName}'s Trek"
                        } else {
                            null
                        }
                        val error = viewModel.joinTrek(trekIdInput.trim(), trekName)
                        if (error != null) {
                            errorMessage = error
                        } else {
                            onTrekJoined()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrailMeshColors.MintSoft,
                    contentColor = TrailMeshColors.MintDarkText
                ),
                shape = TrailMeshShapes.ButtonPill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Group,
                    contentDescription = null,
                    tint = TrailMeshColors.MintDarkText,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Join Trek",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.MintDarkText
                )
            }
        }
    }
}
