package com.example.mini_project.ui.screens.permissions

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.MainViewModel
import com.example.mini_project.ui.theme.AlpinePineDark
import com.example.mini_project.ui.theme.AlpinePinePrimary
import com.example.mini_project.ui.theme.AlpinePineSoft
import com.example.mini_project.ui.theme.FlareRed
import com.example.mini_project.ui.theme.FlareRedSoft
import com.example.mini_project.ui.theme.MountainBorder
import com.example.mini_project.ui.theme.SlateGranite
import com.example.mini_project.ui.theme.SlateGraniteLight
import com.example.mini_project.ui.theme.SlateGraniteMuted
import com.example.mini_project.ui.theme.TrailAmber
import com.example.mini_project.ui.theme.TrailAmberSoft

@Composable
fun PermissionScreen(
    viewModel: MainViewModel,
    onAllGranted: () -> Unit
) {
    val context = LocalContext.current
    val isPermissionsGranted by viewModel.permissionsGranted.collectAsState()
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    val isMeshReady = isPermissionsGranted && isBluetoothEnabled

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Alpine Expedition Badge
        Box(
            modifier = Modifier
                .size(92.dp)
                .background(
                    when {
                        isMeshReady -> AlpinePineSoft
                        !isBluetoothEnabled -> TrailAmberSoft
                        else -> SlateGraniteLight
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    isMeshReady -> Icons.Default.CheckCircle
                    !isBluetoothEnabled -> Icons.Default.BluetoothDisabled
                    else -> Icons.Default.Bluetooth
                },
                contentDescription = "Bluetooth Status",
                modifier = Modifier.size(50.dp),
                tint = when {
                    isMeshReady -> AlpinePinePrimary
                    !isBluetoothEnabled -> TrailAmber
                    else -> SlateGranite
                }
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Main Headline
        Text(
            text = when {
                isMeshReady -> "Bluetooth is ON & Ready"
                !isPermissionsGranted -> "Mesh Radio Permissions"
                else -> "Turn On Bluetooth"
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = if (isMeshReady) AlpinePineDark else SlateGranite
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Subtitle
        Text(
            text = when {
                isMeshReady -> "Your device is primed to discover nearby hikers and relay messages completely offline along the trail."
                !isPermissionsGranted -> "TrailMesh needs permission to use Bluetooth Low Energy so companions can discover your phone and relay trail packets."
                else -> "Bluetooth is currently turned OFF. Enable it to activate the offline mesh radio and join your group."
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = SlateGraniteMuted,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Live Hardware & Permission Status Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MountainBorder, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusRow(
                    label = "Bluetooth Hardware",
                    statusText = if (isBluetoothEnabled) "Bluetooth is ON" else "Bluetooth is OFF",
                    isSuccess = isBluetoothEnabled,
                    icon = if (isBluetoothEnabled) Icons.Default.Bluetooth else Icons.Default.BluetoothDisabled
                )

                StatusRow(
                    label = "BLE Mesh Permissions",
                    statusText = if (isPermissionsGranted) "Granted" else "Permissions Needed",
                    isSuccess = isPermissionsGranted,
                    icon = Icons.Default.Security
                )

                StatusRow(
                    label = "Offline Radio Subsystem",
                    statusText = if (isMeshReady) "Ready to Transmit" else "Awaiting Setup",
                    isSuccess = isMeshReady,
                    icon = Icons.Default.Radio
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Context-aware Action Buttons
        when {
            !isPermissionsGranted -> {
                Button(
                    onClick = {
                        permissionLauncher.launch(PermissionUtils.getRequiredPermissions())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlpinePinePrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Grant Bluetooth Permissions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            !isBluetoothEnabled -> {
                Button(
                    onClick = {
                        try {
                            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                            enableBluetoothLauncher.launch(enableBtIntent)
                        } catch (e: Exception) {
                            val settingsIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                            context.startActivity(settingsIntent)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrailAmber),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Turn On Bluetooth", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            else -> {
                Button(
                    onClick = onAllGranted,
                    colors = ButtonDefaults.buttonColors(containerColor = AlpinePinePrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enter TrailMesh Expedition", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    statusText: String,
    isSuccess: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    if (isSuccess) AlpinePineSoft else FlareRedSoft,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSuccess) AlpinePinePrimary else FlareRed,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = SlateGraniteMuted
            )
            Text(
                text = statusText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isSuccess) AlpinePineDark else FlareRed
            )
        }

        Text(
            text = if (isSuccess) "✓" else "✕",
            color = if (isSuccess) AlpinePinePrimary else FlareRed,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
    }
}
