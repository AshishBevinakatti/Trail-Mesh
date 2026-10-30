package com.example.mini_project.updates

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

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
                retryable = false,
                allowDirectFallback = true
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

        if (!hasEnoughFreeSpace(apkFile.parentFile, update.apkSizeBytes)) {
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
                // Some devices spend the whole download in PENDING when the
                // user is roaming. An update is user-initiated and explicit,
                // so allow it instead of appearing stuck at 0%.
                setAllowedOverRoaming(true)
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
                retryable = true,
                allowDirectFallback = true
            )
        }

        return try {
            val downloadId = manager.enqueue(request)
            if (downloadId <= 0L) {
                DownloadStartResult.Failure(
                    "The system could not start the update download.",
                    retryable = true,
                    allowDirectFallback = true
                )
            } else {
                DownloadStartResult.Started(downloadId = downloadId, apkFile = apkFile)
            }
        } catch (e: Exception) {
            DownloadStartResult.Failure(
                "The system could not start the update download. Please try again.",
                retryable = true,
                allowDirectFallback = true
            )
        }
    }

    suspend fun monitor(
        downloadId: Long,
        update: AppUpdate,
        onProgress: (DownloadProgress) -> Unit
    ): DownloadResult {
        val startedAt = System.currentTimeMillis()
        var lastBytes = -1L
        var lastProgressAt = startedAt
        var sawProgress = false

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

            val now = System.currentTimeMillis()
            if (downloadedBytes > lastBytes) {
                if (downloadedBytes > 0L) sawProgress = true
                lastBytes = downloadedBytes
                lastProgressAt = now
            }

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

                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_PAUSED,
                DownloadManager.STATUS_RUNNING -> {
                    val complete = totalBytes > 0L && downloadedBytes >= totalBytes
                    // Some OEM download managers accept the request but never
                    // leave PENDING, and some pause forever on restrictive
                    // networks. Fall back to an in-app stream instead of
                    // showing 0% indefinitely.
                    if (shouldFallbackToDirect(
                            isActiveDownload = true,
                            complete = complete,
                            nowMs = now,
                            lastProgressAtMs = lastProgressAt,
                            stallTimeoutMs = STALL_TIMEOUT_MS
                        )
                    ) {
                        Log.w(
                            TAG,
                            "DownloadManager stalled at $downloadedBytes/$totalBytes bytes " +
                                "after ${now - startedAt} ms (sawProgress=$sawProgress)"
                        )
                        return DownloadResult.Stalled
                    }
                    delay(UpdateConfig.DOWNLOAD_MONITOR_INTERVAL_MS)
                }

                else -> delay(UpdateConfig.DOWNLOAD_MONITOR_INTERVAL_MS)
            }
        }
        return DownloadResult.Cancelled
    }

    /**
     * In-app HTTPS download used when DownloadManager stalls or is disabled
     * by the device vendor. It streams directly to a `.part` file, reports
     * real progress, and resumes with an HTTP Range request when a previous
     * attempt was interrupted.
     */
    suspend fun downloadDirect(
        update: AppUpdate,
        onProgress: (DownloadProgress) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val target = resolveApkFile(update)
            ?: return@withContext DownloadResult.Failed(
                "TrailMesh could not access its update download folder.",
                retryable = false
            )
        val partial = File(target.absolutePath + PART_SUFFIX)
        var connection: HttpURLConnection? = null

        try {
            var existingBytes = if (partial.isFile) partial.length() else 0L
            if (update.apkSizeBytes > 0L && existingBytes > update.apkSizeBytes) {
                partial.delete()
                existingBytes = 0L
            }
            val remainingBytes = if (update.apkSizeBytes > 0L) {
                (update.apkSizeBytes - existingBytes).coerceAtLeast(0L)
            } else {
                0L
            }
            if (!hasEnoughFreeSpace(target.parentFile, remainingBytes)) {
                return@withContext DownloadResult.Failed(
                    "Not enough free storage to download the update. Free up space and try again.",
                    retryable = true
                )
            }

            var url = URL(update.downloadUrl)
            if (!isAllowedUpdateDownloadUrl(url)) {
                return@withContext DownloadResult.Failed(
                    "The update download URL is not secure.",
                    retryable = false
                )
            }
            var redirects = 0
            var responseCode: Int
            while (true) {
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    useCaches = false
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", UpdateConfig.USER_AGENT)
                    setRequestProperty("Accept", UpdateConfig.GITHUB_ASSET_ACCEPT)
                    setRequestProperty("Accept-Encoding", "identity")
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                connection = conn
                responseCode = conn.responseCode

                if (responseCode in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    connection = null
                    if (location.isNullOrBlank() || ++redirects > MAX_REDIRECTS) {
                        return@withContext DownloadResult.Failed(
                            "GitHub returned an invalid download redirect. Please try again.",
                            retryable = true
                        )
                    }
                    val nextUrl = URL(url, location)
                    if (!isAllowedUpdateDownloadUrl(nextUrl)) {
                        return@withContext DownloadResult.Failed(
                            "GitHub returned an untrusted download redirect. Please try again.",
                            retryable = false
                        )
                    }
                    url = nextUrl
                    continue
                }

                if (responseCode == 416 && existingBytes > 0L) {
                    // The server rejected our resume offset (for example after
                    // the release asset was replaced). Start over once.
                    conn.disconnect()
                    connection = null
                    partial.delete()
                    existingBytes = 0L
                    redirects = 0
                    continue
                }
                break
            }

            if (responseCode != HttpURLConnection.HTTP_OK &&
                responseCode != HttpURLConnection.HTTP_PARTIAL
            ) {
                return@withContext httpFailure(responseCode)
            }

            val conn = connection
                ?: return@withContext DownloadResult.Failed(
                    "The update connection was lost. Please try again.",
                    retryable = true
                )
            val responseLength = conn.contentLengthLong
            if (responseCode == HttpURLConnection.HTTP_OK && existingBytes > 0L) {
                // The server ignored Range, so restart instead of appending
                // duplicate bytes to the partial file.
                partial.delete()
                existingBytes = 0L
            }

            val totalBytes = when {
                responseCode == HttpURLConnection.HTTP_PARTIAL && responseLength > 0L ->
                    existingBytes + responseLength
                responseLength > 0L -> responseLength
                update.apkSizeBytes > 0L -> update.apkSizeBytes
                else -> 0L
            }
            if (totalBytes > UpdateConfig.MAX_APK_BYTES) {
                return@withContext DownloadResult.Failed(
                    "The update file is larger than expected. Please try again later.",
                    retryable = false
                )
            }
            if (totalBytes > 0L && existingBytes > totalBytes) {
                partial.delete()
                return@withContext DownloadResult.Failed(
                    "The partial update file is invalid. Please try again.",
                    retryable = true
                )
            }

            val append = responseCode == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            var downloadedBytes = existingBytes
            onProgress(DownloadProgress(downloadedBytes, totalBytes))
            FileOutputStream(partial, append).use { output ->
                conn.inputStream.use { input ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                    var lastProgressAt = 0L
                    while (currentCoroutineContext().isActive) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        val now = System.currentTimeMillis()
                        if (now - lastProgressAt >= PROGRESS_INTERVAL_MS) {
                            onProgress(DownloadProgress(downloadedBytes, totalBytes))
                            lastProgressAt = now
                        }
                    }
                }
            }

            if (!currentCoroutineContext().isActive) {
                return@withContext DownloadResult.Cancelled
            }

            val expectedBytes = if (update.apkSizeBytes > 0L) {
                update.apkSizeBytes
            } else {
                downloadedBytes
            }
            if (downloadedBytes != expectedBytes || partial.length() != expectedBytes) {
                return@withContext DownloadResult.Failed(
                    "The update download is incomplete. Please try again.",
                    retryable = true
                )
            }

            if (target.exists() && !target.delete()) {
                return@withContext DownloadResult.Failed(
                    "The previous update file could not be replaced. Please try again.",
                    retryable = true
                )
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            onProgress(DownloadProgress(target.length(), target.length()))
            DownloadResult.Completed
        } catch (e: SocketTimeoutException) {
            DownloadResult.Failed(
                "The update download timed out. Check your connection and try again.",
                retryable = true
            )
        } catch (e: IOException) {
            if (!currentCoroutineContext().isActive) {
                DownloadResult.Cancelled
            } else {
                DownloadResult.Failed(
                    "The update download was interrupted. Check your connection and try again.",
                    retryable = true
                )
            }
        } catch (e: Exception) {
            if (!currentCoroutineContext().isActive) {
                DownloadResult.Cancelled
            } else {
                DownloadResult.Failed(
                    "The update download could not be completed. Please try again.",
                    retryable = true
                )
            }
        } finally {
            connection?.disconnect()
        }
    }

    fun hasPartialDownload(update: AppUpdate): Boolean {
        val target = resolveApkFile(update) ?: return false
        val partial = File(target.absolutePath + PART_SUFFIX)
        return partial.isFile &&
            partial.length() > 0L &&
            (update.apkSizeBytes <= 0L || partial.length() < update.apkSizeBytes)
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
            val apkFile = resolveApkFile(update) ?: return
            apkFile.delete()
            File(apkFile.absolutePath + PART_SUFFIX).delete()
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

    private fun hasEnoughFreeSpace(directory: File?, requiredBytes: Long): Boolean {
        if (requiredBytes <= 0L) return true
        val path = directory?.absolutePath ?: return false
        return try {
            StatFs(path).availableBytes >= requiredBytes + UpdateConfig.MIN_FREE_SPACE_BYTES
        } catch (e: Exception) {
            // Never block an update because free-space reporting failed.
            true
        }
    }

    private fun httpFailure(code: Int): DownloadResult.Failed = when {
        code == HttpURLConnection.HTTP_FORBIDDEN || code == 429 ->
            DownloadResult.Failed(
                "GitHub is rate-limiting the update download. Please try again later.",
                retryable = true
            )
        code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE ->
            DownloadResult.Failed(
                "The update file is no longer available. Check for updates again.",
                retryable = false
            )
        code in 500..599 ->
            DownloadResult.Failed(
                "GitHub is temporarily unavailable. Please try again later.",
                retryable = true
            )
        else ->
            DownloadResult.Failed(
                "The update download failed (HTTP $code). Please try again.",
                retryable = true
            )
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

    private companion object {
        private const val TAG = "UpdateDownloader"

        /** No byte progress for this long means the system download is stuck. */
        private const val STALL_TIMEOUT_MS = 15_000L

        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 5
        private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
        private const val PROGRESS_INTERVAL_MS = 150L
        private const val PART_SUFFIX = ".part"
    }
}

/**
 * Returns true when an active system download has made no byte progress for
 * [stallTimeoutMs]. Such a download is stuck and should be replaced by the
 * in-app HTTPS downloader.
 */
internal fun shouldFallbackToDirect(
    isActiveDownload: Boolean,
    complete: Boolean,
    nowMs: Long,
    lastProgressAtMs: Long,
    stallTimeoutMs: Long
): Boolean {
    if (!isActiveDownload || complete) return false
    return nowMs - lastProgressAtMs >= stallTimeoutMs
}

/** HTTPS GitHub hosts accepted by the direct downloader and its redirects. */
internal fun isAllowedUpdateDownloadUrl(url: URL): Boolean {
    if (!url.protocol.equals("https", ignoreCase = true)) return false
    if (!url.userInfo.isNullOrBlank()) return false
    if (url.port != -1 && url.port != HTTPS_PORT) return false
    val host = url.host?.lowercase() ?: return false
    return host == "github.com" ||
        host == "www.github.com" ||
        host.endsWith(".githubusercontent.com")
}

private const val HTTPS_PORT = 443

sealed interface DownloadStartResult {
    data class Started(val downloadId: Long, val apkFile: File) : DownloadStartResult
    data class Failure(
        val message: String,
        val retryable: Boolean,
        val allowDirectFallback: Boolean = false
    ) : DownloadStartResult
}

sealed interface DownloadResult {
    data object Completed : DownloadResult
    data object Cancelled : DownloadResult
    data object Stalled : DownloadResult
    data class Failed(val message: String, val retryable: Boolean) : DownloadResult
}

data class DownloadStatus(
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val reason: Int,
    val localUri: String?
)
