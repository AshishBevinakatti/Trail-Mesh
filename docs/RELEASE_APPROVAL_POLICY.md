# TrailMesh — Mandatory Release Approval Policy

> ⚠️ **MANDATORY POLICY FOR ALL AI AGENTS & DEVELOPERS:**
> This document defines the permanent, non-negotiable release approval workflow
> for the TrailMesh project. It applies to Antigravity, OpenCode, Gemini, Claude,
> and any other AI coding assistant or contributor operating on this codebase.

---

## 1. Purpose of the Policy

TrailMesh uses an Over-The-Air (OTA) update system that distributes compiled APKs
directly to user devices from the public GitHub repository `AshishBevinakatti/TrailMesh-Releases`.
Because any release published there is immediately discoverable and installable
by all TrailMesh clients via the unauthenticated GitHub API, **publishing an APK
carries production consequences**.

A feature implementation, bug fix, or refactor in the private source repository
(`AshishBevinakatti/Mini-project`) must **NEVER** automatically trigger a public
release. The project owner alone decides when a build should be published.

---

## 2. When an Agent Must Ask

Whenever an AI coding agent completes:
- A new application feature
- A bug fix or patch
- A database migration
- An OTA update modification
- A UI or theme overhaul
- Any meaningful code update that could be packaged into a release

The agent MUST:
1. **Finish the requested implementation:** All code changes, edits, and file operations are concluded.
2. **Execute tests and validation:** Run `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` to verify correctness.
3. **Inspect the Git working tree:** Review `git status` and `git diff` to ensure clean state and no unintended edits.
4. **Summarize changes made:** Provide a concise summary of the delivered work.
5. **State release readiness:** Clarify whether the changes compile cleanly and pass tests.
6. **Ask the exact approval question:**
   
   > **"The update is complete. Do you want me to publish a new TrailMesh release on GitHub, or keep these changes in development for now?"**

The agent must pause and wait for the user's explicit instructions.

---

## 3. Two Possible User Decisions

### Option A: User Approves the Release

If the user explicitly approves publishing (e.g., "Yes, publish the release", "Go ahead and release v1.3.0", "Deploy it"):

The agent must transition to `RELEASE_APPROVED` and execute the canonical release workflow specified in [`docs/RELEASE_AND_DEPLOYMENT_GUIDE.md`](RELEASE_AND_DEPLOYMENT_GUIDE.md):

1. **Inspect Published Baseline:** Query `https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest` to verify the current published release tag, `versionCode`, and `versionName`.
2. **Inspect Local Application Version:** Check `app/build.gradle.kts`.
3. **Determine Next Version:** Propose or confirm `versionCode` (strictly greater than latest published) and `versionName` (`MAJOR.MINOR.PATCH`).
4. **Confirm Signing Identity:** Ensure debug or production signing certificate matches the installed application fingerprint.
5. **Build APK:** Compile `trailmesh.apk` (`./gradlew :app:assembleRelease` or `./gradlew :app:assembleDebug`).
6. **Verify Package & Badging:** Run `aapt dump badging trailmesh.apk` and `apksigner verify --print-certs trailmesh.apk`.
7. **Compute Checksum:** Generate `sha256sum trailmesh.apk > trailmesh.apk.sha256`.
8. **Generate `update.json`:** Include `versionName`, `versionCode`, `apkFileName`, `releaseNotes`, `minimumSupportedVersionCode`, `forceUpdate`, and `apkSha256`.
9. **Commit & Tag in Private Repository:** Commit version bump and create annotated tag `vX.Y.Z` in `AshishBevinakatti/Mini-project`.
10. **Publish to BOTH Repositories:** Create GitHub Release `vX.Y.Z` and upload all 3 assets (`trailmesh.apk`, `update.json`, `trailmesh.apk.sha256`) to **BOTH**:
    - Private source repository: `AshishBevinakatti/Mini-project`
    - Public distribution repository: `AshishBevinakatti/TrailMesh-Releases`
    *(Use `python3 scripts/release_manager.py publish --tag vX.Y.Z ...` for automated multi-repo deployment).*
11. **Post-Publication Validation:** Verify release parity and asset presence across both repositories using `python3 scripts/release_manager.py verify --tag vX.Y.Z`, and verify unauthenticated HTTP GET requests against the public endpoint.
12. **Transition State:** Transition to `RELEASE_PUBLISHED` and report the release URLs on both repositories, APK download URLs, version details, and verification output.

### Option B: User Declines or Postpones the Release

If the user says "No", "Not now", "Keep in development", "Just commit locally", or expresses hesitation:

1. **Do NOT publish anything.**
2. **Do NOT upload any APK.**
3. **Do NOT create a public GitHub Release.**
4. **Do NOT increment `versionCode` or `versionName`** solely for release purposes.
5. **Do NOT create or push release tags.**
6. **Keep all implementation intact** in the private source repository (`AshishBevinakatti/Mini-project`).
7. **Preserve all completed work.**
8. **Provide current Git status:** Show the branch, commit ID, and whether commits are pushed to `origin/main`.
9. **Transition State:** Transition to `RELEASE_DECLINED`.
10. **Enable future release:** Inform the user that the changes remain safe in development and can be packaged into a release at any future time upon request.

