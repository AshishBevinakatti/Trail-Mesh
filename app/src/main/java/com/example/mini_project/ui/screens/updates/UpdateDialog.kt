package com.example.mini_project.ui.screens.updates

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mini_project.updates.AppUpdate
import com.example.mini_project.updates.DownloadProgress
import com.example.mini_project.updates.UpdateUiState
import com.example.mini_project.updates.UpdateViewModel
import com.example.mini_project.ui.theme.TrailMeshColors
import com.example.mini_project.ui.theme.TrailMeshShapes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun UpdateHost(
    updateViewModel: UpdateViewModel,
    onEmergencyAccess: () -> Unit,
    suppressForcedUpdate: Boolean = false
) {
    val state by updateViewModel.state.collectAsStateWithLifecycle()
    val installedVersion by updateViewModel.installedVersion.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        updateViewModel.onAppForeground()
    }

    val currentState = state
    // The SOS screen must stay usable even when a mandatory update exists.
    // Leaving SOS immediately reveals the still-active forced-update dialog.
    val visibleState = if (suppressForcedUpdate && currentState.isForcedUpdate()) {
        UpdateUiState.Idle
    } else {
        currentState
    }
    if (visibleState is UpdateUiState.Idle) return

    UpdateDialog(
        state = visibleState,
        currentVersion = installedVersion.versionName,
        onDismiss = updateViewModel::dismissDialog,
        onUpdateNow = updateViewModel::downloadUpdate,
        onLater = updateViewModel::postpone,
        onRetry = {
            if (visibleState is UpdateUiState.Failed && visibleState.update == null) {
                updateViewModel.checkForUpdates(manual = true)
            } else {
                updateViewModel.retry()
            }
        },
        onCancelDownload = updateViewModel::cancelDownload,
        onInstall = updateViewModel::installUpdate,
        onOpenInstallSettings = updateViewModel::openInstallPermissionSettings,
        onEmergencyAccess = {
            updateViewModel.grantEmergencyAccess()
            onEmergencyAccess()
        }
    )
}

@Composable
private fun UpdateDialog(
    state: UpdateUiState,
    currentVersion: String,
    onDismiss: () -> Unit,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onRetry: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenInstallSettings: () -> Unit,
    onEmergencyAccess: () -> Unit
) {
    val update = state.updateOrNull()
    val mandatory = update?.forceUpdate == true
    val blocking = state is UpdateUiState.Checking ||
        state is UpdateUiState.Downloading ||
        state is UpdateUiState.Verifying ||
        state is UpdateUiState.Installing
    val header = headerFor(state, currentVersion)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = !mandatory && !blocking,
            dismissOnClickOutside = !mandatory && !blocking,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                shape = TrailMeshShapes.CardLarge,
                color = Color.White,
                shadowElevation = 18.dp
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    DialogHeader(header)
                    Spacer(modifier = Modifier.height(18.dp))

                    when (state) {
                        is UpdateUiState.Checking -> CheckingContent()

                        is UpdateUiState.UpToDate -> UpToDateContent(
                            currentVersion = currentVersion,
                            onDismiss = onDismiss
                        )

                        is UpdateUiState.Available -> AvailableContent(
                            update = state.update,
                            currentVersion = currentVersion,
                            onUpdateNow = onUpdateNow,
                            onLater = onLater,
                            onEmergencyAccess = onEmergencyAccess
                        )

                        is UpdateUiState.Downloading -> DownloadingContent(
                            progress = state.progress,
                            onCancelDownload = onCancelDownload
                        )

                        is UpdateUiState.Verifying -> VerifyingContent()

                        is UpdateUiState.ReadyToInstall -> ReadyToInstallContent(
                            update = state.update,
                            currentVersion = currentVersion,
                            onInstall = onInstall,
                            onLater = onLater,
                            onEmergencyAccess = onEmergencyAccess
                        )

                        is UpdateUiState.PermissionRequired -> PermissionRequiredContent(
                            update = state.update,
                            onOpenSettings = onOpenInstallSettings,
                            onInstall = onInstall,
                            onLater = onLater,
                            onEmergencyAccess = onEmergencyAccess
                        )

                        is UpdateUiState.Installing -> InstallingContent()

                        is UpdateUiState.Failed -> FailedContent(
                            state = state,
                            currentVersion = currentVersion,
                            onRetry = onRetry,
                            onDismiss = onDismiss,
                            onEmergencyAccess = onEmergencyAccess
                        )

                        is UpdateUiState.Installed -> InstalledContent(
                            versionName = state.versionName,
                            onDismiss = onDismiss
                        )

                        UpdateUiState.Idle -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(header: UpdateDialogHeader) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .background(header.iconBackground, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = header.icon,
                contentDescription = null,
                tint = header.iconTint,
                modifier = Modifier.size(27.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = header.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = TrailMeshColors.TextDark,
                lineHeight = 24.sp
            )
            if (header.subtitle != null) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = header.subtitle,
                    fontSize = 12.sp,
                    color = Color(0xFF5A7578),
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun CheckingContent() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = TrailMeshColors.NatureGreenPrimary,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Contacting GitHub Releases…",
            fontSize = 14.sp,
            color = TrailMeshColors.TextDark
        )
    }
}

