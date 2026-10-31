# TrailMesh OTA Updates

TrailMesh updates itself from **public GitHub Releases**. There is no update
server, no paid hosting, no analytics endpoint, and no secret token embedded in
the APK. The updater reads the latest release through the GitHub REST API,
downloads the APK with Android's `DownloadManager`, verifies it, and hands it to
Android's package installer.

> The update flow is intentionally conservative. A release is ignored unless
> every required artifact and every identity check passes. TrailMesh never
> installs an APK silently.

> **Repository split:** source code lives in the private
> `AshishBevinakatti/Mini-project` repository. Release assets are published from
> the public `AshishBevinakatti/TrailMesh-Releases` repository. Never upload
> source code, keystores, or signing secrets to the release repository.

---

## 1. How the update flow works

```text
App start / foreground / Settings "App Updates"
        |
        v
GET https://api.github.com/repos/{owner}/{repo}/releases/latest
        |
        +-- 404 / no release ----------> "No TrailMesh releases are available yet."
        +-- 403 / 429 rate limit ------> "GitHub's release service is rate-limited..."
        +-- 5xx / network error -------> retryable error
        |
        v
Read release tag (must be vMAJOR.MINOR.PATCH)
        |
        v
Download update.json from the release assets
        |
        v
Validate versionName, versionCode, apkFileName, minimumSupportedVersionCode,
forceUpdate, optional apkSha256
        |
        v
Download trailmesh.apk.sha256 and compare it with update.json (if present)
        |
        v
Download trailmesh.apk with DownloadManager (system notification + progress)
        |
        v
Verify SHA-256, APK package name, versionCode/versionName, split-APK status,
and signing certificate against the installed app
        |
        v
Android package installer (explicit user confirmation)
```

The automatic check is rate-limited to once every **5 minutes**. A manual check
from **Settings → App Updates** bypasses the cooldown. A version the user chose
to postpone is remembered across launches, so it is not prompted again in a new
session unless the user checks manually. Forced updates are exempt from the
normal "Later" path.

### Force-update policy and SOS

A release is mandatory when either:

- `forceUpdate` is `true` in `update.json`, or
- the installed `versionCode` is lower than `minimumSupportedVersionCode`.

The mandatory dialog has no normal dismiss button. It does provide an
**Emergency SOS access** action that hides the dialog for **15 minutes** and
opens the SOS screen. In addition, the forced-update dialog is suppressed while
the SOS screen is already visible; it reappears when the user leaves SOS. This
keeps emergency functionality available even if GitHub is unreachable or the
user cannot install an update immediately.

---

## 2. Source files

