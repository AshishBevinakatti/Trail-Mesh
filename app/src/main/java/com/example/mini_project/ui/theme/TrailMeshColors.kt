package com.example.mini_project.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ==========================================
// TrailMesh Master Color System (Nature Inspired)
// Based directly on the Visual Showcase Reference
// ==========================================

object TrailMeshColors {
    // Primary Backgrounds (Deep Forest / Midnight Navy)
    val BackgroundDark = Color(0xFF071A1F)
    val BackgroundPrimary = Color(0xFF0B2226)
    val BackgroundElevated = Color(0xFF102B30)

    // Secondary Surfaces & Cards
    val SurfaceDark = Color(0xFF14343A)
    val SurfaceCard = Color(0xFF193D42)
    val SurfaceVariant = Color(0xFF21484C)

    // Primary Nature Greens
    val NatureGreenPrimary = Color(0xFF2FA66A)
    val NatureGreenLight = Color(0xFF39B878)
    val NatureGreenGlow = Color(0xFF48C774)

    // Soft Mint & Pastel Green (Buttons, Active Highlights, Outgoing Chat)
    val MintSoft = Color(0xFFC9F3C7)
    val MintLight = Color(0xFFDDF7D7)
    val MintDarkText = Color(0xFF0B3821)

    // Light Cream & Off-White (Primary Content, High-Contrast Cards, Incoming Chat)
    val CreamPrimary = Color(0xFFF5F1E7)
    val CreamWhite = Color(0xFFFFFDF5)
    val CreamCard = Color(0xFFFFFFFF)

    // Mountain Blue (Information, Radar Nodes, Coordinates)
    val MountainBlue = Color(0xFF4D7EA8)
    val MountainBlueLight = Color(0xFF6B9BC1)

    // Warm Sunrise & Amber (Waypoint, Relay Links, Standby Warnings)
    val SunriseWarm = Color(0xFFF4B860)
    val SunriseAmber = Color(0xFFE58B45)
    val Warning = Color(0xFFF4A62A)

    // Emergency Distress & High Priority SOS
    val EmergencyRed = Color(0xFFE63946)
    val EmergencyRedBright = Color(0xFFFF4D5A)
    val EmergencyGlow = Color(0x66E63946)
    val EmergencyBg = Color(0xFF2E1014)

    // Text & Content Hierarchy
    val TextPrimary = Color(0xFFF5F7F4)
    val TextSecondary = Color(0xFFA8BCBA)
    val TextMuted = Color(0xFF708887)
    val TextDark = Color(0xFF132225)

    // Borders & Dividers
    val BorderSubtle = Color(0xFF3C5A5D)
    val BorderDark = Color(0xFF1E4348)
    val BorderLight = Color(0xFFE2E8F0)

    // Status Indicators
    val StatusOnline = Color(0xFF39B878)
    val StatusAway = Color(0xFFF4A62A)
    val StatusOffline = Color(0xFF708887)
    val StatusRelay = Color(0xFFE58B45)
}

// Light theme color palette mapping for dual-mode support
object TrailMeshLightColors {
    val Background = Color(0xFFF5F7F4)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceVariant = Color(0xFFEAF1EC)
    val Primary = Color(0xFF2FA66A)
    val TextPrimary = Color(0xFF0B2226)
    val TextSecondary = Color(0xFF426063)
    val TextMuted = Color(0xFF708887)
    val Border = Color(0xFFD3E0D8)
}