@Composable
private fun UpToDateContent(currentVersion: String, onDismiss: () -> Unit) {
    Text(
        text = "You are using the latest version of TrailMesh.",
        fontSize = 14.sp,
        color = Color(0xFF426063),
        lineHeight = 20.sp
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Installed version $currentVersion",
        fontSize = 12.sp,
        color = TrailMeshColors.TextMuted
    )
    Spacer(modifier = Modifier.height(20.dp))
    PrimaryAction(text = "OK", onClick = onDismiss)
}

@Composable
private fun AvailableContent(
    update: AppUpdate,
    currentVersion: String,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onEmergencyAccess: () -> Unit
) {
    VersionComparison(
        currentVersion = currentVersion,
        latestVersion = update.versionName
    )
    Spacer(modifier = Modifier.height(16.dp))
    ReleaseNotes(notes = update.releaseNotes)
    val published = formatPublishedAt(update.publishedAt)
    if (published != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Published $published",
            fontSize = 11.sp,
            color = TrailMeshColors.TextMuted
        )
    }
    if (update.forceUpdate) {
        Spacer(modifier = Modifier.height(14.dp))
        WarningBox(
            text = "This update is required by the TrailMesh release. It contains important safety, reliability, and security fixes."
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    PrimaryAction(text = "Update Now", onClick = onUpdateNow)
    Spacer(modifier = Modifier.height(6.dp))
    if (update.forceUpdate) {
        TextButton(
            onClick = onEmergencyAccess,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Emergency SOS access",
                color = TrailMeshColors.EmergencyRed,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
    } else {
        TextButton(
            onClick = onLater,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Later",
                color = TrailMeshColors.TextMuted,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun DownloadingContent(
    progress: DownloadProgress,
    onCancelDownload: () -> Unit
) {
    Text(
        text = "Downloading the signed TrailMesh APK from GitHub Releases.",
        fontSize = 14.sp,
        color = Color(0xFF426063),
        lineHeight = 20.sp
    )
    Spacer(modifier = Modifier.height(16.dp))
    if (progress.totalBytes > 0L) {
        LinearProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = TrailMeshColors.NatureGreenPrimary,
            trackColor = TrailMeshColors.MintSoft
        )
    } else {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = TrailMeshColors.NatureGreenPrimary,
            trackColor = TrailMeshColors.MintSoft
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = when {
                progress.totalBytes <= 0L -> "Starting…"
                progress.bytesDownloaded <= 0L -> "Connecting…"
                else -> "${progress.percent}%"
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TrailMeshColors.NatureGreenPrimary
        )
        Text(
            text = buildString {
                append(formatBytes(progress.bytesDownloaded))
                if (progress.totalBytes > 0L) {
                    append(" of ")
                    append(formatBytes(progress.totalBytes))
                }
            },
            fontSize = 12.sp,
            color = TrailMeshColors.TextMuted
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    SecondaryAction(text = "Cancel Download", onClick = onCancelDownload)
}

@Composable
private fun VerifyingContent() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = TrailMeshColors.NatureGreenPrimary,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Verifying checksum, package name, version, and signing certificate…",
            fontSize = 14.sp,
            color = TrailMeshColors.TextDark,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun ReadyToInstallContent(
    update: AppUpdate,
    currentVersion: String,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onEmergencyAccess: () -> Unit
) {
    VersionComparison(
        currentVersion = currentVersion,
        latestVersion = update.versionName
    )
    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "The download is complete and verified. Android will ask you to confirm the installation.",
        fontSize = 14.sp,
        color = Color(0xFF426063),
        lineHeight = 20.sp
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = TrailMeshColors.NatureGreenPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "SHA-256 and app signature verified",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TrailMeshColors.NatureGreenPrimary
        )
    }
    if (update.forceUpdate) {
        Spacer(modifier = Modifier.height(14.dp))
        WarningBox(
            text = "This update is required. Install it to continue using TrailMesh with the latest safety fixes."
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    PrimaryAction(text = "Install Now", onClick = onInstall)
    Spacer(modifier = Modifier.height(6.dp))
    if (update.forceUpdate) {
        TextButton(
            onClick = onEmergencyAccess,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Emergency SOS access",
                color = TrailMeshColors.EmergencyRed,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
    } else {
        TextButton(
            onClick = onLater,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Later",
                color = TrailMeshColors.TextMuted,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun PermissionRequiredContent(
    update: AppUpdate,
    onOpenSettings: () -> Unit,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onEmergencyAccess: () -> Unit
) {
    Text(
        text = "Android needs your permission before TrailMesh can install the update.",
        fontSize = 14.sp,
        color = Color(0xFF426063),
        lineHeight = 20.sp
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TrailMeshColors.CreamPrimary, TrailMeshShapes.CardSmall)
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = null,
            tint = TrailMeshColors.NatureGreenPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Tap Open Settings, enable \"Allow from this source\" for TrailMesh, then return here and tap Install.",
            fontSize = 12.sp,
            color = Color(0xFF426063),
            lineHeight = 18.sp
        )
    }
    if (update.forceUpdate) {
        Spacer(modifier = Modifier.height(12.dp))
        WarningBox(
            text = "This update is required because the installed version is no longer supported."
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    PrimaryAction(text = "Open Settings", onClick = onOpenSettings)
    Spacer(modifier = Modifier.height(8.dp))
    SecondaryAction(text = "I've Granted Permission", onClick = onInstall)
    Spacer(modifier = Modifier.height(6.dp))
    if (update.forceUpdate) {
        TextButton(
            onClick = onEmergencyAccess,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Emergency SOS access",
                color = TrailMeshColors.EmergencyRed,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
    } else {
        TextButton(
            onClick = onLater,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Later",
                color = TrailMeshColors.TextMuted,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun InstallingContent() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = TrailMeshColors.NatureGreenPrimary,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Complete the installation in Android's package installer. TrailMesh will detect the new version when you return.",
            fontSize = 14.sp,
            color = TrailMeshColors.TextDark,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun FailedContent(
    state: UpdateUiState.Failed,
    currentVersion: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onEmergencyAccess: () -> Unit
) {
    val update = state.update
    if (update != null) {
        VersionComparison(
            currentVersion = currentVersion,
            latestVersion = update.versionName
        )
        Spacer(modifier = Modifier.height(14.dp))
    }
    ErrorBox(message = state.message)
    if (update?.forceUpdate == true) {
        Spacer(modifier = Modifier.height(14.dp))
        WarningBox(
            text = "This update is required by the TrailMesh release."
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    if (state.canRetry) {
        PrimaryAction(text = "Retry", onClick = onRetry)
        Spacer(modifier = Modifier.height(6.dp))
    }
    if (update?.forceUpdate == true) {
        TextButton(
            onClick = onEmergencyAccess,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Emergency SOS access",
                color = TrailMeshColors.EmergencyRed,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
    } else {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Close",
                color = TrailMeshColors.TextMuted,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun InstalledContent(versionName: String, onDismiss: () -> Unit) {
    Text(
        text = "TrailMesh has been updated to version $versionName.",
        fontSize = 14.sp,
        color = Color(0xFF426063),
        lineHeight = 20.sp
    )
    Spacer(modifier = Modifier.height(20.dp))
    PrimaryAction(text = "OK", onClick = onDismiss)
}

@Composable
private fun VersionComparison(
    currentVersion: String,
    latestVersion: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TrailMeshColors.CreamPrimary, TrailMeshShapes.CardSmall)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VersionColumn(
            label = "CURRENT",
            version = currentVersion,
            modifier = Modifier.weight(1f),
            highlight = false
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(38.dp)
                .background(TrailMeshColors.BorderLight)
        )
        VersionColumn(
            label = "LATEST",
            version = latestVersion,
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
            highlight = true
        )
    }
}

@Composable
private fun VersionColumn(
    label: String,
    version: String,
    modifier: Modifier,
    highlight: Boolean
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = TrailMeshColors.TextMuted
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = version,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlight) {
                TrailMeshColors.NatureGreenPrimary
            } else {
                TrailMeshColors.TextDark
            }
        )
    }
}

@Composable
private fun ReleaseNotes(notes: String) {
    Text(
        text = "WHAT'S NEW",
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = TrailMeshColors.TextMuted
    )
    Spacer(modifier = Modifier.height(6.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 200.dp)
            .verticalScroll(rememberScrollState())
    ) {
        notes.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                val isBullet = line.startsWith("- ") ||
                    line.startsWith("* ") ||
                    line.startsWith("• ")
                Row(modifier = Modifier.padding(vertical = 2.dp)) {
                    if (isBullet) {
                        Text(
                            text = "•",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrailMeshColors.NatureGreenPrimary,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = line.drop(2).trim(),
                            fontSize = 13.sp,
                            color = Color(0xFF426063),
                            lineHeight = 19.sp
                        )
                    } else {
                        Text(
                            text = line,
                            fontSize = 13.sp,
                            color = Color(0xFF426063),
                            lineHeight = 19.sp
                        )
                    }
                }
            }
    }
}

@Composable
private fun WarningBox(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                TrailMeshColors.SunriseWarm.copy(alpha = 0.18f),
                TrailMeshShapes.CardSmall
            )
            .border(
                1.dp,
                TrailMeshColors.SunriseAmber.copy(alpha = 0.45f),
                TrailMeshShapes.CardSmall
            )
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = TrailMeshColors.SunriseAmber,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 12.sp,
            color = Color(0xFF6B4A12),
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun ErrorBox(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                TrailMeshColors.EmergencyRed.copy(alpha = 0.08f),
                TrailMeshShapes.CardSmall
            )
            .border(
                1.dp,
                TrailMeshColors.EmergencyRed.copy(alpha = 0.25f),
                TrailMeshShapes.CardSmall
            )
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = TrailMeshColors.EmergencyRed,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            fontSize = 12.sp,
            color = Color(0xFF7A1F26),
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun PrimaryAction(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = TrailMeshShapes.ButtonPrimary,
        colors = ButtonDefaults.buttonColors(
            containerColor = TrailMeshColors.NatureGreenPrimary,
            contentColor = Color.White
        )
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SecondaryAction(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = TrailMeshShapes.ButtonPrimary,
        border = BorderStroke(1.dp, TrailMeshColors.BorderLight),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = TrailMeshColors.TextDark
        )
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private data class UpdateDialogHeader(
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val iconBackground: Color,
    val iconTint: Color
)

private fun headerFor(state: UpdateUiState, currentVersion: String): UpdateDialogHeader {
    return when (state) {
        UpdateUiState.Idle -> UpdateDialogHeader(
            title = "TrailMesh Update",
            subtitle = null,
            icon = Icons.Default.Info,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        UpdateUiState.Checking -> UpdateDialogHeader(
            title = "Checking for Updates",
            subtitle = "Contacting GitHub Releases",
            icon = Icons.Default.Refresh,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        UpdateUiState.UpToDate -> UpdateDialogHeader(
            title = "TrailMesh Is Up to Date",
            subtitle = "Installed version $currentVersion",
            icon = Icons.Default.CheckCircle,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        is UpdateUiState.Available -> {
            if (state.update.forceUpdate) {
                UpdateDialogHeader(
                    title = "Update Required",
                    subtitle = "TrailMesh v${state.update.versionName} is required",
                    icon = Icons.Default.Warning,
                    iconBackground = TrailMeshColors.SunriseWarm.copy(alpha = 0.22f),
                    iconTint = TrailMeshColors.SunriseAmber
                )
            } else {
                UpdateDialogHeader(
                    title = "Update Available",
                    subtitle = "TrailMesh v${state.update.versionName} is ready to download",
                    icon = Icons.Default.Download,
                    iconBackground = TrailMeshColors.MintSoft,
                    iconTint = TrailMeshColors.NatureGreenPrimary
                )
            }
        }

        is UpdateUiState.Downloading -> UpdateDialogHeader(
            title = "Downloading Update",
            subtitle = "TrailMesh v${state.update.versionName}",
            icon = Icons.Default.Download,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        is UpdateUiState.Verifying -> UpdateDialogHeader(
            title = "Verifying Update",
            subtitle = "Checking integrity and signature",
            icon = Icons.Default.Refresh,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        is UpdateUiState.ReadyToInstall -> UpdateDialogHeader(
            title = "Ready to Install",
            subtitle = "TrailMesh v${state.update.versionName} is verified",
            icon = Icons.Default.CheckCircle,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        is UpdateUiState.PermissionRequired -> UpdateDialogHeader(
            title = "Allow App Installation",
            subtitle = "One Android setting is required",
            icon = Icons.Default.Settings,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        is UpdateUiState.Installing -> UpdateDialogHeader(
            title = "Installing TrailMesh",
            subtitle = "Complete the system installer prompt",
            icon = Icons.Default.CheckCircle,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )

        is UpdateUiState.Failed -> UpdateDialogHeader(
            title = if (state.update == null) "Update Check Failed" else "Update Failed",
            subtitle = if (state.update == null) {
                "The update check could not be completed"
            } else {
                "The update could not be completed"
            },
            icon = Icons.Default.Warning,
            iconBackground = TrailMeshColors.EmergencyRed.copy(alpha = 0.10f),
            iconTint = TrailMeshColors.EmergencyRed
        )

        is UpdateUiState.Installed -> UpdateDialogHeader(
            title = "Update Installed",
            subtitle = "TrailMesh v${state.versionName}",
            icon = Icons.Default.CheckCircle,
            iconBackground = TrailMeshColors.MintSoft,
            iconTint = TrailMeshColors.NatureGreenPrimary
        )
    }
}

private fun UpdateUiState.updateOrNull(): AppUpdate? = when (this) {
    is UpdateUiState.Available -> update
    is UpdateUiState.Downloading -> update
    is UpdateUiState.Verifying -> update
    is UpdateUiState.ReadyToInstall -> update
    is UpdateUiState.PermissionRequired -> update
    is UpdateUiState.Installing -> update
    is UpdateUiState.Failed -> update
    else -> null
}

private fun UpdateUiState.isForcedUpdate(): Boolean = updateOrNull()?.forceUpdate == true

private fun formatPublishedAt(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return try {
        val instant = Instant.parse(raw)
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(instant)
    } catch (e: Exception) {
        null
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kilobytes = bytes / 1024.0
    return if (kilobytes < 1024.0) {
        String.format(Locale.getDefault(), "%.0f KB", kilobytes)
    } else {
        String.format(Locale.getDefault(), "%.1f MB", kilobytes / 1024.0)
    }
}
