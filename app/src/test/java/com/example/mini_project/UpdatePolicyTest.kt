package com.example.mini_project

import com.example.mini_project.updates.AppUpdate
import com.example.mini_project.updates.InstalledVersion
import com.example.mini_project.updates.SemanticVersion
import com.example.mini_project.updates.UpdateDecision
import com.example.mini_project.updates.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {

    private fun update(
        versionName: String = "1.1.0",
        versionCode: Long = 2L,
        minimumSupportedVersionCode: Long = 1L,
        forceUpdate: Boolean = false
    ) = AppUpdate(
        versionName = versionName,
        versionCode = versionCode,
        releaseNotes = "Performance improvements and bug fixes",
        downloadUrl = "https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.1.0/trailmesh.apk",
        forceUpdate = forceUpdate,
        minimumSupportedVersionCode = minimumSupportedVersionCode,
        apkFileName = "trailmesh.apk",
        apkSha256 = "a".repeat(64),
        apkSizeBytes = 12_345_678L,
        tagName = "v$versionName",
        releaseName = "TrailMesh v$versionName",
        publishedAt = "2026-10-30T10:00:00Z"
    )

    @Test
    fun sameVersionCodeIsNotAnUpdate() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 2L, versionName = "1.1.0"),
            update = update()
        )
        assertTrue(decision is UpdateDecision.UpToDate)
    }

    @Test
    fun lowerVersionCodeIsNotAnUpdate() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 3L, versionName = "1.2.0"),
            update = update()
        )
        assertTrue(decision is UpdateDecision.UpToDate)
    }

    @Test
    fun higherVersionCodeIsAvailable() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 1L, versionName = "1.0.0"),
            update = update()
        )
        assertTrue(decision is UpdateDecision.Available)
        assertEquals(2L, (decision as UpdateDecision.Available).update.versionCode)
    }

    @Test
    fun minimumSupportedVersionForcesUpdate() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 1L, versionName = "1.0.0"),
            update = update(minimumSupportedVersionCode = 2L)
        )
        assertTrue(decision is UpdateDecision.Available)
        assertTrue((decision as UpdateDecision.Available).update.forceUpdate)
    }

    @Test
    fun forceUpdateFlagIsPreserved() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 1L, versionName = "1.0.0"),
            update = update(forceUpdate = true)
        )
        assertTrue(decision is UpdateDecision.Available)
        assertTrue((decision as UpdateDecision.Available).update.forceUpdate)
    }

    @Test
    fun malformedRemoteVersionIsRejected() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 1L, versionName = "1.0.0"),
            update = update(versionName = "1.1")
        )
        assertTrue(decision is UpdateDecision.Rejected)
    }

    @Test
    fun olderVersionNameWithHigherCodeIsRejected() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 1L, versionName = "1.2.0"),
            update = update(versionName = "1.1.0", versionCode = 2L)
        )
        assertTrue(decision is UpdateDecision.Rejected)
    }

    @Test
    fun invalidMinimumSupportedVersionIsRejected() {
        val decision = UpdatePolicy.evaluate(
            installed = InstalledVersion(versionCode = 1L, versionName = "1.0.0"),
            update = update(versionCode = 2L, minimumSupportedVersionCode = 3L)
        )
        assertTrue(decision is UpdateDecision.Rejected)
    }

    @Test
    fun semanticVersionComparisonIsNumericNotLexicographic() {
        val oneNine = SemanticVersion.parse("1.9.0")!!
        val oneTen = SemanticVersion.parse("1.10.0")!!
        assertTrue(oneTen > oneNine)
        assertEquals("1.10.0", oneTen.toString())
    }

    @Test
    fun tagParsingAcceptsOptionalVPrefix() {
        assertEquals(SemanticVersion.parse("1.1.0"), SemanticVersion.parseTag("v1.1.0"))
        assertEquals(SemanticVersion.parse("1.1.0"), SemanticVersion.parseTag("1.1.0"))
        assertEquals(null, SemanticVersion.parseTag("release-1.1.0"))
    }
}
