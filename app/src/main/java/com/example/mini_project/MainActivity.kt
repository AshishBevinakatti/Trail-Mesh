package com.example.mini_project

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.mini_project.map.MapConfig
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.BottomBarTab
import com.example.mini_project.ui.components.TrailMeshBottomBar
import com.example.mini_project.ui.navigation.AppNavGraph
import com.example.mini_project.ui.navigation.Screen
import com.example.mini_project.ui.screens.updates.UpdateHost
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshTheme
import com.example.mini_project.updates.UpdateViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val updateViewModel: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            MapConfig.initialize(this)
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Failed to initialize MapConfig: ${e.message}", e)
        }
        enableEdgeToEdge()
        hideSystemBars()
        setContent {
            val appTheme by viewModel.userPreferences.appThemeFlow.collectAsState()
            val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = when (appTheme) {
                com.example.mini_project.data.preferences.AppTheme.LIGHT -> false
                com.example.mini_project.data.preferences.AppTheme.DARK -> true
                com.example.mini_project.data.preferences.AppTheme.SYSTEM -> isSystemDark
            }
            TrailMeshTheme(darkTheme = darkTheme) {
                MainAppScreen(
                    viewModel = viewModel,
                    updateViewModel = updateViewModel
                )
            }
        }
        // Cold start from an SOS notification action/tap carries routing extras.
        handleSosIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTop: resumes the existing task instead of restarting the app.
        setIntent(intent)
        handleSosIntent(intent)
    }

    private fun handleSosIntent(intent: Intent?) {
        val action = intent?.getStringExtra(MainViewModel.EXTRA_SOS_ACTION) ?: return
        // Consume so rotation / onResume re-delivery doesn't retrigger.
        intent.removeExtra(MainViewModel.EXTRA_SOS_ACTION)
        // Chat notifications carry the peer here; SOS actions use sender id.
        val peerId = intent.getStringExtra(MainViewModel.EXTRA_CHAT_PEER_ID)
            ?: intent.getStringExtra(MainViewModel.EXTRA_SOS_SENDER_ID)
        viewModel.handleSosNotificationAction(
            action,
            intent.getStringExtra(MainViewModel.EXTRA_SOS_ALERT_ID),
            peerId,
            intent.getStringExtra(MainViewModel.EXTRA_SOS_TREK_ID)
        )
    }

    override fun onResume() {
        super.onResume()
        // Re-hide: any system UI (keyboard, dialogs, recent-apps) brings bars back.
        hideSystemBars()
        viewModel.refreshPermissions()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /**
     * Sticky immersive mode: status + navigation bars stay hidden and only
     * reappear briefly on an edge swipe (system handles the show/hide).
     */
    private fun hideSystemBars() {
        try {
            val controller = androidx.core.view.WindowCompat.getInsetsController(
                window, window.decorView
            )
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", "Immersive hide failed: ${e.message}")
        }
    }
}

@Composable
fun MainAppScreen(
    viewModel: MainViewModel,
    updateViewModel: UpdateViewModel
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // SOS notification actions (View / I'm coming) route here from MainActivity.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.sosNavEvent.collect { route ->
            try {
                if (route == "sos") {
                    navController.navigate(Screen.Sos.route) { launchSingleTop = true }
                } else if (route.startsWith("chat/")) {
                    navController.navigate(route) { launchSingleTop = true }
                } else if (route == "trek_dashboard" || route == Screen.TrekDashboard.route) {
                    navController.navigate(Screen.TrekDashboard.route) { launchSingleTop = true }
                }
            } catch (e: Exception) {
                android.util.Log.w("MainApp", "SOS nav failed for $route: ${e.message}")
            }
        }
    }

    // Showcase 5-tab bottom navigation visibility
    val isBottomBarVisible = when (currentRoute) {
        Screen.Home.route,
        Screen.TrekDashboard.route,
        Screen.Topology.route,
        Screen.NearbyPeers.route,
        Screen.Settings.route -> true
        else -> false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(androidx.compose.material3.MaterialTheme.colorScheme.background),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
            bottomBar = {
                if (isBottomBarVisible) {
                    TrailMeshBottomBar(
                        currentRoute = currentRoute,
                        onTabSelected = { tab ->
                            val targetRoute = when (tab) {
                                BottomBarTab.HOME -> Screen.Home.route
                                BottomBarTab.GROUP -> Screen.TrekDashboard.route
                                BottomBarTab.MAP -> Screen.Topology.route
                                BottomBarTab.HIKERS -> Screen.NearbyPeers.route
                                BottomBarTab.MORE -> Screen.Settings.route
                            }
                            if (currentRoute != targetRoute) {
                                navController.navigate(targetRoute) {
                                    popUpTo(Screen.Home.route) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            AppNavGraph(
                navController = navController,
                viewModel = viewModel,
                updateViewModel = updateViewModel,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }

        UpdateHost(
            updateViewModel = updateViewModel,
            onEmergencyAccess = {
                navController.navigate(Screen.Sos.route) {
                    launchSingleTop = true
                }
            },
            suppressForcedUpdate = currentRoute == Screen.Sos.route
        )
    }
}