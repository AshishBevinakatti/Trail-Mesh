# TrailMesh — Release and Deployment Guide

> **For Developers and AI Agents:** This guide defines the canonical step-by-step
> process for creating, verifying, and publishing an Over-The-Air (OTA) update for
> TrailMesh. Follow every step in sequence. Never skip verification.

---

## 1. Prerequisites and Setup

Before initiating a release:

1. **Clean Git State:** Ensure the working directory in `AshishBevinakatti/Mini-project` is clean.
   ```bash
   git status
   ```
2. **Synchronized with Remote:** Confirm your local `main` branch matches `origin/main`.
   ```bash
   git fetch origin
   git log HEAD..origin/main
   ```
3. **Android Build Tools:** Ensure Android SDK build-tools (specifically `apksigner` and `aapt`/`aapt2`) are accessible in your `$PATH` or via `$ANDROID_HOME/build-tools/<version>/`.

---

## 2. Mandatory Release Approval Checkpoint (Gating Requirement)

Before incrementing version codes, building distribution APKs, or creating tags, the release process **MUST** pass through this approval gate:

```
[Development Completion] ──► [Release Readiness] ──► [User Approval Gate] ──► [Actual Publication]
                                                              │
                                                     (Must be explicitly
                                                      approved by user!)
```

### The 4 Distinct Stages:
1. **Development Completion (`IMPLEMENTATION_COMPLETE`):** Feature code, bug fixes, or improvements are fully written and committed in `AshishBevinakatti/Mini-project`.
2. **Release Readiness (`RELEASE_READY`):** All automated tests pass (`./gradlew :app:testDebugUnitTest`), assembleDebug succeeds, and working tree is verified clean via `git status`.
3. **User Release Approval (`AWAITING_USER_APPROVAL`):** The agent/developer presents the summary of changes and explicitly asks:
   > **"The update is complete. Do you want me to publish a new TrailMesh release on GitHub, or keep these changes in development for now?"**
4. **Actual Publication (`RELEASE_PUBLISHED`):** Only if the user explicitly approves may the steps below (version increment, APK compilation, checksum generation, and GitHub Release upload) proceed. If the user declines or postpones, the process stops immediately, and changes remain in development.

> ⛔ **HALT CONDITION:** Do NOT proceed to Step 3 below without explicit affirmative user consent.

---

## 3. Step 1: Develop and Verify Code in Private Repository

All modifications are strictly executed in the private source repository:
`AshishBevinakatti/Mini-project`.

Run the full automated test suite:
```bash
./gradlew :app:testDebugUnitTest
```
Ensure all tests (including `UpdatePolicyTest`, `UpdateRepositoryTest`, and `UpdateDownloaderTest`) pass with 0 failures.

---

## 4. Step 2: Increment Version Identifiers

Open `app/build.gradle.kts`:

```kotlin
android {
    defaultConfig {
        applicationId = "com.example.mini_project"
        minSdk = 26
        targetSdk = 37
        versionCode = 6        // Strictly increment: MUST be greater than latest published release (e.g. 5 -> 6)
        versionName = "1.3.0"  // Semantic version format: MAJOR.MINOR.PATCH
    }
}
```

### Version Increment Rules
- **`versionCode`**: Must be a strictly increasing positive integer. Android's package manager and `UpdatePolicy.evaluate()` will reject any update where `versionCode <= installed.versionCode`.
- **`versionName`**: Must strictly adhere to `MAJOR.MINOR.PATCH` without any prefix (no leading `v`).
- **Release Tag**: Will be prefixed with `v` (e.g., `v1.3.0`). The tag name in Git must match `"v" + versionName`.

---

## 5. Step 3: Build and Verify the APK

### Build the APK
Depending on whether debug signing or a release keystore is configured:
```bash
# Build assembleDebug (used for testing and current dev baseline)
./gradlew :app:assembleDebug

# OR for production release builds (when keystore is configured)
./gradlew :app:assembleRelease
```

