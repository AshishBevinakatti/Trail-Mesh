# TrailMesh — AI Agent Project Context & Operational Guidelines

> ⚠️ **MANDATORY INSTRUCTION FOR ALL AI AGENTS & DEVELOPERS:**
> Before modifying Git configuration, OTA functionality, release configuration,
> application versioning, signing configuration, or deployment logic, you MUST
> read this document and the related architecture documents in `docs/` first.

---

## 1. Dual-Repository Architecture

TrailMesh is partitioned into two distinct GitHub repositories with strictly separated roles:

```
┌────────────────────────────────────────────────────────┐
│   PRIVATE REPOSITORY: AshishBevinakatti/Mini-project   │
│   • Complete Android source code (Kotlin/Compose/XML)  │
│   • Gradle build scripts & configurations              │
│   • Git branch history, tags, and commits              │
│   • Architecture documentation & test suites           │
└────────────────────────────────────────────────────────┘
                           │
                           │  Build & Package
                           ▼
┌────────────────────────────────────────────────────────┐
│  PUBLIC REPOSITORY: AshishBevinakatti/TrailMesh-Releases│
│   • Compiled distribution APK (trailmesh.apk)          │
│   • Release metadata (update.json)                     │
│   • Checksum asset (trailmesh.apk.sha256)              │
│   • NO SOURCE CODE, NO GRADLE FILES, NO SECRETS        │
└────────────────────────────────────────────────────────┘
```

