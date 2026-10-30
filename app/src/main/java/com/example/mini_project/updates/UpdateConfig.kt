package com.example.mini_project.updates

/**
 * Single source of truth for GitHub-based OTA configuration.
 *
 * The repository must be public: the updater intentionally uses the
 * unauthenticated GitHub REST API and never embeds a personal access token.
 */
object UpdateConfig {

    /** GitHub account or organization that owns the TrailMesh repository. */
    const val GITHUB_OWNER = "AshishBevinakatti"

    /** Public release repository that hosts TrailMesh GitHub Releases. */
    const val GITHUB_REPOSITORY = "TrailMesh-Releases"

    /** Release tag format: vMAJOR.MINOR.PATCH (for example v1.1.0). */
    const val RELEASE_TAG_PREFIX = "v"

    /** Metadata asset attached to every release. */
    const val METADATA_ASSET_NAME = "update.json"

    /** Default APK asset name used when update.json omits apkFileName. */
    const val DEFAULT_APK_ASSET_NAME = "trailmesh.apk"

    /** Automatic checks are limited to once every six hours. */
    const val AUTO_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L

    /** A forced-update dialog may be bypassed for emergency use for 15 minutes. */
    const val EMERGENCY_BYPASS_MS = 15L * 60L * 1000L

    /** DownloadManager progress polling interval. */
    const val DOWNLOAD_MONITOR_INTERVAL_MS = 500L

    /** Directory, relative to the app-specific external files root. */
    const val DOWNLOAD_DIRECTORY = "updates"

    /** Android's documented upper bound for versionCode. */
    const val MAX_VERSION_CODE = 2_100_000_000L

    /** Refuse to install an APK larger than this even if a release claims it. */
    const val MAX_APK_BYTES = 250L * 1024L * 1024L

    /** User-Agent required by the GitHub API. */
    const val USER_AGENT = "TrailMesh-Android-Updater"

    /** API media type. */
    const val GITHUB_API_ACCEPT = "application/vnd.github+json"

    /** Raw release asset media type. */
    const val GITHUB_ASSET_ACCEPT = "application/octet-stream"

    const val GITHUB_API_VERSION = "2022-11-28"

    /** Maximum accepted API response body. */
    const val MAX_API_RESPONSE_BYTES = 512 * 1024

    /** Maximum accepted update.json body. */
    const val MAX_METADATA_RESPONSE_BYTES = 256 * 1024

    /** Maximum accepted checksum file body. */
    const val MAX_CHECKSUM_RESPONSE_BYTES = 8 * 1024

    /** Free space reserved beyond the APK size before starting a download. */
    const val MIN_FREE_SPACE_BYTES = 10L * 1024L * 1024L

    /** FileProvider authority suffix declared in AndroidManifest.xml. */
    const val FILE_PROVIDER_SUFFIX = ".fileprovider"

    /** MIME type accepted by Android's package installer. */
    const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    val latestReleaseApiUrl: String
        get() = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPOSITORY/releases/latest"
}
