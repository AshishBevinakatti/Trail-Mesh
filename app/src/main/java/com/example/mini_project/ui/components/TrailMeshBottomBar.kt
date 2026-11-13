package com.example.mini_project.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.theme.TrailMeshColors

enum class BottomBarTab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Terrain),
    GROUP("Group", Icons.Default.Groups),
    MAP("Map", Icons.Default.Hub),
    HIKERS("Hikers", Icons.Default.NearMe),
    MORE("More", Icons.Default.MoreHoriz)
}

@Composable
fun TrailMeshBottomBar(
    currentRoute: String?,
    onTabSelected: (BottomBarTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedTab = when {
        currentRoute == "home" -> BottomBarTab.HOME
        currentRoute == "trek_dashboard" || currentRoute == "create_trek" || currentRoute == "join_trek" -> BottomBarTab.GROUP
        currentRoute == "topology" -> BottomBarTab.MAP
        currentRoute == "nearby_peers" -> BottomBarTab.HIKERS
        currentRoute == "settings" || currentRoute == "profile" || currentRoute == "notifications" || currentRoute == "diagnostics" -> BottomBarTab.MORE
        else -> BottomBarTab.HOME
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(androidx.compose.material3.MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomBarTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab

                Box(
                    modifier = Modifier
                        .clickable { onTabSelected(tab) }
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(TrailMeshColors.MintSoft, shape = RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            } else {
                                Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            tint = if (isSelected) TrailMeshColors.MintDarkText else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = tab.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrailMeshColors.MintDarkText
                            )
                        }
                    }
                }
            }
        }
    }
}
