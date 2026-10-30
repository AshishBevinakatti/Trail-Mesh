package com.example.mini_project

import com.example.mini_project.updates.isAllowedUpdateDownloadUrl
import com.example.mini_project.updates.shouldFallbackToDirect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

class UpdateDownloaderTest {

    @Test
    fun activeDownloadWithNoProgressFallsBack() {
        assertTrue(
            shouldFallbackToDirect(
                isActiveDownload = true,
                complete = false,
                nowMs = 16_000L,
                lastProgressAtMs = 0L,
                stallTimeoutMs = 15_000L
            )
        )
    }

    @Test
    fun fallbackHappensAtTheTimeoutBoundary() {
        assertTrue(
            shouldFallbackToDirect(
                isActiveDownload = true,
                complete = false,
                nowMs = 15_000L,
                lastProgressAtMs = 0L,
                stallTimeoutMs = 15_000L
            )
        )
    }

    @Test
    fun activeDownloadWithRecentProgressDoesNotFallBack() {
        assertFalse(
            shouldFallbackToDirect(
                isActiveDownload = true,
                complete = false,
                nowMs = 20_000L,
                lastProgressAtMs = 10_000L,
                stallTimeoutMs = 15_000L
            )
        )
    }

    @Test
    fun completedDownloadDoesNotFallBack() {
        assertFalse(
            shouldFallbackToDirect(
                isActiveDownload = true,
                complete = true,
                nowMs = 60_000L,
                lastProgressAtMs = 0L,
                stallTimeoutMs = 15_000L
            )
        )
    }

    @Test
    fun inactiveDownloadDoesNotFallBack() {
        assertFalse(
            shouldFallbackToDirect(
                isActiveDownload = false,
                complete = false,
                nowMs = 60_000L,
                lastProgressAtMs = 0L,
                stallTimeoutMs = 15_000L
            )
        )
    }

    @Test
    fun allowsGithubReleaseUrl() {
        assertTrue(
            isAllowedUpdateDownloadUrl(
                URL(
                    "https://github.com/AshishBevinakatti/TrailMesh-Releases/" +
                        "releases/download/v1.2.1/trailmesh.apk"
                )
            )
        )
    }

    @Test
    fun allowsGithubReleaseCdnRedirectHost() {
        assertTrue(
            isAllowedUpdateDownloadUrl(
                URL(
                    "https://release-assets.githubusercontent.com/" +
                        "github-production-release-asset/123/trailmesh.apk"
                )
            )
        )
    }

    @Test
    fun rejectsPlainHttpUrl() {
        assertFalse(
            isAllowedUpdateDownloadUrl(
                URL("http://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.2.1/trailmesh.apk")
            )
        )
    }

    @Test
    fun rejectsUnrelatedHost() {
        assertFalse(
            isAllowedUpdateDownloadUrl(URL("https://example.com/trailmesh.apk"))
        )
    }

    @Test
    fun rejectsLookalikeHost() {
        assertFalse(
            isAllowedUpdateDownloadUrl(URL("https://notgithubusercontent.com/trailmesh.apk"))
        )
    }

    @Test
    fun rejectsUrlWithCredentials() {
        assertFalse(
            isAllowedUpdateDownloadUrl(
                URL("https://user:secret@github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.2.1/trailmesh.apk")
            )
        )
    }

    @Test
    fun rejectsNonDefaultPort() {
        assertFalse(
            isAllowedUpdateDownloadUrl(
                URL("https://github.com:8443/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.2.1/trailmesh.apk")
            )
        )
    }
}
