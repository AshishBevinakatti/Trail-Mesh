package com.example.mini_project.ui.screens.diagnostics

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun MessageDetailsScreen(
    viewModel: MainViewModel,
    messageId: String = "#8f3a2c1e",
    onBackClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Message Details",
            onBackClick = onBackClick
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // White Diagnostics Timeline Card (Screen 12 design)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = TrailMeshShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.CreamWhite)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    // Header with green check circle
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(TrailMeshColors.MintSoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = TrailMeshColors.NatureGreenPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Text(
                                text = "Camp location",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = TrailMeshColors.TextDark
                            )
                            Text(
                                text = "To: Neha",
                                fontSize = 12.sp,
                                color = Color(0xFF5A7578)
                            )
                            Text(
                                text = "ID: $messageId",
                                fontSize = 11.sp,
                                color = Color(0xFF708887)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Step 1: Queued (Amber / red warning)
                    DiagnosticStepItem(
                        title = "Queued",
                        timestamp = "8:10 AM",
                        subtitle = "No route available",
                        subtitleColor = TrailMeshColors.EmergencyRed,
                        dotColor = TrailMeshColors.SunriseWarm,
                        isLast = false
                    )

                    // Step 2: Forwarded to Rahul (Blue)
                    DiagnosticStepItem(
                        title = "Forwarded to Rahul",
                        timestamp = "8:15 AM",
                        subtitle = "Hop 1 ACK received",
                        subtitleColor = TrailMeshColors.NatureGreenPrimary,
                        dotColor = TrailMeshColors.MountainBlueLight,
                        isLast = false
                    )

                    // Step 3: Forwarded to Sam (Green check)
                    DiagnosticStepItem(
                        title = "Forwarded to Sam",
                        timestamp = "8:18 AM",
                        subtitle = "Hop 2 ACK received",
                        subtitleColor = TrailMeshColors.NatureGreenPrimary,
                        dotColor = TrailMeshColors.NatureGreenLight,
                        isLast = false
                    )

                    // Step 4: Delivered to Neha (Green check)
                    DiagnosticStepItem(
                        title = "Delivered to Neha",
                        timestamp = "8:21 AM",
                        subtitle = "End-to-End Delivery Confirmed",
                        subtitleColor = TrailMeshColors.NatureGreenPrimary,
                        dotColor = TrailMeshColors.NatureGreenPrimary,
                        isLast = true
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Action Button: Retry Delivery (Screen 12 design)
                    Button(
                        onClick = { /* Refresh or resend packet */ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.CreamPrimary,
                            contentColor = TrailMeshColors.TextDark
                        ),
                        shape = TrailMeshShapes.ButtonPill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = TrailMeshColors.TextDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Retry Delivery",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticStepItem(
    title: String,
    timestamp: String,
    subtitle: String,
    subtitleColor: Color,
    dotColor: Color,
    isLast: Boolean
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .background(dotColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )

            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(42.dp)
                        .background(Color(0xFFCBD5E1))
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = TrailMeshColors.TextDark
                )
                Text(
                    text = timestamp,
                    fontSize = 11.sp,
                    color = Color(0xFF708887)
                )
            }
            Text(
                text = subtitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = subtitleColor
            )
        }
    }
}
