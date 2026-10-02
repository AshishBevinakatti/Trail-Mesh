package com.example.mini_project.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.theme.TrailMeshColors

@Composable
fun TrailMeshLogoEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Outer mountain peak (Bold green)
        val outerPeak = Path().apply {
            moveTo(w * 0.15f, h * 0.85f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.85f, h * 0.85f)
        }
        drawPath(
            path = outerPeak,
            color = TrailMeshColors.NatureGreenLight,
            style = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Inner ridge peak (Soft mint)
        val innerPeak = Path().apply {
            moveTo(w * 0.35f, h * 0.85f)
            lineTo(w * 0.55f, h * 0.45f)
            lineTo(w * 0.75f, h * 0.85f)
        }
        drawPath(
            path = innerPeak,
            color = TrailMeshColors.MintSoft,
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Mesh connection line across base
        drawLine(
            color = TrailMeshColors.NatureGreenPrimary,
            start = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.85f),
            end = androidx.compose.ui.geometry.Offset(w * 0.82f, h * 0.85f),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TrailMeshBrandHeader(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrailMeshLogoEmblem(size = 32.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "TrailMesh",
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = TrailMeshColors.TextPrimary,
            letterSpacing = 0.5.sp
        )
    }
}
