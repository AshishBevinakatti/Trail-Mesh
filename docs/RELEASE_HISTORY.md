# TrailMesh — Release History & OTA Changelog

This document tracks all Over-The-Air (OTA) releases published to the public release repository:
[https://github.com/AshishBevinakatti/TrailMesh-Releases](https://github.com/AshishBevinakatti/TrailMesh-Releases)

---

## Published Releases

### TrailMesh v1.3.0 (Current Latest Release)

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.3.0` |
| **Release Name** | `TrailMesh 1.3.0` |
| **Published Date** | 2026-10-31 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `6` |
| **Version Name** | `1.3.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.3.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.3.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.3.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.3.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `2087cdb0ff9eb480880eae45bfb1b04bb4e085ab6b5fffcd188df64ab45f4574` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.3.0",
  "versionCode": 6,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Trek Management & Trek Dashboard with live member reachability\n- Cryptographically isolated trek chats with per-trek unread tracking\n- Real-time member monitoring & 60-second disconnection warning alerts\n- Intelligent 2-stage SOS escalation (Trek scope -> Cross-trek emergency broadcast)\n- 24-byte random cryptographic invite keys with Android Keystore integration\n- Persistent treks list & seamless active trek switching\n- 8 distinct notification channels with tap-to-navigate intents",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "2087cdb0ff9eb480880eae45bfb1b04bb4e085ab6b5fffcd188df64ab45f4574"
}
```

---

### TrailMesh v1.2.2

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.2.2` |
| **Release Name** | `TrailMesh 1.2.2` |
| **Published Date** | 2026-10-31T02:10:22Z |
| **Source Commit** | `6eb1f035e1cc9528bb9bacdef234ccf1732f16b6` |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `5` |
| **Version Name** | `1.2.2` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.2.2 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.2.2/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.2.2/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.2.2/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `cac5de103d92b0054b5c39ab32c31e401dbfa6e9b689dbc6f77723a98403b6b6` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.2.2",
  "versionCode": 5,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Fixed text messages staying on the hourglass/Relayed state after delivery\n- Fixed multi-hop delivery ACKs so they reach the original sender\n- Prevented delivered messages from reverting to an earlier status\n- Faster, more predictable retries with proper retry exhaustion\n- Improved BLE reconnection and notification channel recovery\n- Preserved BLE mesh networking and Emergency SOS functionality",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "cac5de103d92b0054b5c39ab32c31e401dbfa6e9b689dbc6f77723a98403b6b6"
}
```

---

### TrailMesh v1.2.1

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.2.1` |
| **Release Name** | `TrailMesh 1.2.1` |
| **Published Date** | 2026-10-30T22:55:39Z |
| **Source Commit** | `ecc019026531054dfb790c2ae034032fde560205` |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `4` |
| **Version Name** | `1.2.1` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.2.1 |
| **Key Changes** | Fall back to direct HTTPS stream when Android `DownloadManager` stalls on update downloads. |

---

### TrailMesh v1.2.0

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.2.0` |
| **Release Name** | `TrailMesh 1.2.0` |
| **Published Date** | 2026-10-30T21:57:22Z |
| **Source Commit** | `e494f27dab958a03218ae126eb956dfe7a1114fb` |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `3` |
| **Version Name** | `1.2.0` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.2.0 |
| **Key Changes** | Chats inbox, offline history, persisted read markers, reliable photo transfers, confirmed GATT writes. |

---

### TrailMesh v1.1.0 (Initial OTA Baseline)

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.1.0` |
| **Release Name** | `TrailMesh 1.1.0` |
| **Published Date** | 2026-10-30T20:34:16Z |
| **Source Commit** | `d9207610bee6d4a0adbb7d33c7f11db26e7c5117` |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `2` |
| **Version Name** | `1.1.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.1.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.1.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.1.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.1.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `6a5af87820b9dfa35ffc789396fe278c3317677bc30f9a649b4f22b890ab0e3d` |
| **Key Changes** | Initial implementation of GitHub Releases OTA update flow, DownloadManager integration, SHA-256 verification. |

---

## Development Status & Upcoming Release

- **Current HEAD Commit on `main`:** `ec1d4cf`
- **Features Implemented:**
  - Trek Management & Trek Dashboard
  - Cryptographically isolated trek chats
  - Real-time member presence & 60s disconnection alerts
  - Intelligent 2-stage SOS escalation & multi-hop acknowledgements
  - 24-byte random invite codes & Android Keystore integration
- **Release Status:** Not yet tagged or published as an APK release.
- **Next Target Version:** `v1.3.0` (Suggested `versionCode: 6`, `versionName: "1.3.0"`).

---

## Known Testing Limitations

> ⚠️ **Verification Notice:**
> - Automated unit test coverage for OTA updates (`UpdatePolicyTest`, `UpdateRepositoryTest`, `UpdateDownloaderTest`) runs during every build with 100% pass rate.
> - **End-to-end physical-device OTA installation has not yet been physically executed on hardware devices.**
> - Prior to production rollout, manual verification across Android 8.0 through Android 15 physical hardware is strongly recommended.
