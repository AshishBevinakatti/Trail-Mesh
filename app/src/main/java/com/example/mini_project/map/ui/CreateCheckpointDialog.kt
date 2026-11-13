package com.example.mini_project.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.ui.theme.TrailMeshColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCheckpointDialog(
    currentLocation: SharedLocation,
    nextSequence: Int,
    onDismiss: () -> Unit,
    onConfirm: (name: String, radiusMeters: Float) -> Unit
) {
    var checkpointName by remember { mutableStateOf("Checkpoint #$nextSequence") }
    var radiusMeters by remember { mutableFloatStateOf(20f) }

    val presets = listOf(
        "💧 Water Stream",
        "🌲 Rest Stop",
        "🏔️ Viewpoint",
        "⚠️ Trail Fork",
        "🧗 Steep Ascent",
        "🏕️ Base Camp",
        "🚩 Summit"
    )

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.BackgroundElevated)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(TrailMeshColors.NatureGreenLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Flag,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Mark Trail Checkpoint",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                        Text(
                            text = "Broadcasts to all hikers in your mesh group",
                            fontSize = 11.sp,
                            color = TrailMeshColors.TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // GPS Location Details
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("COORDINATES", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                            Text(
                                "${String.format(Locale.US, "%.5f", currentLocation.latitude)}, ${String.format(Locale.US, "%.5f", currentLocation.longitude)}",
                                fontSize = 11.sp,
                                color = TrailMeshColors.TextPrimary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("ACCURACY", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                            Text(
                                "±${currentLocation.accuracyMeters.toInt()}m",
                                fontSize = 11.sp,
                                color = TrailMeshColors.NatureGreenLight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Presets
                Text(
                    "QUICK PRESETS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextMuted,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .background(TrailMeshColors.SurfaceCard, RoundedCornerShape(6.dp))
                                .clickable { checkpointName = preset }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(preset, fontSize = 11.sp, color = TrailMeshColors.TextPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = checkpointName,
                    onValueChange = { checkpointName = it },
                    label = { Text("Checkpoint Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Detection Radius Selector
                Text(
                    "DETECTION RADIUS: ${radiusMeters.toInt()}m",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.TextMuted,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15f, 20f, 30f, 50f).forEach { r ->
                        val isSelected = radiusMeters == r
                        Button(
                            onClick = { radiusMeters = r },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) TrailMeshColors.NatureGreenLight else TrailMeshColors.SurfaceCard,
                                contentColor = if (isSelected) Color.White else TrailMeshColors.TextPrimary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("${r.toInt()}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = TrailMeshColors.TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(checkpointName, radiusMeters) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrailMeshColors.NatureGreenPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Drop Checkpoint")
                    }
                }
            }
        }
    }
}
