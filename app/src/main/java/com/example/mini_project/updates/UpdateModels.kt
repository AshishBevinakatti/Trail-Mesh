package com.example.mini_project.updates

/**
 * A validated MAJOR.MINOR.PATCH version. Android versionCode remains the
 * authoritative ordering value; this type is only used to reject malformed
 * metadata and obvious version-name downgrades.
 */
data class SemanticVersion(
    val major: Long,
    val minor: Long,
    val patch: Long
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        major.compareTo(other.major).let { if (it != 0) return it }
        minor.compareTo(other.minor).let { if (it != 0) return it }
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("^(\\d{1,9})\\.(\\d{1,9})\\.(\\d{1,9})$")

        fun parse(value: String): SemanticVersion? {
            val match = PATTERN.matchEntire(value.trim()) ?: return null
            return SemanticVersion(
                major = match.groupValues[1].toLong(),
                minor = match.groupValues[2].toLong(),
                patch = match.groupValues[3].toLong()
            )
        }

        fun parseTag(tag: String): SemanticVersion? {
            val normalized = tag.trim().removePrefix("v").removePrefix("V")
            return parse(normalized)
        }
    }
}

/** Installed application identity read from PackageManager. */
data class InstalledVersion(
    val versionCode: Long,
    val versionName: String
)

/**
 * Validated release metadata plus the resolved APK and checksum locations.
 * [forceUpdate] may be raised by UpdatePolicy when the installed version is
 * below the release's minimumSupportedVersionCode.
 */
data class AppUpdate(
    val versionName: String,
    val versionCode: Long,
    val releaseNotes: String,
    val downloadUrl: String,
    val forceUpdate: Boolean,
    val minimumSupportedVersionCode: Long,
    val apkFileName: String,
    val apkSha256: String,
    val apkSizeBytes: Long,
    val tagName: String,
    val releaseName: String,
    val publishedAt: String?
)

/** Download progress used by both DownloadManager polling and the dialog. */
data class DownloadProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0L) {
            (bytesDownloaded.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }

    val percent: Int
        get() = (fraction * 100f).toInt().coerceIn(0, 100)
}

/** User-facing failure with a retryability hint. */
sealed class UpdateError(
    val userMessage: String,
    val retryable: Boolean
) {
    data object NoReleases : UpdateError(
        userMessage = "No TrailMesh releases are available yet.",
        retryable = false
    )

    data object RateLimited : UpdateError(
        userMessage = "GitHub's release service is rate-limited right now. Please try again later.",
        retryable = true
    )

    data object Network : UpdateError(
        userMessage = "Could not reach GitHub. Check your internet connection and try again.",
        retryable = true
    )

    data object Server : UpdateError(
        userMessage = "GitHub is temporarily unavailable. Please try again later.",
        retryable = true
    )

    data class MissingAsset(val detail: String) : UpdateError(
        userMessage = "The latest release is missing a required file. $detail",
        retryable = false
    )

    data class InvalidRelease(val detail: String) : UpdateError(
        userMessage = "The latest release could not be verified. $detail",
        retryable = false
    )
}

sealed interface ReleaseFetchResult {
    data class Success(val update: AppUpdate) : ReleaseFetchResult
    data class Failure(val error: UpdateError) : ReleaseFetchResult
}

sealed interface UpdateDecision {
    data class Available(val update: AppUpdate) : UpdateDecision
    data class UpToDate(
        val installed: InstalledVersion,
        val latest: AppUpdate?
    ) : UpdateDecision

    data class Rejected(val reason: String) : UpdateDecision
}
