package com.example.mini_project.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.screens.chat.ChatScreen
import com.example.mini_project.ui.screens.chat.ChatsScreen
import com.example.mini_project.ui.screens.diagnostics.DiagnosticsScreen
import com.example.mini_project.ui.screens.diagnostics.MessageDetailsScreen
import com.example.mini_project.ui.screens.home.HomeScreen
import com.example.mini_project.ui.screens.notifications.NotificationsScreen
import com.example.mini_project.ui.screens.peers.NearbyPeersScreen
import com.example.mini_project.ui.screens.permissions.PermissionScreen
import com.example.mini_project.ui.screens.profile.ProfileScreen
import com.example.mini_project.ui.screens.route.RouteToFriendScreen
import com.example.mini_project.ui.screens.settings.SettingsScreen
import com.example.mini_project.ui.screens.sos.SosScreen
import com.example.mini_project.ui.screens.splash.SplashScreen
import com.example.mini_project.ui.screens.topology.TopologyScreen
import com.example.mini_project.ui.screens.transfer.ImageTransferScreen
import com.example.mini_project.ui.screens.trek.CreateTrekScreen
import com.example.mini_project.ui.screens.trek.JoinTrekScreen
import com.example.mini_project.ui.screens.trek.MyTreksScreen
import com.example.mini_project.ui.screens.trek.TrekDashboardScreen
import com.example.mini_project.updates.UpdateViewModel

