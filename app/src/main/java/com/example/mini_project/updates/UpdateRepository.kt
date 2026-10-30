package com.example.mini_project.updates

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL

/**
 * Fetches the latest public GitHub Release and validates every field the
 * updater relies on. The repository deliberately uses HttpURLConnection:
 * TrailMesh has no networking library, and adding OkHttp/Retrofit is not
 * necessary for two small JSON/text requests.
 */
class UpdateRepository(
    private val owner: String = UpdateConfig.GITHUB_OWNER,
    private val repository: String = UpdateConfig.GITHUB_REPOSITORY,
    private val fetcher: UpdateHttpFetcher = UrlConnectionUpdateHttpFetcher()
) {

    suspend fun fetchLatestRelease(): ReleaseFetchResult = withContext(Dispatchers.IO) {
        try {
            ReleaseFetchResult.Success(loadLatestRelease())
        } catch (e: CancellationException) {
            throw e
        } catch (e: UpdateFailureException) {
            ReleaseFetchResult.Failure(e.error)
        } catch (e: SocketTimeoutException) {
            ReleaseFetchResult.Failure(UpdateError.Network)
        } catch (e: IOException) {
            ReleaseFetchResult.Failure(UpdateError.Network)
        } catch (e: JSONException) {
            ReleaseFetchResult.Failure(
                UpdateError.InvalidRelease("The release metadata is not valid JSON.")
            )
        } catch (e: Exception) {
            ReleaseFetchResult.Failure(
                UpdateError.InvalidRelease("Unexpected error while reading the release.")
            )
        }
    }

    private fun loadLatestRelease(): AppUpdate {
        val apiResponse = fetcher.get(
            url = "https://api.github.com/repos/$owner/$repository/releases/latest",
            accept = UpdateConfig.GITHUB_API_ACCEPT,
            maxBytes = UpdateConfig.MAX_API_RESPONSE_BYTES
        )
        val releaseJson = parseApiResponse(apiResponse)

        if (releaseJson.optBoolean("draft", false) ||
            releaseJson.optBoolean("prerelease", false)
        ) {
            throw invalid("GitHub returned a draft or prerelease.")
        }

        val tagName = releaseJson.optString("tag_name").trim()
        val tagVersion = SemanticVersion.parseTag(tagName)
            ?: throw invalid("Release tag '$tagName' is not vMAJOR.MINOR.PATCH.")

        val assets = parseAssets(releaseJson.optJSONArray("assets"))
        val metadataAsset = assets.firstOrNull { it.name == UpdateConfig.METADATA_ASSET_NAME }
            ?: throw UpdateFailureException(
                UpdateError.MissingAsset("${UpdateConfig.METADATA_ASSET_NAME} was not found.")
            )
        if (metadataAsset.size <= 0L) {
            throw invalid("${UpdateConfig.METADATA_ASSET_NAME} is empty.")
        }
        if (metadataAsset.size > UpdateConfig.MAX_METADATA_RESPONSE_BYTES) {
            throw invalid("${UpdateConfig.METADATA_ASSET_NAME} is too large.")
        }

        val metadataUrl = validateAssetUrl(metadataAsset.downloadUrl)
        val metadataResponse = fetcher.get(
            url = metadataUrl,
            accept = UpdateConfig.GITHUB_ASSET_ACCEPT,
            maxBytes = UpdateConfig.MAX_METADATA_RESPONSE_BYTES
        )
        val metadataText = requireAssetBody(metadataResponse, UpdateConfig.METADATA_ASSET_NAME)
        val metadata = try {
            JSONObject(metadataText)
        } catch (e: JSONException) {
            throw invalid("${UpdateConfig.METADATA_ASSET_NAME} is not valid JSON.")
        }

        val versionName = metadata.optStringOrEmpty("versionName")
        val metadataVersion = SemanticVersion.parse(versionName)
            ?: throw invalid("update.json versionName must be MAJOR.MINOR.PATCH.")
        if (metadataVersion != tagVersion) {
            throw invalid("update.json versionName does not match release tag '$tagName'.")
        }

        val versionCode = readRequiredLong(metadata, "versionCode")
        if (versionCode <= 0L || versionCode > UpdateConfig.MAX_VERSION_CODE) {
            throw invalid("update.json versionCode is outside Android's supported range.")
        }

        val apkFileName = metadata.optStringOrEmpty("apkFileName")
            .ifBlank { UpdateConfig.DEFAULT_APK_ASSET_NAME }
        if (!isSafeApkFileName(apkFileName)) {
            throw invalid("update.json apkFileName is not a safe APK file name.")
        }

        val apkAsset = assets.firstOrNull { it.name == apkFileName }
            ?: throw UpdateFailureException(
                UpdateError.MissingAsset("$apkFileName was not found in the release.")
            )
        if (apkAsset.size <= 0L) {
            throw invalid("The APK asset is empty.")
        }
        if (apkAsset.size > UpdateConfig.MAX_APK_BYTES) {
            throw invalid("The APK asset is larger than TrailMesh allows.")
        }
        val apkUrl = validateAssetUrl(apkAsset.downloadUrl)

        val minimumSupportedVersionCode = readOptionalLong(
            metadata,
            "minimumSupportedVersionCode",
            defaultValue = 1L
        )
        if (minimumSupportedVersionCode < 0L || minimumSupportedVersionCode > versionCode) {
            throw invalid("update.json minimumSupportedVersionCode is invalid.")
        }

        val releaseNotes = metadata.optStringOrEmpty("releaseNotes")
            .ifBlank { releaseJson.optStringOrEmpty("body") }
            .ifBlank { "Performance improvements and bug fixes." }
            .take(MAX_RELEASE_NOTES_LENGTH)

        val metadataChecksum = metadata.optStringOrEmpty("apkSha256").lowercase()
            .takeIf { it.isNotBlank() }
        if (metadataChecksum != null && !SHA256_PATTERN.matches(metadataChecksum)) {
            throw invalid("update.json apkSha256 is not a SHA-256 hash.")
        }

        val checksumAssetName = "$apkFileName.sha256"
        val checksumAsset = assets.firstOrNull { it.name == checksumAssetName }
            ?: throw UpdateFailureException(
                UpdateError.MissingAsset("$checksumAssetName was not found.")
            )
        if (checksumAsset.size <= 0L) {
            throw invalid("$checksumAssetName is empty.")
        }
        if (checksumAsset.size > UpdateConfig.MAX_CHECKSUM_RESPONSE_BYTES) {
            throw invalid("$checksumAssetName is too large.")
        }

        val checksumUrl = validateAssetUrl(checksumAsset.downloadUrl)
        val checksumResponse = fetcher.get(
            url = checksumUrl,
            accept = UpdateConfig.GITHUB_ASSET_ACCEPT,
            maxBytes = UpdateConfig.MAX_CHECKSUM_RESPONSE_BYTES
        )
        val checksumBody = requireAssetBody(checksumResponse, checksumAsset.name)
        val apkSha256 = parseSha256(checksumBody)
            ?: throw invalid("${checksumAsset.name} does not contain a SHA-256 hash.")
        if (metadataChecksum != null && metadataChecksum != apkSha256) {
            throw invalid("update.json and the checksum asset disagree.")
        }

        val releaseName = releaseJson.optStringOrEmpty("name")
            .ifBlank { "TrailMesh v$versionName" }
        val publishedAt = if (releaseJson.isNull("published_at")) {
            null
        } else {
            releaseJson.optString("published_at").trim().takeIf { it.isNotBlank() }
        }

        return AppUpdate(
            versionName = versionName,
            versionCode = versionCode,
            releaseNotes = releaseNotes,
            downloadUrl = apkUrl,
            forceUpdate = metadata.optBoolean("forceUpdate", false),
            minimumSupportedVersionCode = minimumSupportedVersionCode,
            apkFileName = apkFileName,
            apkSha256 = apkSha256,
            apkSizeBytes = apkAsset.size,
            tagName = tagName,
            releaseName = releaseName,
            publishedAt = publishedAt
        )
    }

    private fun parseApiResponse(response: UpdateHttpResponse): JSONObject {
        return when {
            response.code == HttpURLConnection.HTTP_OK -> {
                try {
                    JSONObject(response.body)
                } catch (e: JSONException) {
                    throw invalid("The GitHub API response is not valid JSON.")
                }
            }
            response.code == HttpURLConnection.HTTP_NOT_FOUND ->
                throw UpdateFailureException(UpdateError.NoReleases)
            response.code == HttpURLConnection.HTTP_FORBIDDEN ||
                response.code == HTTP_TOO_MANY_REQUESTS -> {
                if (response.rateLimitRemaining == 0 ||
                    response.body.contains("rate limit", ignoreCase = true)
                ) {
                    throw UpdateFailureException(UpdateError.RateLimited)
                }
                throw UpdateFailureException(UpdateError.Server)
            }
            response.code in 500..599 -> throw UpdateFailureException(UpdateError.Server)
            else -> throw UpdateFailureException(UpdateError.Server)
        }
    }

    private fun requireAssetBody(response: UpdateHttpResponse, assetName: String): String {
        if (response.code == HttpURLConnection.HTTP_OK) {
            validateFinalAssetUrl(response.finalUrl)
            return response.body
        }
        if (response.code == HttpURLConnection.HTTP_NOT_FOUND) {
            throw UpdateFailureException(UpdateError.MissingAsset("$assetName was not found."))
        }
        if (response.code in 500..599) {
            throw UpdateFailureException(UpdateError.Server)
        }
        throw UpdateFailureException(
            UpdateError.MissingAsset("$assetName could not be downloaded.")
        )
    }

    private fun parseAssets(array: JSONArray?): List<GitHubAsset> {
        if (array == null) return emptyList()
        val assets = mutableListOf<GitHubAsset>()
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            val name = json.optStringOrEmpty("name")
            val state = json.optStringOrEmpty("state")
            val downloadUrl = json.optStringOrEmpty("browser_download_url")
            val size = json.optLong("size", -1L)
            if (name.isBlank() || downloadUrl.isBlank()) continue
            if (state.isNotBlank() && !state.equals("uploaded", ignoreCase = true)) continue
            assets += GitHubAsset(
                name = name,
                size = size,
                downloadUrl = downloadUrl
            )
        }
        return assets
    }

    private fun validateAssetUrl(rawUrl: String): String {
        val uri = try {
            URI(rawUrl)
        } catch (e: Exception) {
            throw invalid("The release contains an invalid download URL.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw invalid("The release download URL is not HTTPS.")
        }
        if (!uri.userInfo.isNullOrBlank()) {
            throw invalid("The release download URL contains credentials.")
        }
        if (uri.port != -1 && uri.port != HTTPS_PORT) {
            throw invalid("The release download URL uses an unexpected port.")
        }
        val host = uri.host?.lowercase()
            ?: throw invalid("The release download URL has no host.")
        if (!isAllowedDownloadHost(host)) {
            throw invalid("The release download URL points to an untrusted host.")
        }
        if (host == "github.com" || host == "www.github.com") {
            validateRepositoryPath(uri)
        }
        return uri.toString()
    }

    private fun validateFinalAssetUrl(rawUrl: String) {
        val uri = try {
            URI(rawUrl)
        } catch (e: Exception) {
            throw invalid("The release download redirected to an invalid URL.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw invalid("The release download redirected to a non-HTTPS URL.")
        }
        if (!uri.userInfo.isNullOrBlank()) {
            throw invalid("The release download redirected to a URL with credentials.")
        }
        if (uri.port != -1 && uri.port != HTTPS_PORT) {
            throw invalid("The release download redirected to an unexpected port.")
        }
        val host = uri.host?.lowercase()
            ?: throw invalid("The release download redirected to a URL without a host.")
        if (!isAllowedDownloadHost(host)) {
            throw invalid("The release download redirected to an untrusted host.")
        }
        if (host == "github.com" || host == "www.github.com") {
            validateRepositoryPath(uri)
        }
    }

    private fun validateRepositoryPath(uri: URI) {
        val expectedPrefix = "/${owner.lowercase()}/${repository.lowercase()}/releases/download/"
        if (!uri.path.orEmpty().lowercase().startsWith(expectedPrefix)) {
            throw invalid("The release download URL is not for this repository.")
        }
    }

    private fun isAllowedDownloadHost(host: String): Boolean {
        return host in ALLOWED_DOWNLOAD_HOSTS ||
            host.endsWith(".githubusercontent.com")
    }

    private fun JSONObject.optStringOrEmpty(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key).trim()
    }

    private fun readRequiredLong(json: JSONObject, key: String): Long {
        val value = json.opt(key) ?: throw invalid("update.json is missing $key.")
        val number = value as? Number ?: throw invalid("update.json $key must be a number.")
        val longValue = number.toLong()
        if (number.toDouble() != longValue.toDouble()) {
            throw invalid("update.json $key must be a whole number.")
        }
        return longValue
    }

    private fun readOptionalLong(json: JSONObject, key: String, defaultValue: Long): Long {
        if (!json.has(key) || json.isNull(key)) return defaultValue
        return readRequiredLong(json, key)
    }

    private fun parseSha256(text: String): String? {
        return SHA256_PATTERN.find(text)?.value?.lowercase()
    }

    private fun isSafeApkFileName(name: String): Boolean {
        if (name.contains("..")) return false
        return APK_FILE_NAME_PATTERN.matches(name)
    }

    private fun invalid(detail: String): UpdateFailureException {
        return UpdateFailureException(UpdateError.InvalidRelease(detail))
    }

    private data class GitHubAsset(
        val name: String,
        val size: Long,
        val downloadUrl: String
    )

    private class UpdateFailureException(val error: UpdateError) : Exception(error.userMessage)

    companion object {
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTPS_PORT = 443
        private const val MAX_RELEASE_NOTES_LENGTH = 20_000
        private val SHA256_PATTERN = Regex("(?i)\\b[a-f0-9]{64}\\b")
        private val APK_FILE_NAME_PATTERN =
            Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}\\.apk$", RegexOption.IGNORE_CASE)
        private val ALLOWED_DOWNLOAD_HOSTS = setOf(
            "github.com",
            "www.github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "github-releases.githubusercontent.com",
            "github-production-release-asset-2e65be.s3.amazonaws.com"
        )
    }
}

