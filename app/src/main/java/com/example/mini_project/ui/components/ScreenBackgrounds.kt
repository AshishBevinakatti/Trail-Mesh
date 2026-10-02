package com.example.mini_project.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/**
 * Full-bleed photographic background with an optional readability scrim.
 * Scrim goes from [scrim] at the top to transparent, so greeting text and
 * status bars stay legible over bright photos.
 */
@Composable
fun PhotoBackground(
    @DrawableRes imageRes: Int,
    modifier: Modifier = Modifier,
    topScrim: Color = Color.Black.copy(alpha = 0.35f),
    bottomScrim: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = imageRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        if (topScrim != Color.Transparent || bottomScrim != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(topScrim, Color.Transparent, bottomScrim)))
            )
        }
        content()
    }
}