| File | Responsibility |
| --- | --- |
| `app/src/main/java/com/example/mini_project/updates/UpdateConfig.kt` | Central GitHub owner/repository, cooldowns, size limits, asset names, permissions constants |
| `updates/UpdateModels.kt` | `SemanticVersion`, `InstalledVersion`, `AppUpdate`, `UpdateError`, result types |
| `updates/UpdatePolicy.kt` | Pure versionCode-first update decision; unit-testable without Android |
| `updates/UpdateChecker.kt` | Reads the installed version and applies the policy |
| `updates/UpdateRepository.kt` | GitHub API fetch, release/tag/metadata validation, HTTPS/host allowlist, checksum asset handling |
| `updates/UpdatePreferences.kt` | Cooldown, postponed version, pending-download persistence for process-death recovery |
| `updates/UpdateDownloader.kt` | `DownloadManager` enqueue, polling, cancellation, storage checks, error messages |
| `updates/UpdateInstaller.kt` | SHA-256, package/version/signature verification, `FileProvider`, package-installer intent, install-permission settings |
| `updates/UpdateViewModel.kt` | State machine: check, prompt, download, verify, install, recovery, force-update/SOS policy |
| `ui/screens/updates/UpdateDialog.kt` | Update dialog, progress, release notes, permission guidance, force warning, SOS bypass |
| `MainActivity.kt` | Creates the update ViewModel and hosts the update overlay |
| `ui/screens/settings/SettingsScreen.kt` | Manual "App Updates" check row |
| `ui/navigation/NavGraph.kt` | Passes the update ViewModel to Settings |
| `AndroidManifest.xml` | `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `FileProvider` |
| `res/xml/file_paths.xml` | Read-only `FileProvider` path for downloaded APKs |

No new runtime networking dependency is used. The updater uses
`HttpURLConnection` and `org.json`, both available on Android. The only added
test dependency is the JVM implementation of `org.json` so release parsing can
be unit tested off-device.

---

## 3. Configuration

Edit **one file** to point the app at a different repository:

```kotlin
// app/src/main/java/com/example/mini_project/updates/UpdateConfig.kt
const val GITHUB_OWNER = "AshishBevinakatti"
const val GITHUB_REPOSITORY = "TrailMesh-Releases"
```

The **release repository** must be **public**. The source repository can remain
private. The updater deliberately uses the unauthenticated GitHub REST API and
never embeds a personal access token.

The API endpoint is:

```text
https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest
```

If you fork or rename the release repository, update both constants and publish
the release from that repository. Changing only the repository name in the build
script is not enough.

---

## 4. Release contract

Every published release must have:

1. Tag format `vMAJOR.MINOR.PATCH`, for example `v1.1.0`.
2. Exactly these three asset names (case-sensitive):
   - `trailmesh.apk`
   - `update.json`
   - `trailmesh.apk.sha256`
3. A `versionName` in `update.json` equal to the tag without the leading `v`.
4. A `versionCode` strictly greater than every previously published
   `versionCode`.
5. The same application ID (`com.example.mini_project`) and the same signing
   certificate as the installed app.

### `update.json`

Required fields:

| Field | Type | Notes |
| --- | --- | --- |
| `versionName` | string | `MAJOR.MINOR.PATCH`; must equal the tag without `v` |
| `versionCode` | integer | Positive, ≤ `2,100,000,000`; Android's ordering value |
| `apkFileName` | string | Must match the APK asset name; normally `trailmesh.apk` |
| `releaseNotes` | string | Shown in the dialog; Markdown-style bullet lines are rendered as bullets |
| `minimumSupportedVersionCode` | integer | Installed codes below this are forced to update; use `1` if no minimum |
| `forceUpdate` | boolean | `true` makes the update mandatory even above the minimum |

Optional field:

| Field | Type | Notes |
| --- | --- | --- |
| `apkSha256` | string | 64 hex characters. If present it **must** match `trailmesh.apk.sha256`; the published checksum asset is always required |

Example:

```json
{
  "versionName": "1.1.0",
  "versionCode": 2,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Fixed BLE reconnect handling\n- Improved SOS delivery reliability\n- Reduced image transfer memory use",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"
}
```

The updater also accepts a release body as the release-notes fallback if
`releaseNotes` is omitted, and defaults a missing `apkFileName` to
`trailmesh.apk`. Publishing all fields explicitly is recommended.

### `trailmesh.apk.sha256`

Generate it from the **final** APK after signing:

```bash
sha256sum trailmesh.apk > trailmesh.apk.sha256
cat trailmesh.apk.sha256
```

Example contents:

```text
9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08  trailmesh.apk
```

The parser accepts the standard `sha256sum` format. A release with no
`trailmesh.apk.sha256` asset is rejected even if `update.json` contains
`apkSha256`.

### Version rules

- `versionCode` is authoritative for deciding whether an update exists.
- `versionName` is **not** compared lexicographically. It must parse as
  `MAJOR.MINOR.PATCH` and match the release tag.
- The policy also rejects metadata that claims a higher `versionCode` while
  advertising a semantically older `versionName`; this catches inconsistent
  releases rather than treating version names as the primary ordering.
- Never reuse or decrease `versionCode`. Android will not install a downgrade.

---

## 5. Publishing a release

### 5.1 Bump the app version

Edit `app/build.gradle.kts`:

```kotlin
versionCode = 2
versionName = "1.1.0"
```

The tag will be `v1.1.0`. The `versionName` in `update.json` must be exactly
`1.1.0`.

### 5.2 Build the signed APK

```bash
./gradlew :app:assembleRelease
```

With the current project configuration the release build uses the debug signing
configuration. That is fine for local testing, but **not** for a public release.
See [Signing and key management](#6-signing-and-key-management).

The output is typically:

```text
app/build/outputs/apk/release/app-release.apk
```

Verify the package, version, and signer before publishing:

```bash
$ANDROID_HOME/build-tools/<version>/aapt dump badging app-release.apk | head
$ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs app-release.apk
```

### 5.3 Prepare the three assets

```bash
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk dist/trailmesh.apk
cd dist
sha256sum trailmesh.apk > trailmesh.apk.sha256
```

Create `update.json` next to the APK and checksum, using the example above.
Make sure `apkSha256`, if present, is copied from `trailmesh.apk.sha256`.

### 5.4 Create the GitHub release

Run these commands against the public release repository, not the private
source repository. Upload only the three release assets; never upload source
code or signing material.

Using the GitHub CLI:

```bash
gh release create v1.1.0 \
  -R AshishBevinakatti/TrailMesh-Releases \
  --title "TrailMesh 1.1.0" \
  --notes-file release-notes.md \
  trailmesh.apk update.json trailmesh.apk.sha256
