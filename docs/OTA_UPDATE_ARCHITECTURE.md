# TrailMesh — OTA Update Architecture

> **For AI agents:** Read this document before modifying any file under
> `app/src/main/java/.../updates/`, `AndroidManifest.xml`, `file_paths.xml`,
> or `UpdateConfig.kt`. See also [`AI_AGENT_PROJECT_CONTEXT.md`](AI_AGENT_PROJECT_CONTEXT.md).

---

## 1. Overview

TrailMesh delivers Over-The-Air (OTA) application updates using the
**GitHub Releases API** as a backend. No dedicated update server is required.
Updates are downloaded over HTTPS using Android's `DownloadManager` (with an
automatic fallback to a direct `HttpURLConnection` download if `DownloadManager`
stalls). The APK is verified with SHA-256 before the Android package installer
is invoked.

---

## 2. API Endpoint

```
https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest
```

This is derived at runtime from `UpdateConfig.latestReleaseApiUrl` using the
constants:

```kotlin
// app/src/main/java/com/example/mini_project/updates/UpdateConfig.kt
const val GITHUB_OWNER      = "AshishBevinakatti"
const val GITHUB_REPOSITORY = "TrailMesh-Releases"
```

The endpoint is called **without authentication**. The release repository must
therefore be **public**.

---

## 3. Release Metadata Structure

Each GitHub Release must carry an asset named `update.json`:

```json
{
  "versionName": "1.2.2",
  "versionCode": 5,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "Human-readable description of changes",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "<64-char hex SHA-256 of the uploaded APK>"
}
```

| Field | Required | Description |
|:------|:--------:|:------------|
| `versionName` | ✅ | Must match the release tag without the `v` prefix |
| `versionCode` | ✅ | Must be a positive integer matching the APK manifest |
| `apkFileName` | ✅ | Asset filename (`trailmesh.apk`) |
| `releaseNotes` | ✅ | Shown to users in the update dialog |
| `minimumSupportedVersionCode` | ✅ | Installs with `versionCode` below this get a forced update |
| `forceUpdate` | ✅ | `true` forces update regardless of version code |
| `apkSha256` | Optional | If present, must match the `.sha256` file and the actual APK |

The release must also carry:

- `trailmesh.apk` — signed Android APK
- `trailmesh.apk.sha256` — plain-text hex SHA-256 of the exact APK

---

## 4. Source Files and Responsibilities

| File | Responsibility |
|:-----|:---------------|
| [`UpdateConfig.kt`](../app/src/main/java/com/example/mini_project/updates/UpdateConfig.kt) | All constants: API URL, asset names, timeouts, size limits, FileProvider suffix |
| [`UpdateRepository.kt`](../app/src/main/java/com/example/mini_project/updates/UpdateRepository.kt) | HTTP fetch, JSON parsing, asset URL validation, metadata/checksum cross-check, `AppUpdate` model |
| [`UpdateDownloader.kt`](../app/src/main/java/com/example/mini_project/updates/UpdateDownloader.kt) | `DownloadManager` enqueueing, progress polling, direct fallback download, stall detection, file management |
| [`UpdatePolicy.kt`](../app/src/main/java/com/example/mini_project/updates/UpdatePolicy.kt) | Pure logic: version comparison, force-update determination, semantic version parsing |
| [`UpdateViewModel.kt`](../app/src/main/java/com/example/mini_project/updates/UpdateViewModel.kt) | Android ViewModel orchestrating the full lifecycle: check → download → verify → install; exposes `UpdateUiState` |

Test files:

| Test file | What it covers |
|:----------|:---------------|
| `UpdatePolicyTest.kt` | Version ordering, force/minimum policy, malformed versions, semantic comparison |
| `UpdateRepositoryTest.kt` | Release parsing, mandatory assets, metadata/checksum agreement, JSON/version/tag errors, rate-limit / 404 / 5xx / network failures |
| `UpdateDownloaderTest.kt` | Stall/fallback boundary, allowed HTTPS hosts, credential/port/redirect restrictions |

---

## 5. Update Detection

```
UpdateViewModel.onAppForeground()
    │
    ├── Is last check < 5 minutes ago?  →  skip (automatic cooldown)
    │
    └── checkForUpdates(manual = false)
            │
            ▼
        UpdateRepository.fetchLatestRelease()
            │  GET /repos/.../releases/latest
            │  GET update.json asset
            │  GET trailmesh.apk.sha256 asset
            │
            ▼
        UpdatePolicy.evaluate(installed, update)
            │
            ├── UpToDate  →  Idle state, no UI
            ├── Rejected  →  log, no UI (for automatic check)
            └── Available →  emit UpdateUiState.Available
```

