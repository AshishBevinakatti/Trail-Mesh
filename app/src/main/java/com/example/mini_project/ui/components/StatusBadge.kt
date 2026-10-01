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

@Composable
fun ProximityBadge(proximity: ProximityLevel, modifier: Modifier = Modifier) {
    val (bgColor, textColor, label) = when (proximity) {
        ProximityLevel.NEAR -> Triple(Color(0xFFE8F5E9), Color(0xFF2E7D32), "NEAR (~10m)")
        ProximityLevel.MEDIUM -> Triple(Color(0xFFFFF9C4), Color(0xFFF57F17), "MEDIUM (~25m)")
        ProximityLevel.FAR -> Triple(Color(0xFFFFEBEE), Color(0xFFC62828), "FAR (>30m)")
        ProximityLevel.UNKNOWN -> Triple(Color(0xFFEEEEEE), Color(0xFF616161), "UNKNOWN")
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
        MessageStatus.QUEUED -> Triple(Color(0xFFEDE7F6), Color(0xFF512DA8), "QUEUED")
        MessageStatus.SENDING -> Triple(Color(0xFFE1F5FE), Color(0xFF0277BD), "SENDING")
        MessageStatus.FORWARDED -> Triple(Color(0xFFFFF3E0), Color(0xFFE65100), "FORWARDED (HOP-ACK)")
        MessageStatus.DELIVERED -> Triple(Color(0xFFE8F5E9), Color(0xFF2E7D32), "DELIVERED (E2E-ACK)")
        MessageStatus.FAILED -> Triple(Color(0xFFFFEBEE), Color(0xFFC62828), "FAILED")
        MessageStatus.RETRYING -> Triple(Color(0xFFFFFDE7), Color(0xFFF57F17), "RETRYING")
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
        PacketPriority.HIGH -> Triple(Color(0xFFFFEBEE), Color(0xFFC62828), "HIGH (SOS)")
        PacketPriority.MEDIUM -> Triple(Color(0xFFE3F2FD), Color(0xFF1565C0), "MEDIUM (TEXT)")
        PacketPriority.LOW -> Triple(Color(0xFFF3E5F5), Color(0xFF6A1B9A), "LOW (IMAGE)")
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
