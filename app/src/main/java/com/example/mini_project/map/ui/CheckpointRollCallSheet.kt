package com.example.mini_project.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.CheckpointCheckIn
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.domain.model.TrekCheckpoint
import com.example.mini_project.ui.theme.TrailMeshColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HikerRollCallStatus(
    val peerId: String,
    val displayName: String,
    val location: SharedLocation?
)

@Composable
fun CheckpointRollCallSheet(
    checkpoint: TrekCheckpoint,
    checkIns: List<CheckpointCheckIn>,
    peers: List<Peer>,
    localNodeId: String,
    localDisplayName: String,
    myLocation: SharedLocation?,
    onClose: () -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit = {}
) {
    val checkedInIds = checkIns.map { it.hikerId }.toSet()

    // Hikers who have not checked in yet
    val allActiveHikers: List<HikerRollCallStatus> = (listOf(
        HikerRollCallStatus(
            peerId = localNodeId,
            displayName = "$localDisplayName (You)",
            location = myLocation
        )
    ) + peers.map {
        HikerRollCallStatus(
            peerId = it.peerId,
            displayName = it.displayName,
            location = it.location
        )
    }).distinctBy { it.peerId }

    val laggingHikers = allActiveHikers.filter { it.peerId !in checkedInIds }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.75f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.BackgroundElevated)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(TrailMeshColors.NatureGreenLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "CP ${checkpoint.sequenceNumber}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = checkpoint.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                        Text(
                            text = "Created by ${checkpoint.creatorName} • Radius: ${checkpoint.radiusMeters.toInt()}m",
                            fontSize = 11.sp,
                            color = TrailMeshColors.TextSecondary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onDelete(checkpoint.checkpointId) }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete Checkpoint",
                            tint = TrailMeshColors.EmergencyRed
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = TrailMeshColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Roll-Call Stats Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("PASSED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                        Text(
                            "${checkIns.size}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.NatureGreenLight
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(TrailMeshColors.BorderSubtle))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("STILL BEHIND", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                        Text(
                            "${laggingHikers.size}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (laggingHikers.isNotEmpty()) TrailMeshColors.Warning else TrailMeshColors.NatureGreenLight
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(TrailMeshColors.BorderSubtle))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("GROUP SIZE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrailMeshColors.TextMuted)
                        Text(
                            "${allActiveHikers.size}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Lists
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Section 1: Checked In Hikers
                item {
                    Text(
                        text = "CHECKED IN (${checkIns.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrailMeshColors.NatureGreenLight,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                items(checkIns) { checkIn ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.NatureGreenLight.copy(alpha = 0.12f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = TrailMeshColors.NatureGreenLight,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = checkIn.hikerName,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TrailMeshColors.TextPrimary
                                )
                            }
                            Text(
                                text = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(checkIn.checkedInAt)),
                                fontSize = 11.sp,
                                color = TrailMeshColors.TextSecondary
                            )
                        }
                    }
                }

                // Section 2: Lagging / Still Behind Hikers
                if (laggingHikers.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "STILL ON TRAIL (${laggingHikers.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.Warning,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    items(laggingHikers) { hiker ->
                        val distanceToCp = hiker.location?.let { loc ->
                            GeoDistance.haversineMeters(
                                loc.latitude,
                                loc.longitude,
                                checkpoint.latitude,
                                checkpoint.longitude
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = TrailMeshColors.Warning.copy(alpha = 0.12f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.HourglassTop,
                                        contentDescription = null,
                                        tint = TrailMeshColors.Warning,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = hiker.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TrailMeshColors.TextPrimary
                                    )
                                }
                                Text(
                                    text = if (distanceToCp != null)
                                        "${GeoDistance.formatDistance(distanceToCp)} behind"
                                    else
                                        "Searching fix...",
                                    fontSize = 11.sp,
                                    color = TrailMeshColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onClearAll,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.EmergencyRed.copy(alpha = 0.15f))
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = TrailMeshColors.EmergencyRed,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Erase All Checkpoints Data",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrailMeshColors.EmergencyRed
                )
            }
        }
    }
}
