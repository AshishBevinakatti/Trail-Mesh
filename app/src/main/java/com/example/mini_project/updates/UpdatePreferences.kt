package com.example.mini_project.updates

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** Persisted update state: cooldown, postponement, and in-flight download. */
class UpdatePreferences(context: Context) {

    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var lastCheckAttemptMs: Long
        get() = preferences.getLong(KEY_LAST_CHECK_ATTEMPT, 0L)
        set(value) {
            preferences.edit().putLong(KEY_LAST_CHECK_ATTEMPT, value).apply()
        }

    /** Version code the user chose to postpone. Zero means nothing is dismissed. */
    var dismissedVersionCode: Long
        get() = preferences.getLong(KEY_DISMISSED_VERSION_CODE, 0L)
        set(value) {
            preferences.edit().putLong(KEY_DISMISSED_VERSION_CODE, value).apply()
        }

    @SuppressLint("ApplySharedPref")
    fun savePendingDownload(downloadId: Long, apkPath: String, update: AppUpdate) {
        // commit() is intentional: the download ID must survive an abrupt
        // process death so recovery can reattach to DownloadManager.
        preferences.edit()
            .putLong(KEY_PENDING_DOWNLOAD_ID, downloadId)
            .putString(KEY_PENDING_APK_PATH, apkPath)
            .putString(KEY_PENDING_UPDATE_JSON, encodeUpdate(update))
            .commit()
    }

    fun getPendingDownload(): PendingDownload? {
        val downloadId = preferences.getLong(KEY_PENDING_DOWNLOAD_ID, -1L)
        val apkPath = preferences.getString(KEY_PENDING_APK_PATH, null)
        val json = preferences.getString(KEY_PENDING_UPDATE_JSON, null)
        if (downloadId <= 0L || apkPath.isNullOrBlank() || json.isNullOrBlank()) return null

        val update = decodeUpdate(json)
        if (update == null) {
            clearPendingDownload()
            return null
        }
        return PendingDownload(downloadId = downloadId, apkPath = apkPath, update = update)
    }

    @SuppressLint("ApplySharedPref")
    fun clearPendingDownload() {
        preferences.edit()
            .remove(KEY_PENDING_DOWNLOAD_ID)
            .remove(KEY_PENDING_APK_PATH)
            .remove(KEY_PENDING_UPDATE_JSON)
            .commit()
    }

    private fun encodeUpdate(update: AppUpdate): String = JSONObject().apply {
        put("versionName", update.versionName)
        put("versionCode", update.versionCode)
        put("releaseNotes", update.releaseNotes)
        put("downloadUrl", update.downloadUrl)
        put("forceUpdate", update.forceUpdate)
        put("minimumSupportedVersionCode", update.minimumSupportedVersionCode)
        put("apkFileName", update.apkFileName)
        put("apkSha256", update.apkSha256)
        put("apkSizeBytes", update.apkSizeBytes)
        put("tagName", update.tagName)
        put("releaseName", update.releaseName)
        put("publishedAt", update.publishedAt ?: JSONObject.NULL)
    }.toString()

    private fun decodeUpdate(raw: String): AppUpdate? {
        return try {
            val json = JSONObject(raw)
            val versionName = json.optString("versionName").trim()
            val versionCode = json.optLong("versionCode", -1L)
            val downloadUrl = json.optString("downloadUrl").trim()
            val apkFileName = json.optString("apkFileName").trim()
            val apkSha256 = json.optString("apkSha256").trim().lowercase()
            val apkSizeBytes = json.optLong("apkSizeBytes", -1L)
            val minimumSupportedVersionCode = json.optLong("minimumSupportedVersionCode", -1L)
            val tagName = json.optString("tagName").trim()
            val releaseName = json.optString("releaseName").trim()
            val releaseNotes = json.optString("releaseNotes")
            val publishedAt = if (json.isNull("publishedAt")) {
                null
            } else {
                json.optString("publishedAt").takeIf { it.isNotBlank() }
            }

            if (versionName.isBlank() ||
                SemanticVersion.parse(versionName) == null ||
                versionCode <= 0L ||
                versionCode > UpdateConfig.MAX_VERSION_CODE ||
                downloadUrl.isBlank() ||
                !downloadUrl.startsWith("https://", ignoreCase = true) ||
                apkFileName.isBlank() ||
                !SHA256_PATTERN.matches(apkSha256) ||
                apkSizeBytes <= 0L ||
                apkSizeBytes > UpdateConfig.MAX_APK_BYTES ||
                minimumSupportedVersionCode < 0L ||
                minimumSupportedVersionCode > versionCode ||
                tagName.isBlank()
            ) {
                return null
            }

            AppUpdate(
                versionName = versionName,
                versionCode = versionCode,
                releaseNotes = releaseNotes,
                downloadUrl = downloadUrl,
                forceUpdate = json.optBoolean("forceUpdate", false),
                minimumSupportedVersionCode = minimumSupportedVersionCode,
                apkFileName = apkFileName,
                apkSha256 = apkSha256,
                apkSizeBytes = apkSizeBytes,
                tagName = tagName,
                releaseName = releaseName.ifBlank { "TrailMesh v$versionName" },
                publishedAt = publishedAt
            )
        } catch (e: Exception) {
            null
        }
    }

    data class PendingDownload(
        val downloadId: Long,
        val apkPath: String,
        val update: AppUpdate
    )

    companion object {
        private const val PREFS_NAME = "trailmesh_update_prefs"
        private const val KEY_LAST_CHECK_ATTEMPT = "last_check_attempt_ms"
        private const val KEY_DISMISSED_VERSION_CODE = "dismissed_version_code"
        private const val KEY_PENDING_DOWNLOAD_ID = "pending_download_id"
        private const val KEY_PENDING_APK_PATH = "pending_apk_path"
        private const val KEY_PENDING_UPDATE_JSON = "pending_update_json"
        private val SHA256_PATTERN = Regex("^[a-f0-9]{64}$")
    }
}
