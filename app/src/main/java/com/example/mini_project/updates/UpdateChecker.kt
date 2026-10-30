package com.example.mini_project.updates

import android.content.Context
import android.os.Build

/** Reads the installed app version and applies the pure update policy. */
class UpdateChecker(private val context: Context) {

    fun getInstalledVersion(): InstalledVersion {
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            packageInfo.versionCode.toLong()
        }
        val versionName = packageInfo.versionName?.takeIf { it.isNotBlank() } ?: "Unknown"
        return InstalledVersion(versionCode = versionCode, versionName = versionName)
    }

    fun evaluate(
        update: AppUpdate,
        installed: InstalledVersion = getInstalledVersion()
    ): UpdateDecision = UpdatePolicy.evaluate(installed, update)
}
