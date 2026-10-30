package com.example.mini_project

import com.example.mini_project.updates.ReleaseFetchResult
import com.example.mini_project.updates.UpdateError
import com.example.mini_project.updates.UpdateHttpFetcher
import com.example.mini_project.updates.UpdateHttpResponse
import com.example.mini_project.updates.UpdateConfig
import com.example.mini_project.updates.UpdateRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UpdateRepositoryTest {

    @Test
    fun defaultConfigTargetsPublicReleaseRepository() {
        assertEquals("AshishBevinakatti", UpdateConfig.GITHUB_OWNER)
        assertEquals("TrailMesh-Releases", UpdateConfig.GITHUB_REPOSITORY)
        assertEquals(
            "https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest",
            UpdateConfig.latestReleaseApiUrl
        )
    }

    private val apiUrl = "https://api.github.com/repos/$OWNER/$REPOSITORY/releases/latest"

    private fun assetUrl(name: String): String =
        "https://github.com/$OWNER/$REPOSITORY/releases/download/v1.1.0/$name"

    private fun apiJson(
        tag: String = "v1.1.0",
        assets: List<TestAsset> = defaultAssets(),
        draft: Boolean = false,
        prerelease: Boolean = false,
        body: String = "Release notes from GitHub"
    ): String {
        val array = JSONArray()
        assets.forEach { asset ->
            array.put(
                JSONObject()
                    .put("name", asset.name)
                    .put("size", asset.size)
                    .put("state", "uploaded")
                    .put("browser_download_url", assetUrl(asset.name))
            )
        }
        return JSONObject()
            .put("tag_name", tag)
            .put("name", "TrailMesh 1.1.0")
            .put("body", body)
            .put("draft", draft)
            .put("prerelease", prerelease)
            .put("published_at", "2026-10-30T10:00:00Z")
            .put("assets", array)
            .toString()
    }

    private fun metadataJson(
        versionName: String = "1.1.0",
        versionCode: Any = 2,
        apkFileName: String? = "trailmesh.apk",
        releaseNotes: String? = "- Fix reconnect bug",
        minimumSupportedVersionCode: Long = 1L,
        forceUpdate: Boolean = false,
        apkSha256: String? = null
    ): String {
        return JSONObject().apply {
            put("versionName", versionName)
            put("versionCode", versionCode)
            if (apkFileName != null) put("apkFileName", apkFileName)
            if (releaseNotes != null) put("releaseNotes", releaseNotes)
            put("minimumSupportedVersionCode", minimumSupportedVersionCode)
            put("forceUpdate", forceUpdate)
            if (apkSha256 != null) put("apkSha256", apkSha256)
        }.toString()
    }

    private fun response(
        body: String,
        code: Int = 200,
        url: String = apiUrl,
        rateLimitRemaining: Int? = 60
    ) = UpdateHttpResponse(
        code = code,
        body = body,
        rateLimitRemaining = rateLimitRemaining,
        finalUrl = url
    )

    private fun validResponses(
        metadata: String = metadataJson(),
        checksum: String = checksumBody(HASH),
        assets: List<TestAsset> = defaultAssets()
    ): Map<String, UpdateHttpResponse> = mapOf(
        apiUrl to response(apiJson(assets = assets)),
        assetUrl("update.json") to response(metadata, url = assetUrl("update.json")),
        assetUrl("trailmesh.apk.sha256") to response(
            checksum,
            url = assetUrl("trailmesh.apk.sha256")
        )
    )

    private fun fetch(fetcher: UpdateHttpFetcher): ReleaseFetchResult = runBlocking {
        UpdateRepository(owner = OWNER, repository = REPOSITORY, fetcher = fetcher)
            .fetchLatestRelease()
    }

    private fun failure(result: ReleaseFetchResult): UpdateError {
        assertTrue("Expected a failure but got $result", result is ReleaseFetchResult.Failure)
        return (result as ReleaseFetchResult.Failure).error
    }

    private fun success(result: ReleaseFetchResult) =
        (result as ReleaseFetchResult.Success).update

    @Test
    fun validReleaseIsParsedAndChecksumAssetIsRequired() {
        val fetcher = FakeFetcher(validResponses())
        val update = success(fetch(fetcher))

        assertEquals("1.1.0", update.versionName)
        assertEquals(2L, update.versionCode)
        assertEquals("trailmesh.apk", update.apkFileName)
        assertEquals(HASH, update.apkSha256)
        assertEquals(12_345_678L, update.apkSizeBytes)
        assertEquals(assetUrl("trailmesh.apk"), update.downloadUrl)
        assertEquals("v1.1.0", update.tagName)
        assertEquals("- Fix reconnect bug", update.releaseNotes)
        assertTrue(fetcher.requested.contains(apiUrl))
        assertTrue(fetcher.requested.contains(assetUrl("update.json")))
        assertTrue(fetcher.requested.contains(assetUrl("trailmesh.apk.sha256")))
    }

    @Test
    fun metadataChecksumMustMatchPublishedChecksum() {
        val metadata = metadataJson(apkSha256 = HASH)
        val update = success(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertEquals(HASH, update.apkSha256)
    }

    @Test
    fun missingMetadataAssetIsRejected() {
        val assets = defaultAssets().filterNot { it.name == "update.json" }
        val error = failure(fetch(FakeFetcher(validResponses(assets = assets))))
        assertTrue(error is UpdateError.MissingAsset)
    }

    @Test
    fun missingApkAssetIsRejected() {
        val assets = defaultAssets().filterNot { it.name == "trailmesh.apk" }
        val error = failure(fetch(FakeFetcher(validResponses(assets = assets))))
        assertTrue(error is UpdateError.MissingAsset)
    }

    @Test
    fun missingChecksumAssetIsRejectedEvenWhenMetadataHasChecksum() {
        val assets = defaultAssets().filterNot { it.name == "trailmesh.apk.sha256" }
        val metadata = metadataJson(apkSha256 = HASH)
        val error = failure(fetch(FakeFetcher(validResponses(metadata = metadata, assets = assets))))
        assertTrue(error is UpdateError.MissingAsset)
    }

    @Test
    fun metadataAndPublishedChecksumMustAgree() {
        val metadata = metadataJson(apkSha256 = "b".repeat(64))
        val error = failure(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun malformedChecksumFileIsRejected() {
        val error = failure(
            fetch(FakeFetcher(validResponses(checksum = "not a sha256 hash")))
        )
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun tagMustMatchMetadataVersionName() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response(apiJson(tag = "v1.2.0"))
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun malformedTagIsRejected() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response(apiJson(tag = "release-1.1.0"))
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun malformedMetadataVersionNameIsRejected() {
        val metadata = metadataJson(versionName = "1.1")
        val error = failure(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun stringVersionCodeIsRejected() {
        val metadata = metadataJson(versionCode = "2")
        val error = failure(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun minimumSupportedVersionCannotExceedReleaseVersion() {
        val metadata = metadataJson(minimumSupportedVersionCode = 3L)
        val error = failure(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun untrustedApkHostIsRejected() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response(
            apiJson().replace(
                assetUrl("trailmesh.apk"),
                "https://evil.example/trailmesh.apk"
            )
        )
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun draftAndPrereleaseAreRejected() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response(apiJson(draft = true))
        assertTrue(failure(fetch(FakeFetcher(responses))) is UpdateError.InvalidRelease)

        responses[apiUrl] = response(apiJson(prerelease = true))
        assertTrue(failure(fetch(FakeFetcher(responses))) is UpdateError.InvalidRelease)
    }

    @Test
    fun invalidApiJsonIsRejected() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response("not-json")
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.InvalidRelease)
    }

    @Test
    fun rateLimitIsReported() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response(
            body = """{"message":"API rate limit exceeded"}""",
            code = 403,
            rateLimitRemaining = 0
        )
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.RateLimited)
    }

    @Test
    fun missingReleaseIsReported() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response("", code = 404)
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.NoReleases)
    }

    @Test
    fun serverErrorIsRetryable() {
        val responses = validResponses().toMutableMap()
        responses[apiUrl] = response("", code = 500)
        val error = failure(fetch(FakeFetcher(responses)))
        assertTrue(error is UpdateError.Server)
        assertTrue(error.retryable)
    }

    @Test
    fun networkFailureIsRetryable() {
        val fetcher = FakeFetcher(
            responses = validResponses(),
            failOn = setOf(apiUrl)
        )
        val error = failure(fetch(fetcher))
        assertTrue(error is UpdateError.Network)
        assertTrue(error.retryable)
    }

    @Test
    fun forceUpdateAndMinimumAreParsed() {
        val metadata = metadataJson(forceUpdate = true, minimumSupportedVersionCode = 1L)
        val update = success(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertTrue(update.forceUpdate)
        assertEquals(1L, update.minimumSupportedVersionCode)
    }

    @Test
    fun defaultApkFileNameIsUsedWhenMetadataOmitsIt() {
        val metadata = metadataJson(apkFileName = null)
        val update = success(fetch(FakeFetcher(validResponses(metadata = metadata))))
        assertEquals("trailmesh.apk", update.apkFileName)
    }

    private data class TestAsset(
        val name: String,
        val size: Long
    )

    private fun defaultAssets(): List<TestAsset> = listOf(
        TestAsset(name = "update.json", size = 512L),
        TestAsset(name = "trailmesh.apk", size = 12_345_678L),
        TestAsset(name = "trailmesh.apk.sha256", size = 80L)
    )

    private fun checksumBody(hash: String): String = "$hash  trailmesh.apk\n"

    private class FakeFetcher(
        private val responses: Map<String, UpdateHttpResponse>,
        private val failOn: Set<String> = emptySet()
    ) : UpdateHttpFetcher {
        val requested = mutableListOf<String>()

        override fun get(url: String, accept: String, maxBytes: Int): UpdateHttpResponse {
            requested += url
            if (url in failOn) throw IOException("offline")
            return responses[url] ?: UpdateHttpResponse(
                code = 404,
                body = "",
                rateLimitRemaining = null,
                finalUrl = url
            )
        }
    }

    private companion object {
        const val OWNER = "test-owner"
        const val REPOSITORY = "test-repo"
        val HASH = "a".repeat(64)
    }
}