Automatic checks run at most once every **5 minutes** (`AUTO_CHECK_COOLDOWN_MS`).
Manual checks (Settings → App Updates → Check for Updates) bypass the cooldown.

---

## 6. Update Lifecycle (Mermaid Sequence Diagram)

```mermaid
sequenceDiagram
    participant User
    participant App as TrailMesh App
    participant DM as Android DownloadManager
    participant GH as GitHub Releases API

    App->>GH: GET /releases/latest (unauthenticated)
    GH-->>App: Release JSON (tag, assets)
    App->>GH: GET update.json asset
    GH-->>App: update.json body
    App->>GH: GET trailmesh.apk.sha256 asset
    GH-->>App: SHA-256 hex string

    App->>App: UpdatePolicy.evaluate(installed, update)
    alt Update available
        App->>User: Show update dialog (version, notes, force flag)
        alt User taps Download
            App->>DM: DownloadManager.enqueue(apkUrl)
            DM->>GH: HTTPS download of trailmesh.apk
            GH-->>DM: APK bytes
            DM-->>App: STATUS_SUCCESSFUL (or STATUS_FAILED)
            alt DownloadManager stalls > 15s
                App->>GH: Direct HttpURLConnection fallback download
                GH-->>App: APK bytes (streamed to file)
            end
            App->>App: SHA-256 verify downloaded APK
            App->>App: Validate package name, versionCode, signing cert
            App->>User: "Ready to Install" dialog
            User->>App: Tap Install
            App->>App: FileProvider URI → PackageInstaller
            App->>User: Android system installer prompt
            User->>App: Approve installation
            App->>User: "Update Installed" confirmation
        else User taps Later
            App->>App: postpone() — suppress for this session
        end
    else Up to date
        App->>User: "TrailMesh is up to date" (manual check only)
    end
```

---

## 7. APK Download Flow

### Primary path — Android DownloadManager

1. `UpdateDownloader.enqueue()` submits the APK URL to `DownloadManager`.
2. `UpdateDownloader.monitor()` polls every 500 ms for `STATUS_SUCCESSFUL`,
   `STATUS_FAILED`, or `STATUS_PAUSED`.
3. If no byte progress is observed for **15 seconds** (`shouldFallbackToDirect`),
   the DownloadManager download is cancelled and the **direct fallback** begins.

### Fallback path — direct `HttpURLConnection`

- Implemented in `UpdateDownloader.downloadDirect()`.
- Only HTTPS is accepted. Allowed hosts are:
  - `github.com`
  - `objects.githubusercontent.com`
  - `releases.github.com`
- Credentials in the URL, non-standard ports, and redirects to non-allowlisted
  hosts are all rejected.
- Streams directly to the APK destination file with progress callbacks.

---

## 8. SHA-256 Verification

After download completes (either path), `UpdateViewModel.verifyAndPrepareInstall()`:

1. Reads the downloaded file byte-by-byte and computes SHA-256 via
   `MessageDigest`.
2. Compares the digest against the `.sha256` asset fetched from GitHub.
3. If `update.json` also supplies an `apkSha256` field, both must agree.
4. On any mismatch: the APK file is deleted, state transitions to `Failed`,
   and the user may retry.

---

## 9. APK Validation

Beyond checksum, the following are validated before the installer is opened:

| Check | Detail |
|:------|:-------|
| **File size** | Must be > 0 and ≤ `MAX_APK_BYTES` (250 MB) |
| **Package name** | Must be `com.example.mini_project` |
| **Version code** | Must match the `versionCode` from `update.json` |
| **Version name** | Must match the `versionName` from `update.json` |
| **Split APK** | Rejected — only monolithic APKs are accepted |
| **Signing certificate** | SHA-256 fingerprint must match the installed app |

---

## 10. Signing Certificate Verification

The signing certificate of the downloaded APK is compared against the
certificate of the currently installed application using `PackageManager`.

**Current signing certificate SHA-256** (debug key, v1.9.0+):
```
8B:E6:26:0D:55:F7:BA:DF:AD:58:5A:1D:59:90:9B:D4:B3:93:21:65:1D:95:47:2F:CC:EF:05:1C:5A:4F:EA:FE
```

**Previous signing certificate SHA-256** (debug key, v1.1.0–v1.8.2):
```
5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD
```

