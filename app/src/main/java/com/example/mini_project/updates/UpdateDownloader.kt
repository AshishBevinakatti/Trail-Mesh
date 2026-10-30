package com.example.mini_project.updates

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Wraps Android DownloadManager. Completion is observed by polling the
 * DownloadManager cursor, which is lifecycle-safe and avoids deprecated
 * registerReceiver flags. The download ID is persisted by UpdatePreferences so
 * progress can be recovered after process death.
 */
class UpdateDownloader(private val context: Context) {

    private val downloadManager: DownloadManager? =
        context.getSystemService(DownloadManager::class.java)

    fun enqueue(update: AppUpdate): DownloadStartResult {
        val manager = downloadManager
            ?: return DownloadStartResult.Failure(
                "The system download service is unavailable on this device.",
                retryable = false
            )

        val downloadUri = update.downloadUrl.toUri()
        if (!downloadUri.scheme.equals("https", ignoreCase = true) ||
            downloadUri.host.isNullOrBlank()
        ) {
            return DownloadStartResult.Failure(
                "The update download URL is not secure.",
                retryable = false
            )
        }

        val apkFile = resolveApkFile(update)
            ?: return DownloadStartResult.Failure(
                "TrailMesh could not access its update download folder.",
                retryable = false
            )

        if (apkFile.exists() && !apkFile.delete()) {
            return DownloadStartResult.Failure(
                "The previous update download could not be replaced. Please try again.",
                retryable = true
            )
        }

        val availableBytes = try {
            StatFs(apkFile.parentFile?.absolutePath ?: return DownloadStartResult.Failure(
                "The update download folder is unavailable.",
                retryable = false
            )).availableBytes
        } catch (e: Exception) {
            -1L
        }
        if (availableBytes >= 0L &&
            update.apkSizeBytes > 0L &&
            availableBytes < update.apkSizeBytes + UpdateConfig.MIN_FREE_SPACE_BYTES
        ) {
            return DownloadStartResult.Failure(
                "Not enough free storage to download the update. Free up space and try again.",
                retryable = true
            )
        }

        val request = try {
            DownloadManager.Request(downloadUri).apply {
                setTitle("TrailMesh ${update.versionName}")
                setDescription("Downloading update from GitHub Releases")
                setMimeType(UpdateConfig.APK_MIME_TYPE)
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    "${UpdateConfig.DOWNLOAD_DIRECTORY}/${apkFile.name}"
                )
                addRequestHeader("Accept", UpdateConfig.GITHUB_ASSET_ACCEPT)
                addRequestHeader("User-Agent", UpdateConfig.USER_AGENT)
            }
        } catch (e: Exception) {
            return DownloadStartResult.Failure(
                "The update download could not be prepared. Please try again.",
                retryable = true
            )
        }