```

Or use the GitHub web UI:

1. Open **Releases → Draft a new release**.
2. Choose/create tag `v1.1.0`.
3. Attach `trailmesh.apk`, `update.json`, and `trailmesh.apk.sha256`.
4. Make sure **Set as a pre-release** and **Save as draft** are unchecked.
5. Publish the release.

`/releases/latest` does not return drafts or pre-releases, and the app rejects
both if they somehow appear.

To replace assets on an existing release:

```bash
gh release upload v1.1.0 -R AshishBevinakatti/TrailMesh-Releases \
  trailmesh.apk update.json trailmesh.apk.sha256 --clobber
```

### 5.5 Verify what the app will see

```bash
curl -s https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest \
  | jq '{tag_name, draft, prerelease, assets: [.assets[].name]}'
```

Expected asset list:

```json
["trailmesh.apk", "update.json", "trailmesh.apk.sha256"]
```

Then check the metadata and checksum URLs directly:

```bash
curl -L -o /tmp/update.json \
  https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.1.0/update.json
curl -L -o /tmp/trailmesh.apk.sha256 \
  https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.1.0/trailmesh.apk.sha256
sha256sum /tmp/trailmesh.apk
```

The last hash must match `trailmesh.apk.sha256`.

---

## 6. Signing and key management

### Current state

`app/build.gradle.kts` currently has:

```kotlin
release {
    isMinifyEnabled = false
    signingConfig = signingConfigs.getByName("debug")
}
```

This produces a release APK signed with the local debug keystore. It is
convenient for testing, but a debug keystore is machine-specific and is not a
safe public release key.

### Before the first public release

1. Create a dedicated release keystore.
2. Configure `release` to use it.
3. Keep the keystore and passwords out of Git.
4. Back up the keystore and credentials in at least two secure locations.
5. Never change the signing key after users have installed the app.

Example keystore creation:

```bash
keytool -genkeypair -v \
  -keystore trailmesh-release.jks \
  -alias trailmesh \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Create an untracked `keystore.properties` in the project root:

```properties
storeFile=../trailmesh-release.jks
storePassword=...
keyAlias=trailmesh
keyPassword=...
```

Configure signing in `app/build.gradle.kts` (example; adjust paths and keep
secrets out of source control):

```kotlin
import java.util.Properties

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    signingConfigs {
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
        }
    }
}
```

Add to `.gitignore`:

```gitignore
keystore.properties
*.jks
*.keystore
```

### Existing debug-signed installs

