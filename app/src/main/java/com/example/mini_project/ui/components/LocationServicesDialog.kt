package com.example.mini_project.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.mini_project.ui.theme.TrailMeshColors

/**
 * Small, explicit prompt shown before opening the system GPS switch.
 *
 * Android does not let an app turn device location on by itself. The user must
 * enable it in system settings, so we explain why we are about to open it.
 */
@Composable
fun LocationServicesDialog(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Turn on device location",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "TrailMesh needs your phone's GPS to calculate distance to other hikers. " +
                    "Location is shared only with your active trek over Bluetooth and is never sent to the internet.",
                fontSize = 14.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text(
                    text = "Open settings",
                    color = TrailMeshColors.NatureGreenPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Not now",
                    color = TrailMeshColors.NatureGreenPrimary
                )
            }
        }
    )
}