> ⚠️ **Key migration in v1.9.0:** The original Linux debug keystore was lost when the
> Linux installation was removed. v1.9.0 is signed with a new Windows debug key.
> Existing users must uninstall the previous app before installing v1.9.0; OTA
> verification will reject the new APK against the old certificate. All releases
> from v1.9.0 onward must use the new key.

> ⚠️ **Warning:** The current builds use the Android debug signing key.
> This is acceptable for controlled testing but not for wide public distribution.
> A dedicated production keystore must be created and used before any general
> public release. All subsequent OTA updates must use that same key.

---

## 11. Force Update Policy

`UpdatePolicy.evaluate()` sets `forceUpdate = true` when either:

- The release's `update.json` has `"forceUpdate": true`, **or**
- The installed `versionCode` is below `minimumSupportedVersionCode`.

When a forced update is active:
- The "Later" / postpone button is hidden.
- The force dialog **cannot** be dismissed by the user.

### SOS Emergency Bypass

If the user is actively in the SOS screen, the force-update dialog is
**suppressed** to preserve emergency access. A 15-minute bypass window
(`EMERGENCY_BYPASS_MS`) allows the app to remain fully usable during an
emergency. The forced dialog reappears after leaving the SOS screen or when
the bypass expires.

`UpdateViewModel.grantEmergencyAccess()` activates the bypass.

---

## 12. Installation Flow

```
UpdateViewModel.installUpdate()
    │
    ├── Check canRequestPackageInstalls()
    │       No  →  emit UpdateUiState.PermissionRequired
    │               User opens Settings via openInstallPermissionSettings()
    │               Returns via onAppForeground() → installUpdate() retry
    │
    └── Yes  →  FileProvider.getUriForFile(apkFile, authority)
                    │
                    └── Intent(ACTION_VIEW, apkUri, MIME=apk)
                            │
                            └── startActivity → Android system installer
```

`FileProvider` authority: `com.example.mini_project.fileprovider`
FileProvider path root (in `res/xml/file_paths.xml`):
```xml
<external-files-path name="updates" path="Download/updates/" />
```

---

## 13. Process Death Recovery

When the app is killed during a download, `recoverPendingDownload()` runs on
the next `UpdateViewModel` initialisation. It:

1. Reads the previously stored `downloadId` and `AppUpdate` from
   `SharedPreferences`.
2. Queries `DownloadManager` for the download's current status.
3. If completed: proceeds directly to SHA-256 verification.
4. If still in progress: resumes monitoring.
5. If failed / stalled: offers retry to the user.

---

## 14. UI States (`UpdateUiState`)

| State | When | User-visible effect |
|:------|:-----|:--------------------|
| `Idle` | No update check or up-to-date | Nothing shown |
| `Checking` | API call in flight | Progress indicator |
| `UpToDate` | versionCode ≤ installed | "Up to date" (manual check only) |
| `Available` | Newer version found | Update dialog |
| `Downloading` | DownloadManager or direct download active | Progress bar + cancel |
| `Verifying` | SHA-256 / APK validation | Progress indicator |
| `ReadyToInstall` | All checks passed | "Install" button |
| `PermissionRequired` | `canRequestPackageInstalls()` = false | Settings redirect |
| `Installing` | System installer launched | Informational |
| `Failed` | Any error | Error message + retry |
| `Installed` | Installer returned; new version detected | Success banner |

---

## 15. Network and Offline Behaviour

- **Automatic check failure** is logged silently; no dialog is shown to the
  user. The app continues working normally.
- **Manual check failure** shows a descriptive, retryable error dialog.
- A forced-update check failure does **not** block app usage or emergency SOS.

All communication uses HTTPS. `android:usesCleartextTraffic="false"` is set in
the manifest, preventing any cleartext HTTP from any component.

---

## 16. Security Considerations

| Risk | Mitigation |
|:-----|:-----------|
| Man-in-the-middle on APK download | TLS enforced; SHA-256 checksum verified against GitHub-hosted `.sha256` |
| Malicious APK with correct checksum | Signing certificate compared against installed app |
| Split APKs (non-standard install surface) | Explicitly rejected |
| Redirect to attacker host | Redirect host is validated against the allowlist |
| Credentials embedded in redirect URLs | URLs with `userInfo` component are rejected |
| Non-standard ports | Only default HTTPS port (443) is allowed |
| Oversized API/metadata responses | Hard capped at 512 KB (API), 256 KB (metadata), 8 KB (checksum) |
| Private access token exposure | No token is used; API called unauthenticated |
| Source code pushed to release repo | Architectural separation enforced by workflow rules |