The updater compares the installed app's signing certificate with the
downloaded APK's certificate. If you switch from a debug key to a new production
key, existing debug installs **cannot** update in place; Android rejects the
signature mismatch. Those users must uninstall and reinstall once. If you have
already distributed debug-signed builds and must preserve in-place updates,
keep using that exact key (not recommended for production) or plan a one-time
reinstall migration.

Changing `applicationId` also creates a different app and breaks updates. Keep
`com.example.mini_project`.

---

## 7. Security model

- **HTTPS only.** `android:usesCleartextTraffic="false"` is set. API and asset
  URLs must use HTTPS.
- **Host allowlist.** Download URLs must be on GitHub or a GitHub release-asset
  CDN host. `github.com` URLs must point at this repository's
  `/releases/download/` path. Redirects are checked again.
- **No credentials in URLs.** User-info in URLs is rejected.
- **Tag/metadata agreement.** The tag must be `vMAJOR.MINOR.PATCH`, and
  `update.json` `versionName` must match it.
- **Bounded metadata.** API, metadata, and checksum responses have size limits.
  APK size is capped at 250 MB.
- **Published checksum required.** `trailmesh.apk.sha256` must exist and contain
  a SHA-256 hash. If `update.json` also has `apkSha256`, the two must agree.
- **Download verification.** Before installation the app checks:
  - file exists, is non-empty, and matches the published byte size;
  - SHA-256 matches the published checksum;
  - package name is `com.example.mini_project`;
  - APK `versionCode` and `versionName` match the release metadata;
  - the APK is not a split APK;
  - the APK signer certificate set exactly matches the installed app's signer
    certificate set.
- **No silent install.** The app only opens Android's package installer with a
  `FileProvider` URI and `FLAG_GRANT_READ_URI_PERMISSION`. The user must confirm
  the install in the system UI.
- **Install permission.** `REQUEST_INSTALL_PACKAGES` is declared because
  Android requires it to open the package installer for an app-distributed APK.
  The app explains the setting and opens the per-app "Install unknown apps"
  screen. It never bypasses the system prompt.
- **No update token.** The release repository is public; no GitHub token is shipped.
- **Emergency access.** Forced updates provide a 15-minute SOS bypass, and the
  forced dialog is suppressed while the SOS screen is visible.

### Known limits

- Public release repository only; a private release repository returns 404 to
  the unauthenticated API.
- Unauthenticated GitHub API limit is 60 requests/hour per IP. The 6-hour
  cooldown keeps normal use far below that.
- No delta/patch updates; every update downloads the full APK.
- No Play Store in-app update API; this is an APK-distribution flow.
- No APK signature key rotation migration. The installed and new signer sets
  must match.
- No downgrade support. Android and the updater both require a higher
  `versionCode`.
- Downloads are stored in app-specific external storage. Uninstalling the app
  removes them.

---

## 8. Runtime behavior

### Checks

- On ViewModel creation (app start).
- On `ON_RESUME` through `LifecycleEventEffect` in `UpdateHost`.
- Manually from **Settings → App Updates**.

Automatic checks use a persisted last-attempt timestamp and a 6-hour cooldown.
Manual checks bypass the cooldown and a previous "Later" choice. A version
already prompted in the current process is not prompted again automatically.
The postponed version code is persisted across launches.

### Download

- `DownloadManager` downloads to:
  `getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)/updates/trailmesh-<versionCode>.apk`
- A system download notification is shown
  (`VISIBILITY_VISIBLE_NOTIFY_COMPLETED`).
- Free space is checked before enqueue; DownloadManager also reports
  `ERROR_INSUFFICIENT_SPACE`.
- Progress is polled every 500 ms. There is no deprecated broadcast receiver.
- The download ID and metadata are persisted so an interrupted process can
  reattach after restart.
- Cancel removes the DownloadManager entry and deletes the partial APK.
- Network interruption, HTTP errors, redirect errors, and storage errors are
  mapped to user-facing retryable messages.
