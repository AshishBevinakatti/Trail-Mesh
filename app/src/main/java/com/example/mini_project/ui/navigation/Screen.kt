package com.example.mini_project.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector? = null) {
    object Home : Screen("home", "Trail", Icons.Default.Terrain)
    object CreateTrek : Screen("create_trek", "Create Trek")
    object JoinTrek : Screen("join_trek", "Join Trek")
    object TrekDashboard : Screen("trek_dashboard", "Group", Icons.Default.Group)
    object NearbyPeers : Screen("nearby_peers", "Hikers", Icons.Default.NearMe)
    object Chat : Screen("chat/{peerId}", "Trail Chat", Icons.AutoMirrored.Filled.Chat) {
        fun createRoute(peerId: String) = "chat/$peerId"
    }
    object Sos : Screen("sos", "SOS Flare", Icons.Default.Warning)
    object Topology : Screen("topology", "Trail Map", Icons.Default.Hub)
    object RouteToFriend : Screen("route_to_friend", "Route to Friend", Icons.Default.Route)
    object TransferDetails : Screen("transfer_details/{transferId}", "Transfer Details") {
        fun createRoute(transferId: String) = "transfer_details/$transferId"
    }
    object Permissions : Screen("permissions", "Permissions & Setup", Icons.Default.Security)
    object Diagnostics : Screen("diagnostics", "Diagnostics & Radio", Icons.Default.BugReport)

    companion object {
        val bottomNavItems = listOf(
            Home,
            TrekDashboard,
            NearbyPeers,
            Topology,
            Sos
        )
    }
}
