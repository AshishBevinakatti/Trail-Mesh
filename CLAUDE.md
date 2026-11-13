# Claude Agent Instructions — TrailMesh

This project enforces centralized operational instructions and a mandatory release approval policy for all AI coding agents.

Please refer to the canonical root instructions:
- **Canonical Agent Guide:** [`AGENTS.md`](AGENTS.md)
- **Mandatory Release Approval Policy:** [`docs/RELEASE_APPROVAL_POLICY.md`](docs/RELEASE_APPROVAL_POLICY.md)
- **Repository Architecture:** [`docs/GIT_REPOSITORY_ARCHITECTURE.md`](docs/GIT_REPOSITORY_ARCHITECTURE.md)
- **OTA Update System:** [`docs/OTA_UPDATE_ARCHITECTURE.md`](docs/OTA_UPDATE_ARCHITECTURE.md)
- **Release & Deployment Workflow:** [`docs/RELEASE_AND_DEPLOYMENT_GUIDE.md`](docs/RELEASE_AND_DEPLOYMENT_GUIDE.md)

### Key Rules:
1. After completing any application update, feature, or bug fix, **NEVER publish an OTA release or bump release versions autonomously**. Always ask the user:
   > **"The update is complete. Do you want me to publish a new TrailMesh release on GitHub, or keep these changes in development for now?"**
2. **Dual-Repository Releases:** When approved by the user, releases and all 3 assets (`trailmesh.apk`, `trailmesh.apk.sha256`, `update.json`) MUST be published and managed in **BOTH** the private repo (`AshishBevinakatti/Mini-project`) AND the public repo (`AshishBevinakatti/TrailMesh-Releases`) using `python3 scripts/release_manager.py publish ...`.