- If `DownloadManager` reports an active download but makes no byte progress
  for 15 seconds, TrailMesh cancels it and falls back to an in-app HTTPS
  download. This covers OEM download managers that stay in `PENDING`/`PAUSED`
  and devices that stall while roaming. The fallback resumes a `.part` file
  with an HTTP `Range` request and reports progress directly.

### Verification and installation

- After DownloadManager reports success, the APK is verified on a background
  dispatcher.
- If verification fails, the pending download is cleared and the file is
  deleted; the user can retry a fresh download.
- If the install permission is missing, the app shows an explanation and opens
  the system settings screen. Returning to the app refreshes the state.
- After the installer returns, `ON_RESUME` checks whether the installed
  `versionCode` reached the target and shows an "Update Installed" confirmation.

### Permission notes

For OTA, the manifest adds only these two permissions:

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
```

`REQUEST_INSTALL_PACKAGES` is a sensitive permission. It is used only to open
the system installer for a user-initiated update. It is not needed for normal
mesh/BLE operation and does not grant silent installation.

---

## 9. Error handling

| Situation | Detection | User-facing behavior |
| --- | --- | --- |
| No releases | HTTP 404 from `/releases/latest` | "No TrailMesh releases are available yet." (manual check) |
| Rate limit | HTTP 403/429 with rate-limit signal | Retryable "GitHub's release service is rate-limited..." |
| Offline / DNS / timeout | `IOException` / `SocketTimeoutException` | Retryable "Could not reach GitHub..." |
| GitHub server error | HTTP 5xx | Retryable "GitHub is temporarily unavailable..." |
| Invalid API JSON | `JSONException` | Non-retryable "release could not be verified" |
| Invalid `update.json` | Parse/field validation | Non-retryable error with detail |
| Missing asset | Asset name not found | Non-retryable "latest release is missing a required file" |
| Malformed tag/version | Semantic version validation | Non-retryable error |
| Tag/metadata mismatch | `versionName` != tag | Non-retryable error |
| Checksum mismatch | SHA-256 comparison | Pending download cleared; retry downloads again |
| Wrong package/signature | PackageManager checks | Pending download cleared; retry downloads again |
| Insufficient storage | Preflight `StatFs` and DownloadManager | Retryable storage message |
| Interrupted download | DownloadManager `STATUS_FAILED` / reason | Retryable message |
| Install permission missing | `canRequestPackageInstalls()` | Explanation + Open Settings + retry |
| User cancels download | Cancel action | Returns to the update-available dialog |
| Forced update check fails | Network/API error | No block; app remains usable, SOS accessible |

Automatic-check failures are logged and otherwise silent; the app does not
interrupt the user with a network error on startup. Manual checks show the
failure dialog.

---

## 10. Testing

### Unit tests

```bash
./gradlew :app:testDebugUnitTest
```

Coverage relevant to OTA:

- `UpdatePolicyTest` — versionCode ordering, forced/minimum policy, malformed
  versions, semantic version numeric comparison, tag parsing.
- `UpdateRepositoryTest` — valid release parsing, mandatory checksum asset,
  metadata/checksum agreement, missing assets, malformed JSON/versions/tags,
  untrusted URLs, draft/prerelease rejection, rate limit, 404, 5xx, network
  failure, defaults.
- `UpdateDownloaderTest` — stall/fallback boundary and the HTTPS host,
  credential, port, and redirect restrictions used by the direct downloader.

The repository tests use a fake `UpdateHttpFetcher`; no network is required.

### Build

```bash
./gradlew :app:assembleDebug
```

### Manual device matrix

Test at least:

- Android 8.0/8.1 (API 26/27) — install-unknown-apps permission flow.
- Android 10/11 — scoped storage and DownloadManager destination.
- Android 12/13 — BLE permissions remain intact; notification behavior.
- Android 14–17 (target SDK 37) — package installer and unknown-sources
  settings.

Scenarios:

1. **No release** — fresh repo with no published release; manual check shows a
   clear message.
2. **Normal update** — install `versionCode` N, publish N+1, start the app;
   verify prompt, download notification, progress, verification, installer,
   and "Update Installed".
3. **Postpone** — tap Later; verify no repeated automatic prompt in the same
   session or after restart; manual check prompts again.
4. **Force update** — publish `forceUpdate: true` or raise
   `minimumSupportedVersionCode`; verify no normal dismiss; verify Emergency SOS
   access works and the SOS screen remains usable.
5. **Install permission** — revoke "Install unknown apps"; verify explanation,
   settings round trip, and continuation.
6. **Offline** — disable network; verify retryable error on manual check and
   no startup block.
7. **Missing asset** — publish without `trailmesh.apk.sha256`; verify rejection.
8. **Checksum tamper** — replace the APK after generating the checksum; verify
   rejection and file cleanup.
9. **Wrong signature** — sign a test APK with a different key; verify
   certificate-mismatch rejection.
10. **Interrupted download** — kill the app during download, reopen; verify
    DownloadManager recovery or a clean retry.
11. **Low storage** — fill storage; verify preflight message and DownloadManager
    error handling.
12. **Process death** — kill the app after download completes but before
    install; reopen; verify pending download is recovered and verified.
13. **SOS while force dialog** — trigger a force update and navigate to SOS;
    verify the forced dialog does not cover the SOS screen and reappears after
    leaving SOS.
14. **Malformed release metadata** — test invalid JSON, bad tag, mismatched
    versionName, and non-numeric versionCode; verify non-retryable errors.

### Testing a release without publishing to the real repo

Use a separate public test repository and temporarily change
`UpdateConfig.GITHUB_OWNER` / `GITHUB_REPOSITORY` in a local test build. Do not
commit test credentials or test repository values. Alternatively, publish a
test release with a higher `versionCode` to the real repo, install the previous
APK on a device, and then delete the test release. Never leave a test release as
`latest` for production users.

---

## 11. Troubleshooting

| Symptom | Likely cause | Fix |
| --- | --- | --- |
| "No TrailMesh releases are available yet." | Release repo private, no published release, wrong owner/repo, or release is draft/prerelease | Make the release repo public; publish a non-draft, non-prerelease release; check `UpdateConfig` |
| Rate-limited message | More than 60 unauthenticated API calls/hour from the device IP | Wait; normal 6-hour cooldown prevents this; manual checks can hit it |
| "missing a required file" | Asset name typo or missing `trailmesh.apk.sha256` | Upload all three exact names |
| "update.json versionName does not match release tag" | Tag `v1.1.0` but metadata `1.0.0` | Make metadata match tag without `v` |
| "checksum asset disagree" | APK rebuilt after checksum, or metadata copied from another build | Rebuild final APK, regenerate `.sha256`, update `apkSha256` |
| "signed with a different certificate" | Release built with a different keystore | Use the same keystore as installed app; otherwise users must reinstall |
| Installer does not open | `REQUEST_INSTALL_PACKAGES` missing or unknown-apps disabled | Check manifest; enable Settings → Apps → TrailMesh → Install unknown apps |
| Download fails with storage error | Low free space or unavailable external storage | Free space; retry |
| Update never appears | `versionCode` not higher, or tag/version mismatch | Bump `versionCode`; republish |
| App shows old version after install | Android installer still open or install canceled | Return to app; check Settings → App Updates |
| `aapt`/`apksigner` not found | Build-tools path not on `PATH` | Use `$ANDROID_HOME/build-tools/<version>/...` |
| Release asset download returns HTML | Wrong URL or GitHub redirect issue | Use the `browser_download_url` from the release API; verify with `curl -L` |

---

## 12. Operational checklist

Use [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) for every release. At minimum:

- versionCode increased and versionName/tag match;
- APK signed with the production key (or the exact existing key);
- all three assets uploaded;
- checksum generated from the final signed APK;
- release published, not draft/prerelease;
- update tested from the previous installed version, including force/SOS;
- keystore backed up; no secrets committed.
