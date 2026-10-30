package com.example.mini_project.updates

/**
 * Pure update policy. Kept free of Android APIs so it can be unit tested
 * without a device or emulator.
 */
object UpdatePolicy {

    fun evaluate(installed: InstalledVersion, update: AppUpdate): UpdateDecision {
        if (update.versionCode <= 0L || update.versionCode > UpdateConfig.MAX_VERSION_CODE) {
            return UpdateDecision.Rejected("The release has an invalid versionCode.")
        }
        if (update.versionCode <= installed.versionCode) {
            return UpdateDecision.UpToDate(installed, update)
        }

        val remoteVersion = SemanticVersion.parse(update.versionName)
            ?: return UpdateDecision.Rejected("The release versionName is not MAJOR.MINOR.PATCH.")

        if (update.minimumSupportedVersionCode < 0L ||
            update.minimumSupportedVersionCode > update.versionCode
        ) {
            return UpdateDecision.Rejected("The release has an invalid minimumSupportedVersionCode.")
        }

        // versionCode is authoritative. The name check only catches metadata
        // that claims a higher versionCode while advertising an older version.
        val installedVersion = SemanticVersion.parse(installed.versionName)
        if (installedVersion != null && remoteVersion < installedVersion) {
            return UpdateDecision.Rejected("The latest release is older than the installed version.")
        }

        val mandatory = update.forceUpdate ||
            installed.versionCode < update.minimumSupportedVersionCode

        return UpdateDecision.Available(update.copy(forceUpdate = mandatory))
    }
}
