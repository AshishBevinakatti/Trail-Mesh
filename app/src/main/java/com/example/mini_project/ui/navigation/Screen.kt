package com.example.mini_project.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector? = null) {
    object Splash : Screen("splash", "Splash")
    object Home : Screen("home", "Home", Icons.Default.Terrain)
    object CreateTrek : Screen("create_trek", "Create Trek")
    object JoinTrek : Screen("join_trek", "Join Trek")
    object TrekDashboard : Screen("trek_dashboard", "Group", Icons.Default.Groups)
    object MyTreks : Screen("my_treks", "My Treks", Icons.Default.Terrain)
    object NearbyPeers : Screen("nearby_peers", "Hikers", Icons.Default.NearMe)
    object Topology : Screen("topology", "Map", Icons.Default.Hub)
    object Chats : Screen("chats", "Chats", Icons.AutoMirrored.Filled.Chat)
    object Chat : Screen("chat/{trekId}/{peerId}", "Trail Chat", Icons.AutoMirrored.Filled.Chat) {
        fun createRoute(peerId: String, trekId: String? = null) =
            "chat/${trekId?.takeIf { it.isNotBlank() } ?: "general"}/$peerId"
    }
    object ImageTransfer : Screen("image_transfer/{trekId}/{peerId}", "Send Image") {
        fun createRoute(peerId: String, trekId: String? = null) =
            "image_transfer/${trekId?.takeIf { it.isNotBlank() } ?: "general"}/$peerId"
    }
    object Sos : Screen("sos", "Emergency SOS", Icons.Default.Warning)
    object RouteToFriend : Screen("route_to_friend?peerId={peerId}", "Route to Friend", Icons.Default.Route) {
        fun createRoute(peerId: String? = null) =
            if (peerId.isNullOrBlank()) "route_to_friend" else "route_to_friend?peerId=${peerId.trim()}"
    }
    object MessageDetails : Screen("message_details/{messageId}", "Message Details") {
        fun createRoute(messageId: String) = "message_details/$messageId"
    }
    object Settings : Screen("settings", "Settings", Icons.Default.Settings)
    object Profile : Screen("profile", "Profile", Icons.Default.Person)
    object Notifications : Screen("notifications", "Notifications", Icons.Default.Notifications)
    object Permissions : Screen("permissions", "Permissions & Setup", Icons.Default.Security)
    object Diagnostics : Screen("diagnostics", "Diagnostics & Radio", Icons.Default.BugReport)

    companion object {
        // The 5 primary destinations for the showcase bottom bar
        val bottomNavItems = listOf(
            Home,
            TrekDashboard,
            Topology,
            NearbyPeers,
            Settings
        )
    }
}
