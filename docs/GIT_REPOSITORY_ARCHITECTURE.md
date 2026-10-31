# TrailMesh — Git Repository Architecture

> **For AI agents:** Read this document before touching any Git configuration,
> remote URL, tag, OTA endpoint, or release workflow. See also
> [`AI_AGENT_PROJECT_CONTEXT.md`](AI_AGENT_PROJECT_CONTEXT.md).

---

## 1. Why Two Repositories?

TrailMesh deliberately separates its **source code** from its **distribution
artefacts**. This mirrors how major mobile ecosystems work:

| Concern | Repository |
|:--------|:-----------|
| **Develop** — write Kotlin, edit resources, run tests | Private source repo |
| **Distribute** — ship APK to end users, check for updates | Public release repo |

Keeping them separate means:

- The source repository can stay **private** without affecting any user's
  ability to download updates.
- The OTA updater inside the app uses only the **unauthenticated** GitHub
  Releases API, which works without credentials — but only against a public
  repository.
- Contributors and AI agents never risk accidentally leaking source code,
  signing keys, or in-progress work to the public release channel.

---

## 2. Repository A — Private Source Code Repository

| Field | Value |
|:------|:------|
| **Name** | `Mini-project` |
| **Owner** | `AshishBevinakatti` |
| **URL** | https://github.com/AshishBevinakatti/Mini-project |
| **Visibility** | **PRIVATE** |
| **Git remote name** | `origin` |
| **Remote URL (SSH)** | `git@github.com:AshishBevinakatti/Mini-project.git` |

### What belongs here

- All Kotlin and Java source files (`app/src/`)
- Android resources, layouts, drawables (`app/src/main/res/`)
- Gradle build scripts (`build.gradle.kts`, `settings.gradle.kts`, `gradle/`)
- BLE mesh networking implementation
- Chat, SOS, image processing, navigation, trek management features
- OTA implementation (`app/src/main/java/.../updates/`)
- Unit and integration tests
- Documentation (`docs/`, `*.md` at root)
- CI configuration (GitHub Actions workflows, if added)
- Git tags for each release (`v1.1.0`, `v1.2.0`, `v1.2.1`, `v1.2.2`, …)

### What must NEVER be committed here

- Android keystore files (`.jks`, `.keystore`)
- Signing passwords or key aliases in plaintext
- Personal access tokens, API keys, or secrets of any kind
- The compiled or signed APK (use the release repository for that)

---

## 3. Repository B — Public OTA Distribution Repository

| Field | Value |
|:------|:------|
| **Name** | `TrailMesh-Releases` |
| **Owner** | `AshishBevinakatti` |
| **URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases |
| **Visibility** | **PUBLIC** |

### What belongs here

The repository itself may be empty or contain only a `README.md` explaining
its purpose. The actual distribution data lives in **GitHub Releases**:

Each release must contain exactly these three assets:

| Asset filename | Content |
|:---------------|:--------|
| `trailmesh.apk` | The signed, final Android APK |
| `update.json` | Release metadata (see §4 of [`OTA_UPDATE_ARCHITECTURE.md`](OTA_UPDATE_ARCHITECTURE.md)) |
| `trailmesh.apk.sha256` | Plain-text SHA-256 hex of the exact uploaded APK |

### What must NEVER appear here

- Android source code of any kind
- Kotlin, Java, or Gradle files
- Keystore files, passwords, or signing secrets
- Draft or pre-release tags intended as the `latest` release for production users

---

## 4. How the Two Repositories Relate

```
┌──────────────────────────────────────────────────────────────────────┐
│         AshishBevinakatti/Mini-project  (PRIVATE)                   │
│                                                                      │
│  Kotlin source  →  ./gradlew assembleRelease  →  app-release.apk    │
│                                                         │            │
│  git tag v1.x.x  (pushed to origin)                    │            │
└───────────────────────────────────────────────────────┬─────────────┘
                                                        │ Developer manually
                                                        │ uploads 3 assets
                                                        ▼
┌──────────────────────────────────────────────────────────────────────┐
│         AshishBevinakatti/TrailMesh-Releases  (PUBLIC)              │
│                                                                      │
│  GitHub Release  v1.x.x                                             │
│  ├── trailmesh.apk          (signed APK)                            │
│  ├── update.json            (metadata)                              │
│  └── trailmesh.apk.sha256   (checksum)                              │
│                                                         │            │
│  GitHub Releases API  (/releases/latest)                │            │
└─────────────────────────────────────────────────────────────────────┘
                                                          │ HTTPS (unauthenticated)
                                                          ▼
                                               TrailMesh app on device
                                               (UpdateRepository.kt)
```

The two repositories are **independent** Git repositories. There is no Git
submodule, subtree, or fork relationship between them.

---

## 5. Developer and Agent Workflow

### Daily development (private source repo)

```bash
# All feature work stays in the private repo
git checkout -b feature/my-change
# ... make changes ...
git commit -m "feat: ..."
git push origin feature/my-change
# open PR → merge to main
```

### Releasing a new version

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build and sign the APK.
3. Generate the SHA-256 checksum.
4. Create and push a git tag in **this** repository:
   ```bash
   git tag -a v1.x.x -m "TrailMesh 1.x.x"
   git push origin v1.x.x
   ```
5. Upload the three release assets to `AshishBevinakatti/TrailMesh-Releases`
   via a **new GitHub Release** tagged `v1.x.x`.

Full instructions: [`RELEASE_AND_DEPLOYMENT_GUIDE.md`](RELEASE_AND_DEPLOYMENT_GUIDE.md)

### AI agent rules

- **Never** push source code to `TrailMesh-Releases`.
- **Never** change the `origin` remote of this repository without explicit approval.
- **Never** make the private repository public.
- **Never** add keystore files or secrets to either repository.
- Before changing OTA configuration, read [`AI_AGENT_PROJECT_CONTEXT.md`](AI_AGENT_PROJECT_CONTEXT.md).

---

## 6. Current Tag → Commit Mapping (verified 2026-10-31)

| Tag | Commit (short) | Status |
|:----|:---------------|:-------|
| `v1.1.0` | `d920761` | Annotated tag; pushed to `origin` |
| `v1.2.0` | `e494f27` | Lightweight tag; pushed to `origin` |
| `v1.2.1` | `ecc0190` | Annotated tag; pushed to `origin` |
| `v1.2.2` | `6eb1f03` | Annotated tag; pushed to `origin` |

The `HEAD` commit (`ec1d4cf` — Trek Management / SOS Escalation) is on `main`
and is **not yet tagged** because no corresponding APK release has been
published for it.
