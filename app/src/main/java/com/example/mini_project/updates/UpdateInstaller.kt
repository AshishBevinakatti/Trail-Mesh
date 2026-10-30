package com.example.mini_project.updates

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Verifies a downloaded APK before handing it to Android's package installer.
 * The installer itself remains the final authority; TrailMesh never attempts
 * silent installation.
 */
class UpdateInstaller(private val context: Context) {

    suspend fun verifyApk(file: File, update: AppUpdate): ApkVerificationResult =
        withContext(Dispatchers.IO) {
            try {
                if (!file.isFile) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The downloaded update file is missing."
                    )
                }
                if (file.length() <= 0L) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The downloaded update file is empty."
                    )
                }
                if (update.apkSizeBytes > 0L && file.length() != update.apkSizeBytes) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The downloaded file size does not match the release."
                    )
                }
                if (!sha256(file).equals(update.apkSha256, ignoreCase = true)) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The update checksum does not match. The download may be corrupted."
                    )
                }

                val packageManager = context.packageManager
                val archiveInfo = try {
                    packageManager.getPackageArchiveInfo(file.absolutePath, signatureFlags())
                } catch (e: Exception) {
                    null
                } ?: return@withContext ApkVerificationResult.Invalid(
                    "The downloaded file is not a valid APK."
                )

                if (archiveInfo.packageName != context.packageName) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The update is for a different application."
                    )
                }
                if (archiveInfo.versionCodeCompat() != update.versionCode) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The APK versionCode does not match the release metadata."
                    )
                }
                if (archiveInfo.versionName != update.versionName) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The APK versionName does not match the release metadata."
                    )
                }
                if (archiveInfo.applicationInfo?.splitNames?.isNotEmpty() == true) {
                    return@withContext ApkVerificationResult.Invalid(
                        "Split APKs are not supported for in-app updates."
                    )
                }

                val installedSigners = installedSignerHashes()
                    ?: return@withContext ApkVerificationResult.Invalid(
                        "The installed TrailMesh signature could not be read."
                    )
                val archiveSigners = signerHashes(archiveInfo)
                    ?: return@withContext ApkVerificationResult.Invalid(
                        "The downloaded APK is not signed correctly."
                    )
                if (installedSigners != archiveSigners) {
                    return@withContext ApkVerificationResult.Invalid(
                        "The update was signed with a different certificate. " +
                            "Install only official TrailMesh releases."
                    )
                }

                ApkVerificationResult.Valid
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ApkVerificationResult.Invalid(
                    "The update could not be verified. Please download it again."
                )
            }
        }

    fun install(file: File): InstallResult {
        if (!canInstallPackages()) return InstallResult.NeedsPermission

        val uri = try {
            FileProvider.getUriForFile(
                context,
                context.packageName + UpdateConfig.FILE_PROVIDER_SUFFIX,
                file
            )
        } catch (e: Exception) {
            return InstallResult.Failure(
                "The update file could not be shared with Android's installer."
            )
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, UpdateConfig.APK_MIME_TYPE)
            clipData = ClipData.newRawUri("TrailMesh update", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            InstallResult.Started
        } catch (e: ActivityNotFoundException) {
            InstallResult.Failure(
                "No package installer is available on this device."
            )
        } catch (e: Exception) {
            InstallResult.Failure(
                "Android's package installer could not be opened."
            )
        }
    }

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(): Boolean {
        val specific = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(specific)
            true
        } catch (e: Exception) {
            try {
                context.startActivity(fallback)
                true
            } catch (fallbackError: Exception) {
                false
            }
        }
    }

    private fun installedSignerHashes(): Set<String>? {
        val packageInfo = try {
            context.packageManager.getPackageInfo(context.packageName, signatureFlags())
        } catch (e: Exception) {
            return null
        }
        return signerHashes(packageInfo)
    }

    @Suppress("DEPRECATION")
    private fun signatureFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
    }

    @Suppress("DEPRECATION")
    private fun signerHashes(packageInfo: PackageInfo): Set<String>? {
        val modernSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            null
        }
        val legacySignatures = packageInfo.signatures
        val signatures = when {
            !modernSignatures.isNullOrEmpty() -> modernSignatures
            !legacySignatures.isNullOrEmpty() -> legacySignatures
            else -> return null
        }
        return signatures.map { sha256(it.toByteArray()) }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.versionCodeCompat(): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            longVersionCode
        } else {
            versionCode.toLong()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun sha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    }

    private fun ByteArray.toHex(): String {
        val hexChars = "0123456789abcdef"
        val output = CharArray(size * 2)
        for (index in indices) {
            val value = this[index].toInt() and 0xFF
            output[index * 2] = hexChars[value ushr 4]
            output[index * 2 + 1] = hexChars[value and 0x0F]
        }
        return String(output)
    }
}

sealed interface ApkVerificationResult {
    data object Valid : ApkVerificationResult
    data class Invalid(val reason: String) : ApkVerificationResult
}

sealed interface InstallResult {
    data object Started : InstallResult
    data object NeedsPermission : InstallResult
    data class Failure(val message: String) : InstallResult
}
