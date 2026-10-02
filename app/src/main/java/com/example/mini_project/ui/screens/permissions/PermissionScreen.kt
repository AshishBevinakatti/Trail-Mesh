package com.example.mini_project.ui.screens.permissions

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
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
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Main Status Icon Badge
        Box(
            modifier = Modifier
                .size(88.dp)
                .background(
                    when {
                        isMeshReady -> Color(0xFFE8F5E9)
                        !isBluetoothEnabled -> Color(0xFFFFF3E0)
                        else -> MaterialTheme.colorScheme.primaryContainer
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
                modifier = Modifier.size(48.dp),
                tint = when {
                    isMeshReady -> Color(0xFF2E7D32)
                    !isBluetoothEnabled -> Color(0xFFE65100)
                    else -> MaterialTheme.colorScheme.primary
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Main Headline
        Text(
            text = when {
                isMeshReady -> "Bluetooth is ON"
                !isPermissionsGranted -> "Bluetooth Permissions Required"
                else -> "Turn On Bluetooth"
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = if (isMeshReady) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Subtitle explanation
        Text(
            text = when {
                isMeshReady -> "Bluetooth is enabled and your device is ready to discover nearby peers and route mesh packets completely offline."
                !isPermissionsGranted -> "TrailMesh needs permission to use Bluetooth Low Energy to scan for peers and relay offline messages along the trail."
                else -> "Bluetooth is currently turned OFF. Please enable Bluetooth so TrailMesh can activate the offline mesh radio."
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Live Hardware & Permission Status Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusRow(
                    label = "Bluetooth Hardware",
                    statusText = if (isBluetoothEnabled) "Bluetooth is ON" else "Bluetooth is OFF",
                    isSuccess = isBluetoothEnabled,
                    icon = if (isBluetoothEnabled) Icons.Default.Bluetooth else Icons.Default.BluetoothDisabled
                )

                StatusRow(
                    label = "Mesh Permissions",
                    statusText = if (isPermissionsGranted) "Granted" else "Permissions Needed",
                    isSuccess = isPermissionsGranted,
                    icon = Icons.Default.Security
                )

                StatusRow(
                    label = "Mesh Radio Subsystem",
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Grant Bluetooth Permissions", fontWeight = FontWeight.Bold)
                }
            }

            !isBluetoothEnabled -> {
                Button(
                    onClick = {
                        try {
                            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                            enableBluetoothLauncher.launch(enableBtIntent)
                        } catch (e: Exception) {
                            // Fallback to Bluetooth settings if direct intent fails
                            val settingsIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                            context.startActivity(settingsIntent)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Turn On Bluetooth", fontWeight = FontWeight.Bold)
                }
            }

            else -> {
                Button(
                    onClick = onAllGranted,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Continue to TrailMesh", fontWeight = FontWeight.Bold)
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
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = statusText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828)
            )
        }
        Text(
            text = if (isSuccess) "✓" else "✕",
            color = if (isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
    }
}