1. **Private Source Code Repository:**
   - **URL:** [https://github.com/AshishBevinakatti/Mini-project](https://github.com/AshishBevinakatti/Mini-project)
   - **Visibility:** **PRIVATE**
   - **Scope:** Contains all Android app code, BLE mesh protocols, chat, SOS, offline image transfers, Room migrations, and OTA update logic. Normal engineering and commits happen exclusively here.
2. **Public OTA Distribution Repository:**
   - **URL:** [https://github.com/AshishBevinakatti/TrailMesh-Releases](https://github.com/AshishBevinakatti/TrailMesh-Releases)
   - **Visibility:** **PUBLIC**
   - **Scope:** Hosts compiled, signed Android APK releases and associated metadata (`update.json`, `trailmesh.apk.sha256`). Used exclusively by the app's unauthenticated updater.

---

## 2. OTA Update API Endpoint & Mechanism

- **Configured Endpoint:**
  `https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest`
- **Configured in Code:** `app/src/main/java/com/example/mini_project/updates/UpdateConfig.kt`
- **Public Access:** The GitHub Releases API is queried without authorization tokens. The release repository MUST remain public so end users never require GitHub credentials to receive updates.
- **Payload Verification:** Downloaded APKs are strictly validated against the published SHA-256 checksum and cross-checked against the installed app's signing certificate before invoking Android's `PackageInstaller`.

---

## 3. Signing Compatibility Rules

- Every OTA update is installed as an **in-place update** over the existing application package (`com.example.mini_project`).
- Android enforces that the digital signature of an update APK **must exactly match** the certificate of the installed APK.
- **Current Signing Certificate Fingerprint (Debug Key, v1.9.0+):**
  `8B:E6:26:0D:55:F7:BA:DF:AD:58:5A:1D:59:90:9B:D4:B3:93:21:65:1D:95:47:2F:CC:EF:05:1C:5A:4F:EA:FE`
- **Historical Fingerprint (Debug Key, v1.1.0–v1.8.2):**
  `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD`
- **v1.9.0 Key Migration:** The original Linux debug keystore was lost when the Linux
  installation was removed. v1.9.0 is signed with a new Windows debug key, so users on
  v1.8.2 and earlier must uninstall and reinstall. All releases from v1.9.0 onward must
  use the new key stored outside Git (`D:\personal work\TrailMesh\keystores\debug.keystore`).
- **Rule:** Never regenerate, replace, or alter the signing key without a formal key-migration strategy. Changing the key causes Android to abort installation with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
- **Production Note:** If transitioning to a production release key, all installed devices must be migrated simultaneously or reinstalled cleanly. Never commit `.jks` or `.keystore` files or passwords to either repository.

---

## 4. Existing OTA Implementation (Preserve & Protect)

The OTA subsystem is already fully implemented, tested, and active. Do NOT rewrite or remove it.

Key source files to inspect before making updates-related changes:
- [`UpdateConfig.kt`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/java/com/example/mini_project/updates/UpdateConfig.kt): Constants, timeouts, endpoints, asset names.
- [`UpdateRepository.kt`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/java/com/example/mini_project/updates/UpdateRepository.kt): Unauthenticated HTTP fetcher, URL allowlist validation, JSON parser.
- [`UpdateDownloader.kt`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/java/com/example/mini_project/updates/UpdateDownloader.kt): `DownloadManager` enqueueing, progress monitoring, 15-second stall detection, direct `HttpURLConnection` fallback.
- [`UpdatePolicy.kt`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/java/com/example/mini_project/updates/UpdatePolicy.kt): Pure version evaluation, semantic versioning checks, force update policy.
- [`UpdateViewModel.kt`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/java/com/example/mini_project/updates/UpdateViewModel.kt): UI state machine (`UpdateUiState`), permission management, process death recovery, emergency SOS bypass.
- [`AndroidManifest.xml`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/AndroidManifest.xml): `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `FileProvider` declaration.
- [`file_paths.xml`](file:///run/media/ash_63/DATA/TrailMesh/Projects/app/src/main/res/xml/file_paths.xml): FileProvider export path for `Download/updates/`.

---

## 5. Mandatory Release Approval Policy

Whenever an AI coding agent completes an application update, feature, bug fix, or meaningful code change:

1. **Verify Implementation:** Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug`.
2. **Inspect Git Working Tree:** Ensure clean state and no unintended file modifications.
3. **Summarize Work:** Clearly explain the changes delivered and state release readiness.
4. **Ask the Exact Approval Question:**
   > **"The update is complete. Do you want me to publish a new TrailMesh release on GitHub, or keep these changes in development for now?"**
5. **Wait for Explicit User Response:**
   - **If user approves (Option A):** Follow [`docs/RELEASE_AND_DEPLOYMENT_GUIDE.md`](RELEASE_AND_DEPLOYMENT_GUIDE.md) to increment version, build, checksum, tag, and publish to `AshishBevinakatti/TrailMesh-Releases`.
   - **If user declines or postpones (Option B):** Keep all changes in development in the private source repository (`AshishBevinakatti/Mini-project`). Do NOT publish, do NOT tag, and do NOT discard work.

For complete rules, state machine, and edge case handling, see [`docs/RELEASE_APPROVAL_POLICY.md`](RELEASE_APPROVAL_POLICY.md).

---

## 6. Operations Prohibited Without Explicit User Approval

AI agents must **NEVER** perform any of the following actions autonomously:

1. **Do NOT publish GitHub releases autonomously:** Publishing to `TrailMesh-Releases` requires explicit user release approval.
2. **Do NOT upload APKs or checksums autonomously:** Binary releases must never be uploaded without explicit user instruction.
3. **Do NOT bump version numbers without release approval:** Keep development versions stable until a release is scheduled.
4. **Do NOT push source code to `TrailMesh-Releases`:** Only compiled APKs and release metadata belong there.
5. **Do NOT make `Mini-project` public:** The source repository must remain private.
6. **Do NOT delete or rewrite Git history:** Never run `git reset --hard`, `git push --force`, or rebase pushed commits.
7. **Do NOT change the Git remote URLs:** `origin` must remain pointed at `git@github.com:AshishBevinakatti/Mini-project.git`.
8. **Do NOT commit credentials or secrets:** No tokens, passwords, keystores, or private encryption keys in code or documentation.
9. **Do NOT remove uncommitted changes:** Always verify working tree state with `git status` before executing Git commands.

---

## 7. How AI Agents Should Verify Changes

Whenever working on the TrailMesh codebase:

1. **Run Unit Tests:**
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
   Ensure all tests (including mesh routing, crypto, conversation builder, and OTA test suites) pass cleanly.
2. **Verify Full Compilation:**
   ```bash
   ./gradlew :app:assembleDebug
   ```
3. **Audit Documentation & Code Parity:**
   Check that changes to protocol envelopes, database entities, or UI screens are reflected accurately in `docs/` without creating contradictions.