        return try {
            val downloadId = manager.enqueue(request)
            if (downloadId <= 0L) {
                DownloadStartResult.Failure(
                    "The system could not start the update download.",
                    retryable = true
                )
            } else {
                DownloadStartResult.Started(downloadId = downloadId, apkFile = apkFile)
            }
        } catch (e: Exception) {
            DownloadStartResult.Failure(
                "The system could not start the update download. Please try again.",
                retryable = true
            )
        }
    }

    suspend fun monitor(
        downloadId: Long,
        update: AppUpdate,
        onProgress: (DownloadProgress) -> Unit
    ): DownloadResult {
        while (currentCoroutineContext().isActive) {
            val status = withContext(Dispatchers.IO) { query(downloadId) }
                ?: return DownloadResult.Failed(
                    "The system removed the update download. Please try again.",
                    retryable = true
                )

            val expectedBytes = if (update.apkSizeBytes > 0L) update.apkSizeBytes else 0L
            val totalBytes = if (status.totalBytes > 0L) status.totalBytes else expectedBytes
            val downloadedBytes = status.bytesDownloaded.coerceAtLeast(0L)
            onProgress(DownloadProgress(downloadedBytes, totalBytes))

            when (status.status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val apkFile = resolveApkFile(update)
                        ?: return DownloadResult.Failed(
                            "The downloaded update file could not be located.",
                            retryable = true
                        )
                    if (!apkFile.isFile || apkFile.length() <= 0L) {
                        return DownloadResult.Failed(
                            "The downloaded update file is missing or empty. Please try again.",
                            retryable = true
                        )
                    }
                    if (expectedBytes > 0L && apkFile.length() != expectedBytes) {
                        return DownloadResult.Failed(
                            "The update download is incomplete or corrupted. Please try again.",
                            retryable = true
                        )
                    }
                    onProgress(
                        DownloadProgress(
                            bytesDownloaded = apkFile.length(),
                            totalBytes = totalBytes.coerceAtLeast(apkFile.length())
                        )
                    )
                    return DownloadResult.Completed
                }

                DownloadManager.STATUS_FAILED -> {
                    return DownloadResult.Failed(
                        message = failureMessage(status.reason),
                        retryable = true
                    )
                }

                else -> delay(UpdateConfig.DOWNLOAD_MONITOR_INTERVAL_MS)
            }
        }
        return DownloadResult.Cancelled
    }

    fun query(downloadId: Long): DownloadStatus? {
        val manager = downloadManager ?: return null
        val cursor = try {
            manager.query(DownloadManager.Query().setFilterById(downloadId))
        } catch (e: Exception) {
            return null
        } ?: return null

        return try {
            cursor.use {
                if (!it.moveToFirst()) return@use null
                val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded = it.getLong(
                    it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                )
                val total = it.getLong(
                    it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                )
                val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                val localUri = it.getString(
                    it.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)
                )
                DownloadStatus(
                    status = status,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    reason = reason,
                    localUri = localUri
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    fun cancel(downloadId: Long) {
        try {
            downloadManager?.remove(downloadId)
        } catch (e: Exception) {
            // The download may already have reached a terminal state.
        }
    }

    fun deleteDownloadedFile(update: AppUpdate) {
        try {
            resolveApkFile(update)?.delete()
        } catch (e: Exception) {
            // Best-effort cleanup; a stale APK is never installed without
            // checksum, package name, and signature verification.
        }
    }

    fun apkFile(update: AppUpdate): File? = resolveApkFile(update)

    private fun resolveApkFile(update: AppUpdate): File? {
        val baseDirectory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: return null
        val updatesDirectory = File(baseDirectory, UpdateConfig.DOWNLOAD_DIRECTORY)
        if (!updatesDirectory.exists() && !updatesDirectory.mkdirs()) return null
        if (!updatesDirectory.isDirectory) return null

        val apkFile = File(updatesDirectory, "trailmesh-${update.versionCode}.apk")
        return try {
            val canonicalDirectory = updatesDirectory.canonicalFile
            val canonicalFile = apkFile.canonicalFile
            val expectedPrefix = canonicalDirectory.path + File.separator
            if (canonicalFile.path.startsWith(expectedPrefix)) canonicalFile else null
        } catch (e: Exception) {
            null
        }
    }

    private fun failureMessage(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE ->
            "Not enough free storage to download the update. Free up space and try again."
        DownloadManager.ERROR_FILE_ALREADY_EXISTS ->
            "The update download file already exists. Please try again."
        DownloadManager.ERROR_HTTP_DATA_ERROR ->
            "The download was interrupted. Check your connection and try again."
        DownloadManager.ERROR_TOO_MANY_REDIRECTS,
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE ->
            "GitHub returned an unexpected response. Please try again later."
        DownloadManager.ERROR_CANNOT_RESUME ->
            "The interrupted download could not be resumed. Please try again."
        DownloadManager.ERROR_DEVICE_NOT_FOUND ->
            "The download storage is unavailable on this device."
        else ->
            "The update download failed. Please try again."
    }
}

sealed interface DownloadStartResult {
    data class Started(val downloadId: Long, val apkFile: File) : DownloadStartResult
    data class Failure(val message: String, val retryable: Boolean) : DownloadStartResult
}

sealed interface DownloadResult {
    data object Completed : DownloadResult
    data object Cancelled : DownloadResult
    data class Failed(val message: String, val retryable: Boolean) : DownloadResult
}

data class DownloadStatus(
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val reason: Int,
    val localUri: String?
)
