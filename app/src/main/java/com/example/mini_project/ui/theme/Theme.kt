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

private val DarkColorScheme = darkColorScheme(
    primary = AlpinePineLight,
    onPrimary = SlateGraniteDark,
    primaryContainer = AlpinePineDark,
    onPrimaryContainer = AlpinePineSoft,
    secondary = TrailAmberLight,
    onSecondary = SlateGraniteDark,
    secondaryContainer = TrailAmberDark,
    onSecondaryContainer = TrailAmberSoft,
    tertiary = AlpinePineMedium,
    background = SlateGraniteDark,
    surface = SlateGranite,
    surfaceVariant = SlateGraniteMedium,
    onBackground = MountainSnowBackground,
    onSurface = MountainSnowBackground,
    onSurfaceVariant = MountainBorder,
    error = FlareRed,
    errorContainer = FlareRedDark,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = AlpinePinePrimary,
    onPrimary = Color.White,
    primaryContainer = AlpinePineSoft,
    onPrimaryContainer = AlpinePineDark,
    secondary = TrailAmber,
    onSecondary = Color.White,
    secondaryContainer = TrailAmberSoft,
    onSecondaryContainer = TrailAmberDark,
    tertiary = AlpinePineMedium,
    background = MountainSnowBackground,
    surface = MountainSurface,
    surfaceVariant = MountainSurfaceVariant,
    onBackground = SlateGranite,
    onSurface = SlateGranite,
    onSurfaceVariant = SlateGraniteMedium,
    error = FlareRed,
    errorContainer = FlareRedSoft,
    onError = Color.White,
    outline = MountainBorder
)

@Composable
fun MiniprojectTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Default to false so TrailMesh's handcrafted Alpine theme displays consistently
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}