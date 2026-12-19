package com.example.mini_project.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.ProximityLevel
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.FlareRed
import com.example.mini_project.ui.theme.FlareRedSoft
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmberDark
import com.example.mini_project.ui.theme.TrailAmberSoft

@Composable
fun ProximityBadge(proximity: ProximityLevel, modifier: Modifier = Modifier) {
    val (bgColor, textColor, label) = when (proximity) {
        ProximityLevel.NEAR -> Triple(AlpinePineSoft, AlpinePineDark, "NEARBY")
        ProximityLevel.MEDIUM -> Triple(TrailAmberSoft, TrailAmberDark, "MID-RANGE")
        ProximityLevel.FAR -> Triple(FlareRedSoft, FlareRed, "DISTANT")
        ProximityLevel.UNKNOWN -> Triple(SlateGraniteLight, SlateGraniteMuted, "SIGNAL UNKNOWN")
    }

    Box(
        modifier = modifier
            .background(bgColor, shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun MessageStatusBadge(status: MessageStatus, modifier: Modifier = Modifier) {
    val (bgColor, textColor, label) = when (status) {
        MessageStatus.QUEUED -> Triple(SlateGraniteLight, SlateGraniteMuted, "SAVED (OFFLINE)")
        MessageStatus.SENDING -> Triple(TrailAmberSoft, TrailAmberDark, "SENDING...")
        MessageStatus.FORWARDED -> Triple(TrailAmberSoft, TrailAmberDark, "HOPPING (RELAY)")
        MessageStatus.BROADCAST_UNCONFIRMED -> Triple(TrailAmberSoft, TrailAmberDark, "UNCONFIRMED")
        MessageStatus.DELIVERED -> Triple(AlpinePineSoft, AlpinePineDark, "DELIVERED ✓")
        MessageStatus.FAILED -> Triple(FlareRedSoft, FlareRed, "UNDELIVERED")
        MessageStatus.RETRYING -> Triple(TrailAmberSoft, TrailAmberDark, "RETRYING...")
    }

    Box(
        modifier = modifier
            .background(bgColor, shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun PriorityBadge(priority: PacketPriority, modifier: Modifier = Modifier) {
    val (bgColor, textColor, label) = when (priority) {
        PacketPriority.HIGH -> Triple(FlareRedSoft, FlareRed, "EMERGENCY SOS")
        PacketPriority.MEDIUM -> Triple(AlpinePineSoft, AlpinePineDark, "TRAIL CHAT")
        PacketPriority.LOW -> Triple(SlateGraniteLight, SlateGraniteMuted, "PHOTO PACKET")
    }

    Box(
        modifier = modifier
            .background(bgColor, shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

