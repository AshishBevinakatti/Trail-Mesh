package com.example.mini_project.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.screens.chat.ChatScreen
import com.example.mini_project.ui.screens.diagnostics.DiagnosticsScreen
import com.example.mini_project.ui.screens.home.HomeScreen
import com.example.mini_project.ui.screens.peers.NearbyPeersScreen
import com.example.mini_project.ui.screens.permissions.PermissionScreen
import com.example.mini_project.ui.screens.route.RouteToFriendScreen
import com.example.mini_project.ui.screens.sos.SosScreen
import com.example.mini_project.ui.screens.topology.TopologyScreen
import com.example.mini_project.ui.screens.trek.CreateTrekScreen
import com.example.mini_project.ui.screens.trek.JoinTrekScreen
import com.example.mini_project.ui.screens.trek.TrekDashboardScreen

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

@Composable
fun AppNavGraph(
    navController: NavHostController,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val permissionsGranted by viewModel.permissionsGranted.collectAsState()
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsState()

    val startDestination = if (permissionsGranted && isBluetoothEnabled) {
        Screen.Home.route
    } else {
        Screen.Permissions.route
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                viewModel = viewModel,
                onCreateTrek = { navController.navigate(Screen.CreateTrek.route) },
                onJoinTrek = { navController.navigate(Screen.JoinTrek.route) },
                onViewPeers = { navController.navigate(Screen.NearbyPeers.route) },
                onViewTopology = { navController.navigate(Screen.Topology.route) },
                onTriggerSos = { navController.navigate(Screen.Sos.route) },
                onOpenTrekDashboard = { navController.navigate(Screen.TrekDashboard.route) },
                onOpenChat = { peerId -> navController.navigate(Screen.Chat.createRoute(peerId)) }
            )
        }

        composable(Screen.CreateTrek.route) {
            CreateTrekScreen(
                viewModel = viewModel,
                onTrekCreated = {
                    navController.popBackStack()
                    navController.navigate(Screen.TrekDashboard.route)
                }
            )
        }

        composable(Screen.JoinTrek.route) {
            JoinTrekScreen(
                viewModel = viewModel,
                onTrekJoined = {
                    navController.popBackStack()
                    navController.navigate(Screen.TrekDashboard.route)
                }
            )
        }

        composable(Screen.TrekDashboard.route) {
            TrekDashboardScreen(
                viewModel = viewModel,
                onChatWithPeer = { peerId ->
                    navController.navigate(Screen.Chat.createRoute(peerId))
                },
                onViewRouteToPeer = { peerId ->
                    navController.navigate(Screen.RouteToFriend.route)
                },
                onOpenTopology = { navController.navigate(Screen.Topology.route) },
                onLeaveTrek = {
                    navController.popBackStack(Screen.Home.route, inclusive = false)
                }
            )
        }

        composable(Screen.NearbyPeers.route) {
            NearbyPeersScreen(
                viewModel = viewModel,
                onChatWithPeer = { peerId ->
                    navController.navigate(Screen.Chat.createRoute(peerId))
                },
                onViewRouteToPeer = { peerId ->
                    navController.navigate(Screen.RouteToFriend.route)
                }
            )
        }

        composable(
            route = Screen.Chat.route,
            arguments = listOf(navArgument("peerId") { type = NavType.StringType })
        ) { backStackEntry ->
            val peerId = backStackEntry.arguments?.getString("peerId") ?: ""
            ChatScreen(
                viewModel = viewModel,
                peerId = peerId,
                onViewRoute = { navController.navigate(Screen.RouteToFriend.route) }
            )
        }

        composable(Screen.Sos.route) {
            SosScreen(viewModel = viewModel)
        }

        composable(Screen.Topology.route) {
            TopologyScreen(
                viewModel = viewModel,
                onNodeSelected = { peerId ->
                    navController.navigate(Screen.Chat.createRoute(peerId))
                }
            )
        }

        composable(Screen.RouteToFriend.route) {
            RouteToFriendScreen(
                viewModel = viewModel,
                onStartChat = { peerId ->
                    navController.navigate(Screen.Chat.createRoute(peerId))
                }
            )
        }

        composable(Screen.Permissions.route) {
            PermissionScreen(
                viewModel = viewModel,
                onAllGranted = {
                    if (navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Permissions.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(Screen.Diagnostics.route) {
            DiagnosticsScreen(viewModel = viewModel)
        }
    }
}