> ⚠️ **CRITICAL:** Never interpret "no" or "keep in development" as permission to revert or discard completed changes. All completed code remains preserved.

---

## 4. Release Approval State Machine

All AI agents must track and explicitly report the state of changes:

```
[DEVELOPMENT_IN_PROGRESS]
          │
          ▼
[IMPLEMENTATION_COMPLETE]
          │
          ▼
  [TESTING_COMPLETE]
          │
          ▼
   [RELEASE_READY]
          │
          ▼
[AWAITING_USER_APPROVAL] ◄── Exact question asked: "The update is complete. Do you want me to publish..."
    │              │
    │ (Approved)   │ (Declined / Postponed)
    ▼              ▼
[RELEASE_APPROVED] [RELEASE_DECLINED]
    │
    ▼ (Release process executed)
[RELEASE_PUBLISHED]
```

| State | Definition | Agent Permitted Actions |
|:------|:-----------|:------------------------|
| `DEVELOPMENT_IN_PROGRESS` | Code edits, refactoring, or feature development ongoing | Edit files, compile, test |
| `IMPLEMENTATION_COMPLETE` | All planned code changes written | Lint, code review |
| `TESTING_COMPLETE` | Unit and integration test suites executed | Verify build outputs |
| `RELEASE_READY` | Working tree clean, build succeeds, no regressions | Prepare change summary |
| `AWAITING_USER_APPROVAL` | Prompt presented to user; awaiting explicit reply | **STOP.** Wait for user response |
| `RELEASE_APPROVED` | User explicitly consented to GitHub release publication | Execute release deployment steps |
| `RELEASE_PUBLISHED` | Release live on GitHub and verified unauthenticated | Report release URLs and digests |
| `RELEASE_DECLINED` | User chose to keep changes in development | Commit to private repo; leave intact |
| `RELEASE_BLOCKED` | Build failure, signature mismatch, or test error | Abort release; fix underlying issue |

**Rule:** An agent must **never** report `RELEASE_PUBLISHED` unless the GitHub Release and all three assets (`trailmesh.apk`, `update.json`, `trailmesh.apk.sha256`) have been verified live on the public repository.

---

## 5. Versioning Rules

1. **Monotonic `versionCode`:** Every published release MUST have a `versionCode` strictly greater than the latest release published on GitHub.
2. **Semantic `versionName`:** `versionName` should follow `MAJOR.MINOR.PATCH` format (e.g. `1.3.0`).
3. **No Premature Version Bumps:** Do not increment `versionCode` in `app/build.gradle.kts` until release publication is explicitly approved by the user. Multiple development features can accumulate under the same local version code until a release is scheduled.
4. **Never Reuse Version Codes:** Once `versionCode = 5` has been published (`v1.2.2`), the next published release MUST be at least `versionCode = 6`.
5. **Always Inspect Remote State First:** Always check `https://api.github.com/repos/AshishBevinakatti/TrailMesh-Releases/releases/latest` before proposing the next version numbers.

---

## 6. Repository Boundaries & Security

- **Private Repository (`AshishBevinakatti/Mini-project`):**
  - Contains complete source code, tests, and development history.
  - MUST remain PRIVATE.
  - Never upload APK binaries here.
- **Public Distribution Repository (`AshishBevinakatti/TrailMesh-Releases`):**
  - Contains ONLY compiled distribution assets (`trailmesh.apk`, `update.json`, `trailmesh.apk.sha256`) and release notes.
  - MUST remain PUBLIC.
  - NEVER commit or push Kotlin/Java sources, build scripts, or signing credentials here.
- **Signing Credentials:**
  - Keystore files (`.jks`, `.keystore`) and passwords MUST NEVER be committed to either repository.
  - The signing certificate fingerprint must remain continuous across updates to allow seamless in-place installation.

---

## 7. How to Handle Ambiguous User Responses

If the user gives an ambiguous response (e.g. "Looks good", "Thanks", "Okay", "What's next?"):

- **Do NOT assume approval.**
- Clarify the intent before proceeding with a release:
  > *"I have kept the changes in development on the private repository. Would you like me to proceed with publishing a new GitHub release (e.g., v1.3.0), or keep these changes in development?"*
- Default action in case of uncertainty is always **Option B (keep in development)**.

---

## 8. Summary of Prohibited Automatic Actions

AI agents must **NEVER** autonomously:
1. Publish a GitHub release to `TrailMesh-Releases`.
2. Upload an APK or checksum file to GitHub.
3. Bump `versionCode` or `versionName` without user release intent.
4. Create or push Git tags to remote.
5. Assume that completing an update means the user wants to publish it immediately.
