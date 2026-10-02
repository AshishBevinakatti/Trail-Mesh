package com.example.mini_project.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val TrailMeshDarkColorScheme = darkColorScheme(
    primary = TrailMeshColors.NatureGreenPrimary,
    onPrimary = TrailMeshColors.BackgroundDark,
    primaryContainer = TrailMeshColors.SurfaceVariant,
    onPrimaryContainer = TrailMeshColors.MintLight,
    secondary = TrailMeshColors.MintSoft,
    onSecondary = TrailMeshColors.MintDarkText,
    secondaryContainer = TrailMeshColors.SurfaceCard,
    onSecondaryContainer = TrailMeshColors.TextPrimary,
    tertiary = TrailMeshColors.MountainBlue,
    onTertiary = Color.White,
    background = TrailMeshColors.BackgroundPrimary,
    onBackground = TrailMeshColors.TextPrimary,
    surface = TrailMeshColors.SurfaceDark,
    onSurface = TrailMeshColors.TextPrimary,
    surfaceVariant = TrailMeshColors.SurfaceCard,
    onSurfaceVariant = TrailMeshColors.TextSecondary,
    error = TrailMeshColors.EmergencyRed,
    onError = Color.White,
    errorContainer = TrailMeshColors.EmergencyBg,
    onErrorContainer = TrailMeshColors.EmergencyRedBright,
    outline = TrailMeshColors.BorderSubtle
)

private val TrailMeshLightColorScheme = lightColorScheme(
    primary = TrailMeshLightColors.Primary,
    onPrimary = Color.White,
    primaryContainer = TrailMeshColors.MintLight,
    onPrimaryContainer = TrailMeshColors.MintDarkText,
    secondary = TrailMeshColors.NatureGreenLight,
    onSecondary = Color.White,
    secondaryContainer = TrailMeshColors.CreamPrimary,
    onSecondaryContainer = TrailMeshLightColors.TextPrimary,
    tertiary = TrailMeshColors.MountainBlue,
    onTertiary = Color.White,
    background = TrailMeshLightColors.Background,
    onBackground = TrailMeshLightColors.TextPrimary,
    surface = TrailMeshLightColors.Surface,
    onSurface = TrailMeshLightColors.TextPrimary,
    surfaceVariant = TrailMeshLightColors.SurfaceVariant,
    onSurfaceVariant = TrailMeshLightColors.TextSecondary,
    error = TrailMeshColors.EmergencyRed,
    onError = Color.White,
    outline = TrailMeshLightColors.Border
)

@Composable
fun TrailMeshTheme(
    darkTheme: Boolean = true, // Default to deep forest dark theme from showcase
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> TrailMeshDarkColorScheme
        else -> TrailMeshLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

// Keep MiniprojectTheme alias for backwards compatibility
@Composable
fun MiniprojectTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    TrailMeshTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        content = content
    )
}