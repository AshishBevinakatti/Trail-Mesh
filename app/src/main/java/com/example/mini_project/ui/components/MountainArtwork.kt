package com.example.mini_project.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mini_project.ui.theme.TrailMeshColors

@Composable
fun MountainBanner(
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    sunsetStyle: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Sky gradient
            val skyGradient = if (sunsetStyle) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF4A261),
                        Color(0xFFE76F51),
                        Color(0xFF264653)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF14343A),
                        Color(0xFF0F262B),
                        Color(0xFF071A1F)
                    )
                )
            }
            drawRect(brush = skyGradient)

            // Distant mountain ridge (layer 1)
            val distantPath = Path().apply {
                moveTo(0f, h * 0.7f)
                lineTo(w * 0.2f, h * 0.45f)
                lineTo(w * 0.35f, h * 0.55f)
                lineTo(w * 0.55f, h * 0.38f)
                lineTo(w * 0.75f, h * 0.52f)
                lineTo(w, h * 0.42f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = distantPath,
                color = if (sunsetStyle) Color(0xFF6B4247).copy(alpha = 0.7f) else Color(0xFF1E3F45).copy(alpha = 0.5f)
            )

            // Middle mountain ridge (layer 2)
            val middlePath = Path().apply {
                moveTo(0f, h * 0.65f)
                lineTo(w * 0.15f, h * 0.72f)
                lineTo(w * 0.4f, h * 0.50f)
                lineTo(w * 0.65f, h * 0.65f)
                lineTo(w * 0.85f, h * 0.48f)
                lineTo(w, h * 0.62f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = middlePath,
                color = if (sunsetStyle) Color(0xFF3E2723).copy(alpha = 0.85f) else Color(0xFF143036).copy(alpha = 0.8f)
            )

            // Foreground pine trees silhouette (layer 3)
            val fgPath = Path().apply {
                moveTo(0f, h * 0.78f)
                lineTo(w * 0.1f, h * 0.75f)
                lineTo(w * 0.25f, h * 0.82f)
                lineTo(w * 0.45f, h * 0.72f)
                lineTo(w * 0.7f, h * 0.80f)
                lineTo(w * 0.9f, h * 0.74f)
                lineTo(w, h * 0.79f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = fgPath,
                color = if (sunsetStyle) Color(0xFF1B1214) else Color(0xFF0B1F24)
            )
        }
    }
}

@Composable
fun SplashMountainBackdrop(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Rich twilight mountain sunrise gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF5A2A38),
                    Color(0xFFC85A32),
                    Color(0xFFF4A261),
                    Color(0xFFE9C46A),
                    Color(0xFF264653),
                    Color(0xFF071A1F)
                )
            )
        )

        // Glowing sunrise orb
        drawCircle(
            color = Color(0xFFFFF3B0).copy(alpha = 0.9f),
            radius = w * 0.12f,
            center = Offset(w * 0.25f, h * 0.16f)
        )

        // Distant majestic jagged peaks
        val peak1 = Path().apply {
            moveTo(0f, h * 0.45f)
            lineTo(w * 0.25f, h * 0.25f)
            lineTo(w * 0.5f, h * 0.42f)
            lineTo(w * 0.78f, h * 0.22f)
            lineTo(w, h * 0.38f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(peak1, Color(0xFF4A252D).copy(alpha = 0.75f))

        // Mid-range mountain valley
        val peak2 = Path().apply {
            moveTo(0f, h * 0.42f)
            lineTo(w * 0.35f, h * 0.52f)
            lineTo(w * 0.6f, h * 0.38f)
            lineTo(w * 0.9f, h * 0.54f)
            lineTo(w, h * 0.48f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(peak2, Color(0xFF281C24).copy(alpha = 0.85f))

        // Foreground rocky plateau with hikers silhouette
        val plateau = Path().apply {
            moveTo(0f, h * 0.65f)
            lineTo(w * 0.35f, h * 0.58f)
            lineTo(w * 0.65f, h * 0.68f)
            lineTo(w, h * 0.60f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(plateau, Color(0xFF0B1417))

        // Hikers silhouette on plateau
        val hikerCenter = Offset(w * 0.3f, h * 0.57f)
        drawCircle(Color(0xFF060D0F), radius = 10f, center = hikerCenter.copy(y = hikerCenter.y - 48f))
        // Torso & backpack
        drawRect(Color(0xFF060D0F), topLeft = Offset(hikerCenter.x - 12f, hikerCenter.y - 40f), size = androidx.compose.ui.geometry.Size(24f, 32f))
        // Walking stick
        drawLine(Color(0xFF060D0F), start = Offset(hikerCenter.x + 16f, hikerCenter.y - 36f), end = Offset(hikerCenter.x + 20f, hikerCenter.y), strokeWidth = 3f)

        // Second hiker companion silhouette
        val hiker2Center = Offset(w * 0.36f, h * 0.575f)
        drawCircle(Color(0xFF060D0F), radius = 9f, center = hiker2Center.copy(y = hiker2Center.y - 44f))
        drawRect(Color(0xFF060D0F), topLeft = Offset(hiker2Center.x - 10f, hiker2Center.y - 36f), size = androidx.compose.ui.geometry.Size(20f, 28f))
    }
}
