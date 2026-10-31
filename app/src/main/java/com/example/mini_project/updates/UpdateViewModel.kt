package com.example.mini_project.updates

import android.app.Application
import android.app.DownloadManager
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Owns the complete update lifecycle: check, prompt, download, verify, install,
 * and recovery after process death. All network and hashing work is moved off
 * the main thread; UI state is exposed as a single StateFlow.
 */
class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = UpdatePreferences(application)
    private val checker = UpdateChecker(application)
    private val repository = UpdateRepository()
    private val downloader = UpdateDownloader(application)
    private val installer = UpdateInstaller(application)

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private val _installedVersion = MutableStateFlow(checker.getInstalledVersion())
    val installedVersion: StateFlow<InstalledVersion> = _installedVersion.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var installJob: Job? = null
    private var recoveryJob: Job? = null
    private var periodicCheckJob: Job? = null
    private var latestUpdate: AppUpdate? = null
    private val promptedVersionCodes = mutableSetOf<Long>()
    private var emergencyBypassUntil = 0L

    init {
        recoveryJob = viewModelScope.launch {
            recoverPendingDownload()
            checkForUpdates(manual = false)
        }
        startPeriodicUpdateCheck()
    }

    private fun startPeriodicUpdateCheck() {
        periodicCheckJob?.cancel()
        periodicCheckJob = viewModelScope.launch {
            while (isActive) {
                delay(UpdateConfig.AUTO_CHECK_COOLDOWN_MS)
                checkForUpdates(manual = false)
            }
        }
    }

    /** Called from ON_RESUME. Cooldown and in-flight guards prevent API spam. */
    fun onAppForeground() {
        val installed = checker.getInstalledVersion()
        _installedVersion.value = installed

        // Covers an install completed outside this app while any update state
        // (including a failed forced update) is still on screen.
        val activeUpdate = currentUpdate()
        if (activeUpdate != null && installed.versionCode >= activeUpdate.versionCode) {
            markInstalled(installed)
            return
        }

        when (val current = _state.value) {
            is UpdateUiState.Installing -> {
                if (installed.versionCode >= current.update.versionCode) {
                    markInstalled(installed)
                } else {
                    _state.value = UpdateUiState.ReadyToInstall(current.update)
                }
                return
            }

            is UpdateUiState.Verifying -> {
                // The verification job owns the state until it finishes.
                if (installJob?.isActive != true) {
                    val pending = preferences.getPendingDownload()
                    if (pending != null) {
                        recoveryJob = viewModelScope.launch { recoverPendingDownload() }
                    } else {
                        _state.value = UpdateUiState.Available(current.update)
                    }
                }
                return
            }

            is UpdateUiState.PermissionRequired -> {
                if (installed.versionCode >= current.update.versionCode) {
                    markInstalled(installed)
                } else if (installer.canInstallPackages()) {
                    _state.value = UpdateUiState.ReadyToInstall(current.update)
                }
                return
            }

            is UpdateUiState.ReadyToInstall -> {
                if (installed.versionCode >= current.update.versionCode) {
                    markInstalled(installed)
                }
                return
            }

            else -> Unit
        }

        val update = latestUpdate
        if (update != null &&
            installed.versionCode < update.versionCode &&
            update.forceUpdate &&
            System.currentTimeMillis() >= emergencyBypassUntil &&
            (_state.value is UpdateUiState.Idle || _state.value is UpdateUiState.UpToDate)
        ) {
            promptedVersionCodes.add(update.versionCode)
            _state.value = UpdateUiState.Available(update)
            return
        }

        if (preferences.getPendingDownload() != null &&
            downloadJob?.isActive != true &&
            recoveryJob?.isActive != true
        ) {
            recoveryJob = viewModelScope.launch { recoverPendingDownload() }
            return
        }

        checkForUpdates(manual = false)
    }

    /**
     * @param manual true for the Settings "Check for updates" action. Manual
     * checks bypass cooldown and a previous "Later" choice.
     */
    fun checkForUpdates(manual: Boolean = false) {
        val current = _state.value
        if (checkJob?.isActive == true) {
            if (!manual) return
            checkJob?.cancel()
        }

        if (manual) {
            if (current is UpdateUiState.Downloading ||
                current is UpdateUiState.Verifying ||
                current is UpdateUiState.ReadyToInstall ||
                current is UpdateUiState.PermissionRequired ||
                current is UpdateUiState.Installing
            ) {
                return
            }
            _state.value = UpdateUiState.Checking
        } else {
            if (System.currentTimeMillis() < emergencyBypassUntil) return
            if (current is UpdateUiState.Available ||
                current is UpdateUiState.Downloading ||
                current is UpdateUiState.Verifying ||
                current is UpdateUiState.ReadyToInstall ||
                current is UpdateUiState.PermissionRequired ||
                current is UpdateUiState.Installing ||
                current is UpdateUiState.Failed ||
                current is UpdateUiState.Installed
            ) {
                return
            }
            if (preferences.getPendingDownload() != null) return
            val sinceLastAttempt = System.currentTimeMillis() - preferences.lastCheckAttemptMs
            if (sinceLastAttempt < UpdateConfig.AUTO_CHECK_COOLDOWN_MS - 500L) return
        }

        preferences.lastCheckAttemptMs = System.currentTimeMillis()
        checkJob = viewModelScope.launch {
            val installed = checker.getInstalledVersion()
            _installedVersion.value = installed

            val result = repository.fetchLatestRelease()
            if (!isActive) return@launch

            when (result) {
                is ReleaseFetchResult.Failure -> {
                    Log.w(TAG, "Update check failed: ${result.error.userMessage}")
                    if (manual) {
                        _state.value = UpdateUiState.Failed(
                            update = null,
                            message = result.error.userMessage,
                            canRetry = result.error.retryable
                        )
                    } else if (_state.value is UpdateUiState.Checking) {
                        _state.value = UpdateUiState.Idle
                    }
                }

                is ReleaseFetchResult.Success -> {
                    when (val decision = checker.evaluate(result.update, installed)) {
                        is UpdateDecision.Available -> {
                            val update = decision.update
                            latestUpdate = update
                            val dismissed = preferences.dismissedVersionCode == update.versionCode
                            val alreadyPrompted = promptedVersionCodes.contains(update.versionCode)
                            if (!manual &&
                                !update.forceUpdate &&
                                (dismissed || alreadyPrompted)
                            ) {
                                if (_state.value is UpdateUiState.Checking) {
                                    _state.value = UpdateUiState.Idle
                                }
                            } else {
                                promptedVersionCodes.add(update.versionCode)
                                _state.value = UpdateUiState.Available(update)
                            }
                        }

                        is UpdateDecision.UpToDate -> {
                            latestUpdate = null
                            preferences.dismissedVersionCode = 0L
                            if (manual) {
                                _state.value = UpdateUiState.UpToDate
                            } else if (_state.value is UpdateUiState.Checking) {
                                _state.value = UpdateUiState.Idle
                            }
                        }

                        is UpdateDecision.Rejected -> {
                            latestUpdate = null
                            Log.w(TAG, "Release rejected: ${decision.reason}")
                            if (manual) {
                                _state.value = UpdateUiState.Failed(
                                    update = null,
                                    message = decision.reason,
                                    canRetry = false
                                )
                            } else if (_state.value is UpdateUiState.Checking) {
                                _state.value = UpdateUiState.Idle
                            }
                        }
                    }
                }
            }
        }
    }

    fun downloadUpdate() {
        val current = _state.value as? UpdateUiState.Available ?: return
        startDownload(current.update)
    }

    fun retry() {
        val current = _state.value as? UpdateUiState.Failed ?: return
        val update = current.update
        if (update == null) {
            checkForUpdates(manual = true)
            return
        }
        if (!current.canRetry) return

        val pending = preferences.getPendingDownload()
        val apkFile = pending
            ?.takeIf { it.update.versionCode == update.versionCode }
            ?.let { File(it.apkPath) }
        if (apkFile != null && apkFile.isFile) {
            if (installJob?.isActive == true) return
            installJob = viewModelScope.launch {
                verifyAndPrepareInstall(update, apkFile)
            }
        } else {
            startDownload(update)
        }
    }

    fun cancelDownload() {
        val current = _state.value as? UpdateUiState.Downloading ?: return
        downloadJob?.cancel()
        downloadJob = null
        preferences.getPendingDownload()?.let { pending ->
            downloader.cancel(pending.downloadId)
        }
        // Delete by version path even if persistence failed, so a partial file
        // can never be mistaken for a completed download.
        downloader.deleteDownloadedFile(current.update)
        preferences.clearPendingDownload()
        _state.value = UpdateUiState.Available(current.update)
    }

    fun installUpdate() {
        val current = _state.value
        val update = when (current) {
            is UpdateUiState.ReadyToInstall -> current.update
            is UpdateUiState.PermissionRequired -> current.update
            else -> return
        }
        if (installJob?.isActive == true) return

        val installed = checker.getInstalledVersion()
        _installedVersion.value = installed
        if (installed.versionCode >= update.versionCode) {
            markInstalled(installed)
            return
        }

        val pending = preferences.getPendingDownload()
        if (pending == null || pending.update.versionCode != update.versionCode) {
            _state.value = UpdateUiState.Failed(
                update = update,
                message = "The downloaded update file is missing. Please download it again.",
                canRetry = true
            )
            return
        }

        val apkFile = File(pending.apkPath)
        installJob = viewModelScope.launch {
            _state.value = UpdateUiState.Verifying(update)
            val verification = installer.verifyApk(apkFile, update)
            if (!isActive || _state.value !is UpdateUiState.Verifying) return@launch

            when (verification) {
                is ApkVerificationResult.Valid -> {
                    val result = installer.install(apkFile)
                    if (!isActive || _state.value !is UpdateUiState.Verifying) return@launch
                    when (result) {
                        InstallResult.Started -> {
                            _state.value = UpdateUiState.Installing(update)
                        }
                        InstallResult.NeedsPermission -> {
                            _state.value = UpdateUiState.PermissionRequired(update)
                        }
                        is InstallResult.Failure -> {
                            _state.value = UpdateUiState.Failed(
                                update = update,
                                message = result.message,
                                canRetry = true
                            )
                        }
                    }
                }

                is ApkVerificationResult.Invalid -> {
                    preferences.clearPendingDownload()
                    apkFile.delete()
                    _state.value = UpdateUiState.Failed(
                        update = update,
                        message = verification.reason,
                        canRetry = true
                    )
                }
            }
        }
    }

    fun openInstallPermissionSettings() {
        val current = _state.value as? UpdateUiState.PermissionRequired ?: return
        if (!installer.openInstallPermissionSettings()) {
            _state.value = UpdateUiState.Failed(
                update = current.update,
                message = "Could not open installation settings. Open Settings > Apps > TrailMesh > Install unknown apps manually.",
                canRetry = false
            )
        }
    }

    /** "Later" for a normal update. Forced updates ignore this path. */
    fun postpone() {
        val current = _state.value
        if (current is UpdateUiState.Downloading ||
            current is UpdateUiState.Verifying ||
            current is UpdateUiState.Installing
        ) {
            return
        }
        val update = currentUpdate() ?: return
        if (update.forceUpdate) return

        preferences.dismissedVersionCode = update.versionCode
        val pending = preferences.getPendingDownload()
        if (pending != null && pending.update.versionCode == update.versionCode) {
            downloader.cancel(pending.downloadId)
            downloader.deleteDownloadedFile(update)
            File(pending.apkPath).delete()
            preferences.clearPendingDownload()
        }
        _state.value = UpdateUiState.Idle
    }

    fun dismissDialog() {
        when (val current = _state.value) {
            is UpdateUiState.Available -> {
                if (!current.update.forceUpdate) postpone()
            }

            is UpdateUiState.ReadyToInstall -> {
                if (!current.update.forceUpdate) postpone()
            }

            is UpdateUiState.PermissionRequired -> {
                if (!current.update.forceUpdate) postpone()
            }

            is UpdateUiState.Failed -> {
                val update = current.update
                if (update == null) {
                    _state.value = UpdateUiState.Idle
                } else if (!update.forceUpdate) {
                    postpone()
                }
            }

            is UpdateUiState.UpToDate,
            is UpdateUiState.Installed -> {
                _state.value = UpdateUiState.Idle
            }

            else -> Unit
        }
    }

    /**
     * Emergency exception for a mandatory update: hides the blocking dialog
     * for a short window so SOS remains reachable. The dialog returns on the
     * next foreground after the window expires.
     */
    fun grantEmergencyAccess() {
        val update = currentUpdate() ?: latestUpdate ?: return
        if (!update.forceUpdate) return
        emergencyBypassUntil = System.currentTimeMillis() + UpdateConfig.EMERGENCY_BYPASS_MS
        _state.value = UpdateUiState.Idle
    }

    private fun startDownload(update: AppUpdate) {
        if (downloadJob?.isActive == true || installJob?.isActive == true) return

        // A stale DownloadManager row must not compete with the new download.
        preferences.getPendingDownload()?.let { pending ->
            downloader.cancel(pending.downloadId)
            downloader.deleteDownloadedFile(pending.update)
            File(pending.apkPath).delete()
            preferences.clearPendingDownload()
        }

        // Resume an interrupted in-app download instead of putting the same
        // bytes through DownloadManager again.
        if (downloader.hasPartialDownload(update)) {
            startDirectDownload(update, resume = true)
            return
        }

        when (val result = downloader.enqueue(update)) {
            is DownloadStartResult.Started -> {
                preferences.savePendingDownload(
                    downloadId = result.downloadId,
                    apkPath = result.apkFile.absolutePath,
                    update = update
                )
                _state.value = UpdateUiState.Downloading(
                    update = update,
                    progress = DownloadProgress(0L, update.apkSizeBytes)
                )
                monitorDownload(result.downloadId, update, result.apkFile)
            }

            is DownloadStartResult.Failure -> {
                if (result.allowDirectFallback) {
                    Log.w(TAG, "System downloader unavailable; using direct download")
                    startDirectDownload(update, resume = false)
                } else {
                    _state.value = UpdateUiState.Failed(
                        update = update,
                        message = result.message,
                        canRetry = result.retryable
                    )
                }
            }
        }
    }

    private fun monitorDownload(downloadId: Long, update: AppUpdate, apkFile: File) {
        downloadJob = viewModelScope.launch {
            var result = downloader.monitor(downloadId, update) { progress ->
                publishProgress(update, progress)
            }

            if (result is DownloadResult.Stalled) {
                // OEM download managers can sit at 0% forever. Remove the
                // system row and stream the APK directly from GitHub instead.
                Log.w(TAG, "DownloadManager made no progress; switching to direct download")
                downloader.cancel(downloadId)
                preferences.clearPendingDownload()
                apkFile.delete()
                _state.value = UpdateUiState.Downloading(
                    update = update,
                    progress = DownloadProgress(0L, update.apkSizeBytes)
                )
                result = downloader.downloadDirect(update) { progress ->
                    publishProgress(update, progress)
                }
            }

            // The user may have cancelled while the final cursor query was in
            // flight. Do not verify or install a download that was cancelled.
            if (_state.value !is UpdateUiState.Downloading) return@launch

            when (result) {
                DownloadResult.Completed -> {
                    val downloaded = downloader.apkFile(update) ?: apkFile
                    verifyAndPrepareInstall(update, downloaded)
                }
                is DownloadResult.Failed -> {
                    preferences.clearPendingDownload()
                    if (!result.retryable) downloader.deleteDownloadedFile(update)
                    _state.value = UpdateUiState.Failed(
                        update = update,
                        message = result.message,
                        canRetry = result.retryable
                    )
                }
                DownloadResult.Cancelled -> {
                    if (_state.value is UpdateUiState.Downloading) {
                        _state.value = UpdateUiState.Available(update)
                    }
                }
                DownloadResult.Stalled -> Unit
            }
        }
    }

    private fun startDirectDownload(update: AppUpdate, resume: Boolean) {
        if (downloadJob?.isActive == true) return
        if (!resume) downloader.deleteDownloadedFile(update)
        preferences.clearPendingDownload()

        _state.value = UpdateUiState.Downloading(
            update = update,
            progress = DownloadProgress(0L, update.apkSizeBytes)
        )
        downloadJob = viewModelScope.launch {
            val result = downloader.downloadDirect(update) { progress ->
                publishProgress(update, progress)
            }
            if (_state.value !is UpdateUiState.Downloading) return@launch

            when (result) {
                DownloadResult.Completed -> {
                    val downloaded = downloader.apkFile(update)
                    if (downloaded == null || !downloaded.isFile || downloaded.length() <= 0L) {
                        _state.value = UpdateUiState.Failed(
                            update = update,
                            message = "The downloaded update file could not be located. Please try again.",
                            canRetry = true
                        )
                    } else {
                        verifyAndPrepareInstall(update, downloaded)
                    }
                }

                is DownloadResult.Failed -> {
                    if (!result.retryable) downloader.deleteDownloadedFile(update)
                    _state.value = UpdateUiState.Failed(
                        update = update,
                        message = result.message,
                        canRetry = result.retryable
                    )
                }

                DownloadResult.Cancelled -> {
                    if (_state.value is UpdateUiState.Downloading) {
                        _state.value = UpdateUiState.Available(update)
                    }
                }

                DownloadResult.Stalled -> Unit
            }
        }
    }

    private fun publishProgress(update: AppUpdate, progress: DownloadProgress) {
        val current = _state.value
        if (current is UpdateUiState.Downloading &&
            current.update.versionCode == update.versionCode
        ) {
            _state.value = UpdateUiState.Downloading(update, progress)
        }
    }

    private suspend fun verifyAndPrepareInstall(update: AppUpdate, apkFile: File) {
        _state.value = UpdateUiState.Verifying(update)
        when (val verification = installer.verifyApk(apkFile, update)) {
            is ApkVerificationResult.Valid -> {
                _state.value = UpdateUiState.ReadyToInstall(update)
            }

            is ApkVerificationResult.Invalid -> {
                preferences.clearPendingDownload()
                apkFile.delete()
                _state.value = UpdateUiState.Failed(
                    update = update,
                    message = verification.reason,
                    canRetry = true
                )
            }
        }
    }

    private suspend fun recoverPendingDownload() {
        val pending = preferences.getPendingDownload() ?: return
        val installed = checker.getInstalledVersion()
        _installedVersion.value = installed

        if (installed.versionCode >= pending.update.versionCode) {
            preferences.clearPendingDownload()
            downloader.deleteDownloadedFile(pending.update)
            latestUpdate = null
            return
        }

        val apkFile = File(pending.apkPath)
        if (!apkFile.isFile) {
            preferences.clearPendingDownload()
            return
        }

        val status = withContext(Dispatchers.IO) {
            downloader.query(pending.downloadId)
        }
        if (status == null) {
            if (apkFile.length() > 0L) {
                verifyAndPrepareInstall(pending.update, apkFile)
            } else {
                preferences.clearPendingDownload()
                apkFile.delete()
            }
            return
        }

        when (status.status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                verifyAndPrepareInstall(pending.update, apkFile)
            }

            DownloadManager.STATUS_FAILED -> {
                preferences.clearPendingDownload()
                apkFile.delete()
            }

            else -> {
                _state.value = UpdateUiState.Downloading(
                    update = pending.update,
                    progress = DownloadProgress(
                        bytesDownloaded = status.bytesDownloaded.coerceAtLeast(0L),
                        totalBytes = status.totalBytes
                    )
                )
                monitorDownload(pending.downloadId, pending.update, apkFile)
            }
        }
    }

    private fun markInstalled(installed: InstalledVersion) {
        // An install can complete outside this app (for example from the
        // system installer or a file manager). Stop every in-flight job so a
        // late network or download result cannot overwrite Installed.
        checkJob?.cancel()
        downloadJob?.cancel()
        installJob?.cancel()
        recoveryJob?.cancel()
        checkJob = null
        downloadJob = null
        installJob = null
        recoveryJob = null

        preferences.getPendingDownload()?.let { pending ->
            downloader.cancel(pending.downloadId)
            downloader.deleteDownloadedFile(pending.update)
            File(pending.apkPath).delete()
        }
        preferences.clearPendingDownload()
        preferences.dismissedVersionCode = 0L
        preferences.lastCheckAttemptMs = 0L
        latestUpdate = null
        promptedVersionCodes.clear()
        emergencyBypassUntil = 0L
        _state.value = UpdateUiState.Installed(installed.versionName)
    }

    private fun currentUpdate(): AppUpdate? = when (val current = _state.value) {
        is UpdateUiState.Available -> current.update
        is UpdateUiState.Downloading -> current.update
        is UpdateUiState.Verifying -> current.update
        is UpdateUiState.ReadyToInstall -> current.update
        is UpdateUiState.PermissionRequired -> current.update
        is UpdateUiState.Installing -> current.update
        is UpdateUiState.Failed -> current.update
        else -> null
    }

    companion object {
        private const val TAG = "UpdateViewModel"
    }
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val update: AppUpdate) : UpdateUiState
    data class Downloading(
        val update: AppUpdate,
        val progress: DownloadProgress
    ) : UpdateUiState

    data class Verifying(val update: AppUpdate) : UpdateUiState
    data class ReadyToInstall(val update: AppUpdate) : UpdateUiState
    data class PermissionRequired(val update: AppUpdate) : UpdateUiState
    data class Installing(val update: AppUpdate) : UpdateUiState
    data class Failed(
        val update: AppUpdate?,
        val message: String,
        val canRetry: Boolean
    ) : UpdateUiState

    data class Installed(val versionName: String) : UpdateUiState
}
