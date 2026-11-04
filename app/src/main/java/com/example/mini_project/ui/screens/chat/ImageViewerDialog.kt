package com.example.mini_project.ui.screens.chat

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.mini_project.transfer.image.ImageExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen chat photo viewer with pinch-to-zoom, pan and gallery export.
 */
@Composable
internal fun ImageViewerDialog(path: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bitmap = rememberChatBitmap(path)

    var transform by remember(path) { mutableStateOf(ImageZoomTransform()) }
    var isSaving by remember(path) { mutableStateOf(false) }

    fun saveImage() {
        if (isSaving) return
        isSaving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ImageExporter.saveToGallery(context, path)
            }
            isSaving = false
            val message = result.fold(
                onSuccess = { "Saved to Pictures/TrailMesh" },
                onFailure = { error ->
                    "Could not save photo" +
                        error.message?.let { ": $it" }.orEmpty()
                }
            )
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            saveImage()
        } else {
            Toast.makeText(
                context,
                "Storage permission is needed to save photos on this Android version",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestSave() {
        val needsLegacyPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED

        if (needsLegacyPermission) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            saveImage()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
            val imageSize = bitmap?.let { IntSize(it.width, it.height) } ?: IntSize.Zero
            val displaySize = ImageZoomMath.fittedSize(viewport, imageSize)
            val density = LocalDensity.current

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(viewport, imageSize) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            transform = ImageZoomMath.onTransform(
                                current = transform,
                                centroid = centroid,
                                pan = pan,
                                zoom = zoom,
                                viewport = viewport,
                                image = imageSize
                            )
                        }
                    }
                    .pointerInput(viewport, imageSize) {
                        detectTapGestures(
                            onTap = {
                                if (transform.isAtFitScale) onDismiss()
                            },
                            onDoubleTap = { position ->
                                transform = ImageZoomMath.onDoubleTap(
                                    current = transform,
                                    position = position,
                                    viewport = viewport,
                                    image = imageSize
                                )
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null && displaySize.width > 0 && displaySize.height > 0) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(
                                width = with(density) { displaySize.width.toDp() },
                                height = with(density) { displaySize.height.toDp() }
                            )
                            .graphicsLayer {
                                scaleX = transform.scale
                                scaleY = transform.scale
                                translationX = transform.offset.x
                                translationY = transform.offset.y
                            }
                    )
                } else {
                    Text("Photo unavailable", color = Color.White)
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close photo",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isSaving) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    }
                } else {
                    IconButton(
                        onClick = { requestSave() },
                        enabled = bitmap != null
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Save photo to gallery",
                            tint = if (bitmap != null) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.4f)
                            }
                        )
                    }
                }
            }

            if (transform.isAtFitScale) {
                Text(
                    text = "Pinch to zoom · Double-tap to zoom",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp)
                        .background(
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}