Locate the generated APK:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release-unsigned.apk` (or signed)

Copy and rename the target APK to the standard asset name `trailmesh.apk`:
```bash
cp app/build/outputs/apk/debug/app-debug.apk trailmesh.apk
```

### Verify APK Package Badging
Verify package name, `versionCode`, and `versionName`:
```bash
aapt dump badging trailmesh.apk | grep -E "package: name|versionCode|versionName"
```
**Expected Output:**
```
package: name='com.example.mini_project' versionCode='6' versionName='1.3.0'
```

### Verify Signing Certificate Fingerprint
```bash
apksigner verify --print-certs trailmesh.apk
```
Confirm the SHA-256 digest matches the installed application's signing identity:
```
Signer #1 certificate SHA-256 digest: 5c94e65a732b3662c4c1c7165cd3130831aa95eeff92ceb7bbc1ffe52391acbd
```

> ⚠️ **CRITICAL:** If the signing certificate differs from the version currently installed on users' devices, Android will abort the in-place package update with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.

---

## 6. Step 4: Generate Checksums & Metadata

### 1. Compute SHA-256 Checksum
```bash
sha256sum trailmesh.apk > trailmesh.apk.sha256
```
Verify the contents:
```bash
cat trailmesh.apk.sha256
# Format: <64-hex-characters>  trailmesh.apk
```

Extract the raw 64-character hash:
```bash
RAW_SHA256=$(awk '{print $1}' trailmesh.apk.sha256)
echo "$RAW_SHA256"
```

### 2. Construct `update.json`
Create `update.json` in the same directory:
```json
{
  "versionName": "1.3.0",
  "versionCode": 6,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Comprehensive description of improvements and fixes\n- Preserved offline mesh routing and Emergency SOS",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "<INSERT_RAW_SHA256_HERE>"
}
```

**Field Validation Checklist:**
- [ ] `versionName` matches the tag without `v`
- [ ] `versionCode` matches the APK `versionCode` exactly
- [ ] `apkFileName` is `"trailmesh.apk"`
- [ ] `apkSha256` exactly matches the hash in `trailmesh.apk.sha256`
- [ ] `forceUpdate` is `true` only if older versions must be blocked from continuing

---

## 7. Step 5: Tag Source Code in Private Repository

Create an annotated Git tag in `AshishBevinakatti/Mini-project`:
```bash
git add app/build.gradle.kts
git commit -m "chore(release): prepare TrailMesh v1.3.0"
git tag -a v1.3.0 -m "TrailMesh 1.3.0"

# Push commit and tag to the private repository
git push origin main
git push origin v1.3.0
```

---

## 8. Step 6: Publish to Public Release Repository

Navigate to the public release repository:
[https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/new](https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/new)

1. **Tag version:** `v1.3.0` (create tag on publish)
2. **Release title:** `TrailMesh 1.3.0`
3. **Release description:** Paste release notes summarizing user-facing changes.
4. **Attach Release Assets (Must be exactly these 3 files):**
   - `trailmesh.apk`
   - `trailmesh.apk.sha256`
   - `update.json`
5. **Release Settings:**
   - [ ] Do **NOT** check "Set as a pre-release" (unless intentionally running a beta test)
   - [ ] Do **NOT** check "Set as a draft" (drafts are invisible to unauthenticated API queries)
6. Click **Publish release**.

---

## 9. Step 7: Post-Publication Validation

Immediately verify that the public endpoint exposes the new release:

```bash
# 1. Query GitHub latest release endpoint
curl -s https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest | grep -E "tag_name|name"

# 2. Verify update.json download without authentication
curl -sL https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.3.0/update.json

# 3. Verify sha256 checksum asset download
curl -sL https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.3.0/trailmesh.apk.sha256

# 4. Verify remote APK checksum matches published hash
curl -sL https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.3.0/trailmesh.apk | sha256sum
```

---

## 10. Step 8: Over-The-Air (OTA) Device Testing

Before announcing the release:

1. **In-Place Upgrade Test:**
   - Have a test device or emulator running the previous version (e.g. `1.2.2`).
   - Open TrailMesh → Navigate to **Settings → App Updates**.
   - Tap **Check for Updates**.
   - Verify the update prompt displays the new version name and release notes.
   - Tap **Download Update** and observe progress.
   - Tap **Install Update** and confirm the package installer finishes without error.
   - Verify previous chats, peers, and settings are preserved.
2. **Fresh Installation Test:**
   - Install `trailmesh.apk` directly on a fresh device.
   - Confirm launch, onboarding, and mesh operations succeed.
3. **Emergency SOS Verification:**
   - If `forceUpdate = true`, verify that the SOS screen remains accessible and the alarm functions normally without blocking emergency actions.