/** Small injectable seam so release parsing can be unit tested. */
interface UpdateHttpFetcher {
    fun get(url: String, accept: String, maxBytes: Int): UpdateHttpResponse
}

data class UpdateHttpResponse(
    val code: Int,
    val body: String,
    val rateLimitRemaining: Int?,
    val finalUrl: String
)

/** HTTPS-only, redirect-aware HttpURLConnection implementation. */
class UrlConnectionUpdateHttpFetcher : UpdateHttpFetcher {

    override fun get(url: String, accept: String, maxBytes: Int): UpdateHttpResponse {
        val parsedUrl = try {
            URI(url)
        } catch (e: Exception) {
            throw IOException("The update URL is invalid.", e)
        }
        if (!parsedUrl.scheme.equals("https", ignoreCase = true) ||
            parsedUrl.host.isNullOrBlank()
        ) {
            throw IOException("The update URL must use HTTPS.")
        }

        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", UpdateConfig.USER_AGENT)
            setRequestProperty("X-GitHub-Api-Version", UpdateConfig.GITHUB_API_VERSION)
            setRequestProperty("Cache-Control", "no-cache")
        }

        try {
            val responseCode = connection.responseCode
            val responseStream = if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = responseStream?.use { readLimited(it, maxBytes) }.orEmpty()
            val remaining = connection.getHeaderField("X-RateLimit-Remaining")?.toIntOrNull()
            return UpdateHttpResponse(
                code = responseCode,
                body = body,
                rateLimitRemaining = remaining,
                finalUrl = connection.url.toString()
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IOException("Response exceeded the maximum accepted size.")
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
