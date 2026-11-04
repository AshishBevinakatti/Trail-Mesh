# TrailMesh Release Checklist

Copy this checklist into the release issue/PR and tick every item.

## Version and identity

- [ ] `applicationId` is still `com.example.mini_project`.
- [ ] `versionCode` is higher than every previously published release.
- [ ] `versionName` is `MAJOR.MINOR.PATCH`.
- [ ] The release tag is `v` + `versionName` (for example `v1.1.0`).
- [ ] `update.json` `versionName` equals the tag without `v`.
- [ ] `update.json` `versionCode` equals the APK `versionCode`.

## Build and signing

- [ ] Release build uses the intended signing key.
- [ ] The signing key is the same key used by currently installed users.
- [ ] Keystore and passwords are outside Git and backed up.
- [ ] `./gradlew :app:testDebugUnitTest` passes.
- [ ] `./gradlew :app:assembleRelease` succeeds.
- [ ] `aapt dump badging` confirms package, versionCode, and versionName.
- [ ] `apksigner verify --print-certs` confirms the expected certificate.

## Release assets

- [ ] Final signed APK is renamed `trailmesh.apk`.
- [ ] `sha256sum trailmesh.apk > trailmesh.apk.sha256` was run after the final
      signing/build.
- [ ] `trailmesh.apk.sha256` contains the hash of the exact uploaded APK.
- [ ] `update.json` exists and includes:
  - [ ] `versionName`
  - [ ] `versionCode`
  - [ ] `apkFileName` (`trailmesh.apk`)
  - [ ] `releaseNotes`
  - [ ] `minimumSupportedVersionCode`
  - [ ] `forceUpdate`
  - [ ] optional `apkSha256` (must match the `.sha256` asset if present)
- [ ] The release has exactly these asset names:
  - [ ] `trailmesh.apk`
  - [ ] `update.json`
  - [ ] `trailmesh.apk.sha256`

## Publish

- [ ] Source commit and tag are pushed to the private `AshishBevinakatti/Mini-project`
      repository.
- [ ] The GitHub Release and all three assets (`trailmesh.apk`, `trailmesh.apk.sha256`, `update.json`)
      are published in the private `AshishBevinakatti/Mini-project` repository.
- [ ] The GitHub Release and all three assets (`trailmesh.apk`, `trailmesh.apk.sha256`, `update.json`)
      are published in the public `AshishBevinakatti/TrailMesh-Releases` repository.
- [ ] Dual-repository publication verified with `python3 scripts/release_manager.py verify --tag <tag>`.
- [ ] No source code, keystore, or signing secret was uploaded to
      `TrailMesh-Releases`.
- [ ] Release is published (not draft) on both repositories.
- [ ] Release is not marked pre-release on both repositories.
- [ ] Tag points at the commit used to build the APK.
- [ ] `curl -s .../releases/latest` returns the expected tag and three assets.
- [ ] Direct download of `update.json` and `trailmesh.apk.sha256` works.
- [ ] Downloading the APK and hashing it matches the published checksum.

## Device verification

Install the previous release, then test:

- [ ] Startup check shows the new version.
- [ ] Settings → App Updates manual check works.
- [ ] Download notification and progress appear.
- [ ] SHA-256/package/version/signature verification succeeds.
- [ ] Android installer opens; install completes.
- [ ] Returning to the app shows "Update Installed".
- [ ] "Later" postpones a normal update; it does not immediately re-prompt.
- [ ] Force update cannot be dismissed normally.
- [ ] Emergency SOS access works during a force update.
- [ ] SOS screen is usable while a forced-update dialog is pending.
- [ ] Missing install permission shows guidance and opens settings.
- [ ] Offline/manual check shows a retryable error.
- [ ] Missing checksum/asset release is rejected.
- [ ] Tampered APK/checksum is rejected.
- [ ] APK signed with a different key is rejected.
- [ ] Interrupted download can be retried or recovered after process death.

## Final safety

- [ ] No keystore, password, token, or signing secret was committed.
- [ ] No test release is left as the repository's `latest` release.
- [ ] Release notes do not contain secrets or personal data.
- [ ] The APK is the exact artifact whose checksum is published.