@Composable
fun AppNavGraph(
    navController: NavHostController,
    viewModel: MainViewModel,
    updateViewModel: UpdateViewModel,
    modifier: Modifier = Modifier
) {
    val permissionsGranted by viewModel.permissionsGranted.collectAsState()
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsState()

    // Start with Splash Screen matching Screen 1 in showcase
    val startDestination = Screen.Splash.route

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        // Screen 1: Splash / Onboarding
        composable(Screen.Splash.route) {
            SplashScreen(
                onGetStarted = {
                    if (permissionsGranted && isBluetoothEnabled) {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    } else {
                        navController.navigate(Screen.Permissions.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        // Screen 2: Home Dashboard
        composable(Screen.Home.route) {
            HomeScreen(
                viewModel = viewModel,
                onCreateTrek = { navController.navigate(Screen.CreateTrek.route) },
                onJoinTrek = { navController.navigate(Screen.JoinTrek.route) },
                onViewPeers = { navController.navigate(Screen.NearbyPeers.route) },
                onViewTopology = { navController.navigate(Screen.Topology.route) },
                onTriggerSos = { navController.navigate(Screen.Sos.route) },
                onOpenTrekDashboard = { navController.navigate(Screen.TrekDashboard.route) },
                onOpenChats = { navController.navigate(Screen.Chats.route) },
                onOpenMyTreks = { navController.navigate(Screen.MyTreks.route) },
                onOpenSettings = { navController.navigate(Screen.Settings.route) },
                onOpenProfile = { navController.navigate(Screen.Profile.route) }
            )
        }

        // All treks: switch between active groups or reopen an archived one.
        composable(Screen.MyTreks.route) {
            MyTreksScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onCreateTrek = { navController.navigate(Screen.CreateTrek.route) },
                onJoinTrek = { navController.navigate(Screen.JoinTrek.route) },
                onTrekSelected = {
                    navController.navigate(Screen.TrekDashboard.route) {
                        launchSingleTop = true
                    }
                }
            )
        }

        // Screen 3: Create Trek
        composable(Screen.CreateTrek.route) {
            CreateTrekScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onTrekCreated = {
                    navController.popBackStack()
                    navController.navigate(Screen.TrekDashboard.route)
                }
            )
        }

        // Screen 4: Join Trek
        composable(Screen.JoinTrek.route) {
            JoinTrekScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onTrekJoined = {
                    navController.popBackStack()
                    navController.navigate(Screen.TrekDashboard.route)
                }
            )
        }

        // Screen 5: Group / Members
        composable(Screen.TrekDashboard.route) {
            TrekDashboardScreen(
                viewModel = viewModel,
                onChatWithPeer = { peerId ->
                    navController.navigate(
                        Screen.Chat.createRoute(
                            peerId,
                            viewModel.userPreferences.getActiveTrekId()
                        )
                    )
                },
                onViewRouteToPeer = { peerId ->
                    navController.navigate(Screen.RouteToFriend.createRoute(peerId))
                },
                onOpenTopology = { navController.navigate(Screen.Topology.route) },
                onLeaveTrek = {
                    navController.popBackStack(Screen.Home.route, inclusive = false)
                },
                onTriggerSos = {
                    navController.navigate(Screen.Sos.route)
                }
            )
        }

        // Screen 6: Nearby Hikers / Radar
        composable(Screen.NearbyPeers.route) {
            NearbyPeersScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onChatWithPeer = { peerId ->
                    navController.navigate(
                        Screen.Chat.createRoute(
                            peerId,
                            viewModel.userPreferences.getActiveTrekId()
                        )
                    )
                },
                onViewRouteToPeer = { peerId ->
                    navController.navigate(Screen.RouteToFriend.createRoute(peerId))
                }
            )
        }

        // Screen 7: Trail Map (Topology & Terrain)
        composable(Screen.Topology.route) {
            TopologyScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onNodeSelected = { peerId ->
                    navController.navigate(Screen.RouteToFriend.createRoute(peerId))
                }
            )
        }

        // Chats inbox: every user this device has messaged, including offline.
        composable(Screen.Chats.route) {
            ChatsScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onOpenChat = { peerId, trekId ->
                    navController.navigate(Screen.Chat.createRoute(peerId, trekId))
                }
            )
        }

        // Screen 8: Chat / Messaging (scoped to one trek)
        composable(
            route = Screen.Chat.route,
            arguments = listOf(
                navArgument("trekId") { type = NavType.StringType },
                navArgument("peerId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val peerId = backStackEntry.arguments?.getString("peerId") ?: ""
            val trekId = backStackEntry.arguments?.getString("trekId")
            ChatScreen(
                viewModel = viewModel,
                peerId = peerId,
                trekId = trekId,
                onBackClick = { navController.popBackStack() },
                onViewRoute = { navController.navigate(Screen.RouteToFriend.route) },
                onOpenImageTransfer = {
                    navController.navigate(
                        Screen.ImageTransfer.createRoute(peerId, trekId)
                    )
                }
            )
        }

        // Screen 9: Image Transfer
        composable(
            route = Screen.ImageTransfer.route,
            arguments = listOf(
                navArgument("trekId") { type = NavType.StringType },
                navArgument("peerId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val peerId = backStackEntry.arguments?.getString("peerId") ?: ""
            val trekId = backStackEntry.arguments?.getString("trekId")
            ImageTransferScreen(
                viewModel = viewModel,
                peerId = peerId,
                trekId = trekId,
                onBackClick = { navController.popBackStack() }
            )
        }

        // Screen 10: SOS Flare (Emergency SOS)
        composable(Screen.Sos.route) {
            SosScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() },
                onViewRoute = { peerId ->
                    navController.navigate(Screen.RouteToFriend.createRoute(peerId))
                }
            )
        }

        // Screen 11: Route to Friend
        composable(
            route = Screen.RouteToFriend.route,
            arguments = listOf(
                navArgument("peerId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val peerId = backStackEntry.arguments?.getString("peerId")
            RouteToFriendScreen(
                viewModel = viewModel,
                initialPeerId = peerId,
                onBackClick = { navController.popBackStack() },
                onStartChat = { targetPeerId ->
                    navController.navigate(
                        Screen.Chat.createRoute(
                            targetPeerId,
                            viewModel.userPreferences.getActiveTrekId()
                        )
                    )
                },
                onViewOnMap = {
                    navController.navigate(Screen.Topology.route)
                }
            )
        }

        // Screen 12: Message Details
        composable(
            route = Screen.MessageDetails.route,
            arguments = listOf(navArgument("messageId") { type = NavType.StringType })
        ) { backStackEntry ->
            val messageId = backStackEntry.arguments?.getString("messageId") ?: "#8f3a2c1e"
            MessageDetailsScreen(
                viewModel = viewModel,
                messageId = messageId,
                onBackClick = { navController.popBackStack() }
            )
        }

        // Screen 13: Settings
        composable(Screen.Settings.route) {
            SettingsScreen(
                viewModel = viewModel,
                updateViewModel = updateViewModel,
                onBackClick = { navController.popBackStack() },
                onOpenProfile = { navController.navigate(Screen.Profile.route) },
                onOpenNotifications = { navController.navigate(Screen.Notifications.route) },
                onOpenAbout = { navController.navigate(Screen.Diagnostics.route) }
            )
        }

        // Screen 14: My Profile
        composable(Screen.Profile.route) {
            ProfileScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() }
            )
        }

        // Notifications Center
        composable(Screen.Notifications.route) {
            NotificationsScreen(
                viewModel = viewModel,
                onBackClick = { navController.popBackStack() }
            )
        }

        // Permissions Screen
        composable(Screen.Permissions.route) {
            PermissionScreen(
                viewModel = viewModel,
                onAllGranted = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Permissions.route) { inclusive = true }
                    }
                }
            )
        }

        // Diagnostics Screen
        composable(Screen.Diagnostics.route) {
            DiagnosticsScreen(viewModel = viewModel)
        }
    }
}
