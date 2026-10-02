package com.example.mini_project.ui.screens.settings

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val context = LocalContext.current
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsState()

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrailMeshColors.BackgroundPrimary)
    ) {
        // Top App Bar
        TrailMeshTopBar(
            title = "Settings",
            onBackClick = onBackClick
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Item 1: Bluetooth Switch (Screen 13 design)
            item {
                SettingsCardRow(
                    icon = Icons.Default.Bluetooth,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "Bluetooth",
                    trailing = {
                        Switch(
                            checked = isBluetoothEnabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    try {
                                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    } catch (e: Exception) {
                                        context.startActivity(Intent(AndroidSettings.ACTION_BLUETOOTH_SETTINGS))
                                    }
                                } else {
                                    context.startActivity(Intent(AndroidSettings.ACTION_BLUETOOTH_SETTINGS))
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = TrailMeshColors.NatureGreenPrimary,
                                uncheckedThumbColor = TrailMeshColors.TextMuted,
                                uncheckedTrackColor = TrailMeshColors.SurfaceDark
                            )
                        )
                    }
                )
            }

            // Item 2: Trek Profile
            item {
                SettingsCardRow(
                    icon = Icons.Default.Person,
                    iconBg = TrailMeshColors.MountainBlue.copy(alpha = 0.2f),
                    iconTint = TrailMeshColors.MountainBlueLight,
                    title = "Trek Profile",
                    onClick = onOpenProfile
                )
            }

            // Item 3: Notifications
            item {
                SettingsCardRow(
                    icon = Icons.Default.Notifications,
                    iconBg = TrailMeshColors.SunriseWarm.copy(alpha = 0.2f),
                    iconTint = TrailMeshColors.SunriseAmber,
                    title = "Notifications",
                    onClick = onOpenNotifications
                )
            }

            // Item 4: Battery Saver
            item {
                SettingsCardRow(
                    icon = Icons.Default.BatteryChargingFull,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "Battery Saver",
                    subtitleValue = "Optimized",
                    onClick = {}
                )
            }

            // Item 5: Storage
            item {
                SettingsCardRow(
                    icon = Icons.Default.SdStorage,
                    iconBg = TrailMeshColors.SurfaceDark,
                    iconTint = TrailMeshColors.MintLight,
                    title = "Storage",
                    subtitleValue = "145 MB used",
                    onClick = {}
                )
            }

            // Item 6: Security
            item {
                SettingsCardRow(
                    icon = Icons.Default.Lock,
                    iconBg = TrailMeshColors.SurfaceDark,
                    iconTint = TrailMeshColors.MintLight,
                    title = "Security",
                    subtitleValue = "Encrypted",
                    onClick = {}
                )
            }

            // Item 7: App Theme
            item {
                SettingsCardRow(
                    icon = Icons.Default.Palette,
                    iconBg = TrailMeshColors.SurfaceDark,
                    iconTint = TrailMeshColors.NatureGreenLight,
                    title = "App Theme",
                    subtitleValue = "Forest",
                    onClick = {}
                )
            }

            // Item 8: About TrailMesh
            item {
                SettingsCardRow(
                    icon = Icons.Default.Info,
                    iconBg = TrailMeshColors.SurfaceDark,
                    iconTint = TrailMeshColors.TextSecondary,
                    title = "About TrailMesh",
                    onClick = onOpenAbout
                )
            }
        }
    }
}

@Composable
private fun SettingsCardRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitleValue: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = TrailMeshShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = TrailMeshColors.SurfaceCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, TrailMeshColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(iconBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = TrailMeshColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )

            if (subtitleValue != null) {
                Text(
                    text = subtitleValue,
                    fontSize = 13.sp,
                    color = TrailMeshColors.TextSecondary,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            if (trailing != null) {
                trailing()
            } else if (onClick != null) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = TrailMeshColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
