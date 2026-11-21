package com.example.mini_project.ui.screens.settings

import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.data.preferences.AppTheme
import com.example.mini_project.data.preferences.UserPreferences
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.SosIncident
import com.example.mini_project.resource.battery.PowerMode
import com.example.mini_project.security.TrekInvites
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.components.TrailMeshTopBar
import com.example.mini_project.ui.screens.permissions.PermissionUtils
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import com.example.mini_project.updates.UpdateUiState
import com.example.mini_project.updates.UpdateViewModel

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    updateViewModel: UpdateViewModel,
    onBackClick: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val context = LocalContext.current
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsState()
    val sosAckTimeoutMs by viewModel.userPreferences.sosAckTimeoutFlow.collectAsState()
    val appTheme by viewModel.userPreferences.appThemeFlow.collectAsState()
    val isEncryptionEnabled by viewModel.userPreferences.encryptionEnabledFlow.collectAsState()
    val activeTrekId by viewModel.userPreferences.activeTrekIdFlow.collectAsState()
    val activeTrekName by viewModel.userPreferences.activeTrekNameFlow.collectAsState()
    val batteryLevel by viewModel.batteryOptimizer.batteryLevel.collectAsState()
    val powerMode by viewModel.batteryOptimizer.powerMode.collectAsState()

    val locationSharingEnabled by viewModel.userPreferences.locationSharingEnabledFlow.collectAsState()
    val locationStatus by viewModel.locationStatus.collectAsState()
    val installedVersion by updateViewModel.installedVersion.collectAsState()
    val updateState by updateViewModel.state.collectAsState()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }

    val updateSubtitle = when (val current = updateState) {
        is UpdateUiState.Available -> "v${current.update.versionName} available"
        is UpdateUiState.Downloading -> "Downloading ${current.progress.percent}%"
        is UpdateUiState.Verifying -> "Verifying…"
        is UpdateUiState.ReadyToInstall -> "Ready to install"
        is UpdateUiState.PermissionRequired -> "Permission needed"
        is UpdateUiState.Checking -> "Checking…"
        is UpdateUiState.Installing -> "Installing…"
        is UpdateUiState.UpToDate -> "Up to date"
        is UpdateUiState.Installed -> "Updated"
        is UpdateUiState.Failed -> if (current.update == null) "Check failed" else "Update failed"
        else -> "v${installedVersion.versionName}"
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

 
    // Theme Selection Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = {
                Text(
                    text = "App Theme",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppTheme.entries.forEach { themeOption ->
                        val isSelected = appTheme == themeOption
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setAppTheme(themeOption)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    viewModel.setAppTheme(themeOption)
                                    showThemeDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = TrailMeshColors.NatureGreenPrimary
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = themeOption.displayName,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Close", color = TrailMeshColors.NatureGreenPrimary)
                }
            }
        )
    }

    // Security & Encryption Dialog
    if (showSecurityDialog) {
        val effectiveTrekId = activeTrekId ?: Message.GENERAL_TREK_ID
        val isGeneral = Message.isGeneralTrek(effectiveTrekId)
        val initialKey = remember(effectiveTrekId, showSecurityDialog) {
            viewModel.userPreferences.getTrekPasskey(effectiveTrekId) ?: ""
        }
        var keyInput by remember(effectiveTrekId, showSecurityDialog) { mutableStateOf(initialKey) }
        var keyVisible by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isActiveTrekEncrypted) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = if (isActiveTrekEncrypted) TrailMeshColors.NatureGreenPrimary else TrailMeshColors.EmergencyRed,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Security & Encryption",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Encryption toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "End-to-End Encryption",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isActiveTrekEncrypted) "AES-128-GCM active" else "Plaintext fallback",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isEncryptionEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setEncryptionEnabled(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = TrailMeshColors.NatureGreenPrimary
                            )
                        )
                    }

                    // Scope info card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = TrailMeshShapes.CardSmall,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "ACTIVE SCOPE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = TrailMeshColors.NatureGreenPrimary,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isGeneral) "General Trek (All nearby hikers)" else "${activeTrekName ?: "Trek"} ($activeTrekId)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isActiveTrekEncrypted) {
                                    "TEXT and SOS packets are AES-128-GCM encrypted and only revealed at destination."
                                } else {
                                    "Encryption is disabled. Messages are transmitted in plaintext."
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Key management section
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isGeneral) "General Trek Encryption Key" else "Trek Passkey",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            singleLine = true,
                            visualTransformation = if (keyVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { keyVisible = !keyVisible }) {
                                    Icon(
                                        imageVector = if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle key visibility",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TrailMeshColors.NatureGreenPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = { keyInput = TrekInvites.generateKey() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Generate Key", fontSize = 12.sp, color = TrailMeshColors.NatureGreenPrimary)
                            }
                            if (isGeneral) {
                                TextButton(
                                    onClick = { keyInput = UserPreferences.DEFAULT_GENERAL_TREK_KEY },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reset Default", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = keyInput.trim()
                        if (trimmed.isNotBlank()) {
                            if (isGeneral) {
                                viewModel.updateGeneralTrekPasskey(trimmed)
                            } else {
                                viewModel.userPreferences.setTrekPasskey(trimmed, effectiveTrekId)
                            }
                            showSecurityDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrailMeshColors.NatureGreenPrimary)
                ) {
                    Text("Save Key")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSecurityDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }


    val locationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // Re-check providers after the user comes back from the GPS toggle.
        viewModel.retryLocationTracking()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (!viewModel.hasLocationPermission()) {
            viewModel.onLocationPermissionDenied()
        } else {
            viewModel.setLocationSharingEnabled(true)
            if (!viewModel.isDeviceLocationEnabled()) {
                try {
                    locationSettingsLauncher.launch(
                        Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                } catch (e: Exception) {
                    // Device location was still off; the status text explains it.
                }
            }
        }
    }

    fun enableLocationSharing() {
        // Ask for precise location explicitly. If the user has only granted
        // approximate location, tapping the switch should still open the
        // system prompt instead of silently starting a coarse-only tracker.
        if (!viewModel.hasFineLocationPermission()) {
            locationPermissionLauncher.launch(PermissionUtils.getLocationPermissions())
            return
        }
        viewModel.setLocationSharingEnabled(true)
        if (!viewModel.isDeviceLocationEnabled()) {
            try {
                locationSettingsLauncher.launch(
                    Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                )
            } catch (e: Exception) {
                // The in-line status tells the user to enable device location.
            }
        }
    }

    val appSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // The user may have granted location from the app settings page.
        if (viewModel.hasLocationPermission()) {
            viewModel.setLocationSharingEnabled(true)
            if (!viewModel.isDeviceLocationEnabled()) {
                try {
                    locationSettingsLauncher.launch(
                        Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                    )
                } catch (e: Exception) {
                    // The in-line status explains that device location is still off.
                }
            }
        }
    }

    val deviceLocationEnabled = viewModel.isDeviceLocationEnabled()

    val storageBytes by produceState(initialValue = -1L) {
        value = withContext(Dispatchers.IO) {
            try {
                val appData = File(context.applicationInfo.dataDir)
                appData.walkTopDown()
                    .filter { it.isFile }
                    .sumOf { it.length() }
            } catch (_: Exception) {
                -2L
            }
        }
    }

    val effectiveTrekId = activeTrekId ?: Message.GENERAL_TREK_ID
    val activeCrypto = viewModel.cryptoForTrek(effectiveTrekId)
    val isActiveTrekEncrypted = activeCrypto.isEncryptionEnabled
    val batterySubtitle = buildString {
        if (batteryLevel >= 0) {
            append(batteryLevel).append("% • ")
            append(
                when (powerMode) {
                    PowerMode.ACTIVE_HIKING -> "Active"
                    PowerMode.LOW_POWER -> "Low power"
                    PowerMode.EMERGENCY_SOS -> "Emergency SOS"
                }
            )
        } else {
            append("Not available")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                                uncheckedThumbColor = Color(0xFF8A9A9B),
                                uncheckedTrackColor = Color(0xFFE2E8F0)
                            )
                        )
                    }
                )
            }

            // Optional GPS sharing: off by default and limited to the active trek.
            item {
                SettingsCardRow(
                    icon = Icons.Default.LocationOn,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "Share location",
                    subtitleValue = when {
                        locationSharingEnabled -> "On"
                        locationStatus != null -> "Needs attention"
                        else -> "Off"
                    },
                    trailing = {
                        Switch(
                            checked = locationSharingEnabled,
                            onCheckedChange = { checked ->
                                if (checked) enableLocationSharing()
                                else viewModel.setLocationSharingEnabled(false)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = TrailMeshColors.NatureGreenPrimary,
                                uncheckedThumbColor = Color(0xFF8A9A9B),
                                uncheckedTrackColor = Color(0xFFE2E8F0)
                            )
                        )
                    }
                )
            }

            item {
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = locationStatus
                            ?: "GPS distance is shared only with your active trek over Bluetooth. It is never sent to the internet, and you can turn it off at any time.",
                        fontSize = 11.sp,
                        color = Color(0xFF5A7578)
                    )
                    if (locationSharingEnabled && !deviceLocationEnabled) {
                        TextButton(
                            onClick = {
                                try {
                                    locationSettingsLauncher.launch(
                                        Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                                    )
                                } catch (e: Exception) {
                                    // Some OEMs hide the location settings activity.
                                }
                            }
                        ) {
                            Text(
                                text = "Turn on device location",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                    }
                    if (locationStatus != null && !viewModel.hasLocationPermission()) {
                        TextButton(
                            onClick = {
                                try {
                                    appSettingsLauncher.launch(
                                        Intent(
                                            AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                } catch (e: Exception) {
                                    // Some OEMs hide the app settings activity.
                                }
                            }
                        ) {
                            Text(
                                text = "Open app settings and allow location",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TrailMeshColors.NatureGreenPrimary
                            )
                        }
                    }
                }
            }

            // Item 2: Trek Profile
            item {
                SettingsCardRow(
                    icon = Icons.Default.Person,
                    iconBg = TrailMeshColors.MountainBlue.copy(alpha = 0.2f),
                    iconTint = TrailMeshColors.MountainBlue,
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

            // SOS escalation timeout: tap to cycle 30s / 60s / 2min / 3min.
            item {
                SettingsCardRow(
                    icon = Icons.Default.Warning,
                    iconBg = TrailMeshColors.EmergencyBg,
                    iconTint = TrailMeshColors.EmergencyRed,
                    title = "SOS ACK timeout",
                    subtitleValue = "${sosAckTimeoutMs / 1000}s",
                    onClick = {
                        val next = when (sosAckTimeoutMs) {
                            SosIncident.MIN_ACK_TIMEOUT_MS -> 60_000L
                            60_000L -> SosIncident.DEFAULT_ACK_TIMEOUT_MS
                            SosIncident.DEFAULT_ACK_TIMEOUT_MS -> SosIncident.MAX_ACK_TIMEOUT_MS
                            else -> SosIncident.MIN_ACK_TIMEOUT_MS
                        }
                        viewModel.userPreferences.setSosAckTimeoutMs(next)
                    }
                )
            }

            // Item 4: Battery Saver
            item {
                SettingsCardRow(
                    icon = Icons.Default.BatteryChargingFull,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "Battery Saver",
                    subtitleValue = batterySubtitle
                )
            }

            // Item 5: Storage
            item {
                SettingsCardRow(
                    icon = Icons.Default.SdStorage,
                    iconBg = TrailMeshColors.CreamPrimary,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "Storage",
                    subtitleValue = when (storageBytes) {
                        -1L -> "Calculating…"
                        -2L -> "Not available"
                        else -> if (storageBytes == 0L) "0 MB used" else "${"%.1f".format(storageBytes.toDouble() / (1024.0 * 1024.0))} MB used"
                    }
                )
            }

            // Item 6: Security
            item {
                SettingsCardRow(
                    icon = if (isActiveTrekEncrypted) Icons.Default.Lock else Icons.Default.LockOpen,
                    iconBg = if (isActiveTrekEncrypted) TrailMeshColors.MintSoft else TrailMeshColors.EmergencyBg,
                    iconTint = if (isActiveTrekEncrypted) TrailMeshColors.NatureGreenPrimary else TrailMeshColors.EmergencyRed,
                    title = "Security",
                    subtitleValue = if (isActiveTrekEncrypted) "AES-128-GCM" else "Disabled",
                    onClick = { showSecurityDialog = true }
                )
            }

            // Item 7: App Theme
            item {
                SettingsCardRow(
                    icon = Icons.Default.Palette,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "App Theme",
                    subtitleValue = appTheme.displayName,
                    onClick = { showThemeDialog = true }
                )
            }

            // Item 8: About TrailMesh
            item {
                SettingsCardRow(
                    icon = Icons.Default.Info,
                    iconBg = TrailMeshColors.CreamPrimary,
                    iconTint = Color(0xFF5A7578),
                    title = "About TrailMesh",
                    onClick = onOpenAbout
                )
            }

            // Item 9: App Updates
            item {
                SettingsCardRow(
                    icon = Icons.Default.Download,
                    iconBg = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary,
                    title = "App Updates",
                    subtitleValue = updateSubtitle,
                    onClick = { updateViewModel.checkForUpdates(manual = true) }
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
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
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            if (subtitleValue != null) {
                Text(
                    text = subtitleValue,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            if (trailing != null) {
                trailing()
            } else if (onClick != null) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
