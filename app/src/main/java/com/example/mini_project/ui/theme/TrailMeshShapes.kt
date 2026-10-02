package com.example.mini_project.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object TrailMeshShapes {
    // Primary large cards (Main trek card, Canvas containers, Hero cards)
    val CardLarge = RoundedCornerShape(24.dp)
    
    // Medium secondary cards (Quick action cards, Member items, Message bubbles)
    val CardMedium = RoundedCornerShape(18.dp)
    
    // Small cards & inner containers (Status tags, Timeline nodes, Text fields)
    val CardSmall = RoundedCornerShape(12.dp)

    // Action Buttons
    val ButtonPrimary = RoundedCornerShape(16.dp)
    val ButtonPill = RoundedCornerShape(50.dp) // For primary showcase CTAs: "Get Started →", "Join Trek", etc.

    // Status Chips and Badges
    val ChipPill = RoundedCornerShape(50.dp)
    val Tag = RoundedCornerShape(8.dp)
}
