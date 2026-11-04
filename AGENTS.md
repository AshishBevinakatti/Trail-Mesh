# TrailMesh — Agent Guidelines & Instructions

Welcome to the **TrailMesh** repository.

Before modifying Git configuration, OTA update functionality, release settings, application versioning, signing keys, or deployment pipelines, you **MUST** read the architectural documentation in `docs/`:

1. **Mandatory Release Approval Policy:**
   [`docs/RELEASE_APPROVAL_POLICY.md`](docs/RELEASE_APPROVAL_POLICY.md)
   *Permanent rule requiring explicit user consent before any GitHub OTA release is published. NEVER publish releases autonomously!*

2. **Dual-Repository Architecture & Git Separation:**
   [`docs/GIT_REPOSITORY_ARCHITECTURE.md`](docs/GIT_REPOSITORY_ARCHITECTURE.md)
   *TrailMesh separates private source code (`AshishBevinakatti/Mini-project`) from public release APKs (`AshishBevinakatti/TrailMesh-Releases`). Never push source code to the release repo!*

3. **OTA Update Architecture & Verification:**
   [`docs/OTA_UPDATE_ARCHITECTURE.md`](docs/OTA_UPDATE_ARCHITECTURE.md)
   *Explains the GitHub Releases unauthenticated OTA updater, DownloadManager fallback, SHA-256 verification, and signing certificate validation.*

4. **Release & Deployment Guide:**
   [`docs/RELEASE_AND_DEPLOYMENT_GUIDE.md`](docs/RELEASE_AND_DEPLOYMENT_GUIDE.md)
   *Step-by-step instructions for incrementing `versionCode`, building `trailmesh.apk`, generating checksums, and publishing GitHub releases.*

5. **AI Agent Project Context & Prohibited Actions:**
   [`docs/AI_AGENT_PROJECT_CONTEXT.md`](docs/AI_AGENT_PROJECT_CONTEXT.md)
   *Strict operational rules: prohibited actions, signing key preservation, and verification procedures.*

6. **Release History:**
   [`docs/RELEASE_HISTORY.md`](docs/RELEASE_HISTORY.md)
   *Tracks published release assets, SHA-256 digests, and version codes.*

---

## Mandatory Release Approval Policy

Whenever an AI coding agent completes an application update, feature implementation, bug fix, or other meaningful change:

1. **Finish implementation & verify:** Ensure all unit tests pass (`./gradlew :app:testDebugUnitTest`) and the app builds cleanly (`./gradlew :app:assembleDebug`).
2. **Inspect Git state:** Check `git status` to ensure a clean working tree with no accidental edits.
3. **Summarize work:** Provide a concise summary of the changes and state release readiness.
4. **Explicitly ask the user:**
   > **"The update is complete. Do you want me to publish a new TrailMesh release on GitHub, or keep these changes in development for now?"**
5. **Wait for explicit user approval:**
   - **If user approves (Option A):** Follow [`docs/RELEASE_AND_DEPLOYMENT_GUIDE.md`](docs/RELEASE_AND_DEPLOYMENT_GUIDE.md) to bump version, build, verify, checksum, tag, and publish the release and assets (`trailmesh.apk`, `trailmesh.apk.sha256`, `update.json`) to **BOTH** repositories:
     1. Private source repository: `AshishBevinakatti/Mini-project`
     2. Public distribution repository: `AshishBevinakatti/TrailMesh-Releases`
   - **If user declines or postpones (Option B):** Keep all changes in development in the private source repository (`AshishBevinakatti/Mini-project`). Do NOT publish, do NOT tag, and do NOT discard work.

### Strictly Prohibited Actions:
- **NO automatic release creation:** Never create a GitHub Release or tag without explicit user approval.
- **NO automatic APK uploading:** Never upload binaries to `TrailMesh-Releases` or `Mini-project` without explicit user approval.
- **NO automatic version bumps:** Do not increment `versionCode` or `versionName` in `app/build.gradle.kts` until release publication is explicitly approved.
- **NO source leakage:** Never push source code or commit keystores/secrets to `TrailMesh-Releases`.
- **NO single-repo releases:** Never release only to the public repository while skipping the private repository or vice versa; releases must be managed across **both** repositories.

For complete details, see [`docs/RELEASE_APPROVAL_POLICY.md`](docs/RELEASE_APPROVAL_POLICY.md).

---

### Critical Operational Rules for AI Agents:
- **Dual-Repository Release Management:** Every published release MUST be created in **BOTH** the private repository (`AshishBevinakatti/Mini-project`) and the public repository (`AshishBevinakatti/TrailMesh-Releases`), with all 3 release assets (`trailmesh.apk`, `trailmesh.apk.sha256`, `update.json`) attached to both.
- **Release Tooling:** Use `python3 scripts/release_manager.py publish --tag vX.Y.Z ...` to publish and verify across both repositories simultaneously.
- **Private Source Code:** Never make `AshishBevinakatti/Mini-project` public.
- **Public Distribution:** Only compiled APKs (`trailmesh.apk`), checksums, and `update.json` are published to `AshishBevinakatti/TrailMesh-Releases`.
- **Signing Key Continuity:** Always preserve the signing certificate identity. Never delete or alter signing keys without an explicit migration plan.
- **Verification:** Always execute `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` after making changes.
