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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.mini_project.R
import com.example.mini_project.domain.model.TrekPrivacy
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun CreateTrekScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onTrekCreated: () -> Unit
) {
    var trekName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isInviteOnly by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.CreamPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Create a New Trek",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scenic photo header
            Card(
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_create_trek),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                )
            }

            // Input Form Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0).copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Field 1: Trek Name
                    Column {
                        Text(
                            text = "Trek Name",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5A7578)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = trekName,
                            onValueChange = {
                                trekName = it
                                errorMessage = null
                            },
                            placeholder = { Text("e.g. Kudremukh Trek", color = Color(0xFF8A9A9B)) },
                            singleLine = true,
                            shape = TrailMeshShapes.CardSmall,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TrailMeshColors.NatureGreenPrimary,
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedTextColor = TrailMeshColors.TextDark,
                                unfocusedTextColor = TrailMeshColors.TextDark,
                                focusedContainerColor = TrailMeshColors.CreamPrimary,
                                unfocusedContainerColor = TrailMeshColors.CreamPrimary
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            isError = errorMessage != null
                        )
                    }

                    // Field 2: Description (optional)
                    Column {
                        Text(
                            text = "Description (optional)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5A7578)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            placeholder = { Text("e.g. Weekend trek group", color = Color(0xFF8A9A9B)) },
                            singleLine = true,
                            shape = TrailMeshShapes.CardSmall,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TrailMeshColors.NatureGreenPrimary,
                                unfocusedBorderColor = Color(0xFFE2E8F0),
                                focusedTextColor = TrailMeshColors.TextDark,
                                unfocusedTextColor = TrailMeshColors.TextDark,
                                focusedContainerColor = TrailMeshColors.CreamPrimary,
                                unfocusedContainerColor = TrailMeshColors.CreamPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Field 3: Privacy
                    Column {
                        Text(
                            text = "Privacy",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5A7578)
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        // Option 1: Invite only
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isInviteOnly = true }
                                .background(
                                    if (isInviteOnly) TrailMeshColors.MintSoft else Color.Transparent,
                                    shape = TrailMeshShapes.CardSmall
                                )
                                .border(
                                    1.dp,
                                    if (isInviteOnly) TrailMeshColors.NatureGreenPrimary else Color(0xFFE2E8F0),
                                    shape = TrailMeshShapes.CardSmall
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (isInviteOnly) TrailMeshColors.NatureGreenPrimary else Color(0xFF8A9A9B),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Invite only",
                                fontSize = 14.sp,
                                fontWeight = if (isInviteOnly) FontWeight.Bold else FontWeight.Normal,
                                color = if (isInviteOnly) TrailMeshColors.TextDark else Color(0xFF5A7578),
                                modifier = Modifier.weight(1f)
                            )
                            if (isInviteOnly) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = TrailMeshColors.NatureGreenPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Option 2: Open to nearby hikers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isInviteOnly = false }
                                .background(
                                    if (!isInviteOnly) TrailMeshColors.MintSoft else Color.Transparent,
                                    shape = TrailMeshShapes.CardSmall
                                )
                                .border(
                                    1.dp,
                                    if (!isInviteOnly) TrailMeshColors.NatureGreenPrimary else Color(0xFFE2E8F0),
                                    shape = TrailMeshShapes.CardSmall
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = if (!isInviteOnly) TrailMeshColors.NatureGreenPrimary else Color(0xFF8A9A9B),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Open to nearby hikers",
                                fontSize = 14.sp,
                                fontWeight = if (!isInviteOnly) FontWeight.Bold else FontWeight.Normal,
                                color = if (!isInviteOnly) TrailMeshColors.TextDark else Color(0xFF5A7578),
                                modifier = Modifier.weight(1f)
                            )
                            if (!isInviteOnly) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = TrailMeshColors.NatureGreenPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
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
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Primary CTA: Create Trek
            Button(
                onClick = {
                    if (trekName.isBlank()) {
                        errorMessage = "Please enter a valid trek name."
                    } else {
                        viewModel.createTrek(
                            name = trekName.trim(),
                            description = description.trim(),
                            privacy = if (isInviteOnly) TrekPrivacy.INVITE_ONLY else TrekPrivacy.OPEN
                        )
                        onTrekCreated()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrailMeshColors.NatureGreenPrimary,
                    contentColor = Color.White
                ),
                shape = TrailMeshShapes.ButtonPill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Create Trek",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
