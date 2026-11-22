# TrailMesh — Release History & OTA Changelog

This document tracks all Over-The-Air (OTA) releases published to the public release repository:
[https://github.com/AshishBevinakatti/TrailMesh-Releases](https://github.com/AshishBevinakatti/TrailMesh-Releases)

---

## Published Releases

### TrailMesh v1.9.0 (Current Latest Release)

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.9.0` |
| **Release Name** | `TrailMesh 1.9.0` |
| **Published Date** | 2026-11-22 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `17` |
| **Version Name** | `1.9.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.9.0 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.9.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.9.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.9.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.9.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `bff4432deb910715a08b0aacebd579b088e185a7ce68461d31fb9ae9fc69a93f` |
| **Signing Certificate SHA-256** | `8B:E6:26:0D:55:F7:BA:DF:AD:58:5A:1D:59:90:9B:D4:B3:93:21:65:1D:95:47:2F:CC:EF:05:1C:5A:4F:EA:FE` |
| **Signing Note** | New Windows debug key; users on v1.8.2 and earlier must uninstall and reinstall |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.9.0",
  "versionCode": 17,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- New App Theme settings: choose System Default, Light, or Dark (Forest)\n- New Security & Encryption panel: view encryption status, enable or disable end-to-end encryption, and manage or generate the General Trek key\n- Live battery level and power mode in Home and Settings instead of placeholder text\n- Real on-device storage usage in Settings instead of a hardcoded value\n- Battery-aware BLE scanning with adaptive scan and rest duty cycles for active, low-power, and Emergency SOS modes\n- Removed hardcoded placeholder data across the UI\n- Added defensive fallback when Android Keystore is unavailable\n- Added unit tests for theme and security settings\n- IMPORTANT: This build uses a new signing key. Uninstall the previous TrailMesh version before installing this update; in-place OTA installation is not possible from v1.8.2 and earlier\n- Preserved offline maps, trail checkpoints, BLE mesh routing, chats, images, Emergency SOS, and OTA updates",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "bff4432deb910715a08b0aacebd579b088e185a7ce68461d31fb9ae9fc69a93f"
}
```

> ⚠️ **Signing key migration:** v1.9.0 is the first release signed with the new
> Windows debug key. The original Linux debug keystore was lost when the Linux
> installation was removed. Existing v1.8.2 and earlier installations must be
> uninstalled before installing v1.9.0. Releases from v1.9.0 onward must keep using
> this new key.

---

### TrailMesh v1.8.2

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.8.2` |
| **Release Name** | `TrailMesh 1.8.2` |
| **Published Date** | 2026-11-06 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `16` |
| **Version Name** | `1.8.2` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.8.2 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.8.2 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.2/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.2/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.2/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `1018391b95623f6e212821c7093054f0c7989dafe9646572bc7e262f29d21688` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.8.2",
  "versionCode": 16,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Fixed a permanent startup crash loop when location sharing was enabled with an active trek\n- Resolved a MainViewModel initialization-order NullPointerException during cold start\n- Location sharing now resumes safely after the app finishes initializing\n- Preserved offline maps, trail checkpoints, BLE mesh routing, chats, images, Emergency SOS, and OTA updates",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "1018391b95623f6e212821c7093054f0c7989dafe9646572bc7e262f29d21688"
}
```

---

### TrailMesh v1.8.1

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.8.1` |
| **Release Name** | `TrailMesh 1.8.1` |
| **Published Date** | 2026-11-06 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `15` |
| **Version Name** | `1.8.1` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.8.1 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.8.1 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.1/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.1/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.1/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `7f388987f3579164aa6d4172d834660abf515c16107011490c23e7ac0963c453` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.8.1",
  "versionCode": 15,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Multi-Hop Routing Fixes: resolved message forwarding issues and MAC address handling across mesh nodes\n- Database Stability: enabled SQLite Write-Ahead Logging (WAL) to eliminate lock contention\n- Crash Loop Prevention: added automatic database corruption recovery and startup safety guards\n- Atomic Route Invalidation: replaced deadlocking cursor loop with atomic SQL update\n- Preserved offline maps, trail checkpoints, BLE mesh routing, images, chats, and Emergency SOS",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "7f388987f3579164aa6d4172d834660abf515c16107011490c23e7ac0963c453"
}
```

---

### TrailMesh v1.8.0

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.8.0` |
| **Release Name** | `TrailMesh 1.8.0` |
| **Published Date** | 2026-11-05 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `14` |
| **Version Name** | `1.8.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.8.0 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.8.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.8.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `7daac443d0116890dd941e6b1169862d4927b0d1a077a77cbfffcc13f559e9bb` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.8.0",
  "versionCode": 14,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Offline Maps for Karnataka: download topographic trail maps before heading off-grid\n- Offline Map View: pan, zoom, and browse cached maps without a network connection\n- Trail Checkpoints: create, broadcast, and sync named checkpoints with a GPS radius\n- Arrival & Return Alerts: sound, vibration, and notification when hikers reach a checkpoint or return to base\n- Checkpoint Roll Call: see who has checked in and who is still on the trail, with descent mode support\n- Smoother GPS: 1 Hz updates with accuracy filtering, stationary deadband, bearing, and speed\n- Map Markers: live hiker, checkpoint, and route overlays on the offline map\n- Preserved offline BLE mesh routing, multi-hop relay, trek chats, images, Emergency SOS, and OTA updates",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "7daac443d0116890dd941e6b1169862d4927b0d1a077a77cbfffcc13f559e9bb"
}
```

---

### TrailMesh v1.7.1

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.7.1` |
| **Release Name** | `TrailMesh 1.7.1` |
| **Published Date** | 2026-11-04 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `13` |
| **Version Name** | `1.7.1` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.7.1 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.7.1 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.7.1/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.7.1/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.7.1/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `b0c3f2dcfb8e1cf2557f73c086c5e6d6a9b2b04bec701439ff2cc17348748ee5` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.7.1",
  "versionCode": 13,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Per-Hop GPS Distances: Nearby Hikers now shows the hop count and total mesh-path distance for multi-hop hikers\n- Partial Route Awareness: Missing relay GPS is marked \"GPS off\" per leg instead of hiding the whole distance\n- Route to Friend: Every relay segment shows its own GPS distance, plus total path and straight-line distance\n- Radar Hop Labels: Multi-hop hikers are labelled with their hop count\n- Route Button Fix: Nearby Hikers and Topology now open the selected hiker's route\n- Preserved offline BLE mesh routing, multi-hop relay, trek chats, and Emergency SOS",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "b0c3f2dcfb8e1cf2557f73c086c5e6d6a9b2b04bec701439ff2cc17348748ee5"
}
```

---

### TrailMesh v1.7.0

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.7.0` |
| **Release Name** | `TrailMesh 1.7.0` |
| **Published Date** | 2026-11-04 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `12` |
| **Version Name** | `1.7.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.7.0 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.7.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.7.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.7.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.7.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `6ede946a205b2b190d66140e9e96340b628d3c6034835d15e10bd753c1dcca19` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.7.0",
  "versionCode": 12,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Chat Photo Viewer Zoom & Save (#3): Pinch to zoom from 1x to 4x, drag to pan, and double-tap to toggle zoom\n- Save Photos to Gallery (#3): New download button saves the original chat photo to Pictures/TrailMesh\n- Smart Viewer Controls: Tap to close at normal zoom; when zoomed, the photo stays open so you don't lose your place\n- Modern & Legacy Storage: No permission needed on Android 10+; Android 8-9 asks once and refreshes the gallery\n- Fresher GPS Peer Distances (#13): Location updates refresh every 12 seconds with 60-second freshness and 10-second broadcasts\n- Mixed GPS/Signal Radar: Metre rings appear when at least one hiker shares GPS; other hikers are clearly labelled as signal estimates\n- Preserved offline BLE mesh routing, multi-hop relay, trek chats, and Emergency SOS",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "6ede946a205b2b190d66140e9e96340b628d3c6034835d15e10bd753c1dcca19"
}
```

---

### TrailMesh v1.6.1

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.6.1` |
| **Release Name** | `TrailMesh 1.6.1` |
| **Published Date** | 2026-11-04 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `11` |
| **Version Name** | `1.6.1` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.6.1 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.6.1 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.6.1/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.6.1/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.6.1/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `7c287a2bf3bc5d585b138303729860c98684552a90ef745f729559f3af77f620` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.6.1",
  "versionCode": 11,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Fixed GPS Enable Button (#12): Resolved issue where the location settings prompt failed to open system location settings\n- Reactive Location Service Detection: Added live monitoring of GPS provider enabled/disabled state\n- Settings & Peer Screen Location UI: Seamless prompt to enable location services directly from Nearby Peers and Settings screens",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "7c287a2bf3bc5d585b138303729860c98684552a90ef745f729559f3af77f620"
}
```

---

### TrailMesh v1.6.0

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.6.0` |
| **Release Name** | `TrailMesh 1.6.0` |
| **Published Date** | 2026-11-04 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `10` |
| **Version Name** | `1.6.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Public Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.6.0 |
| **Private Release URL** | https://github.com/AshishBevinakatti/Mini-project/releases/tag/v1.6.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.6.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.6.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.6.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `86eb95eeb699a2ccb35dedcbc8afbe880882e36720399782ef4bb7565a9c31d5` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.6.0",
  "versionCode": 10,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Real-time GPS Peer Distance (#11): Replaced hardcoded distance values with live GPS-based distance calculations\n- Dynamic Distance Sorting: Nearby peers automatically sorted by physical proximity in real time\n- Mesh Location Protocol: Encrypted location presence sharing across multi-hop BLE mesh nodes\n- Accuracy Indicators & Permissions: GPS fix status, accuracy radius badges, and granular location permission handling",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "86eb95eeb699a2ccb35dedcbc8afbe880882e36720399782ef4bb7565a9c31d5"
}
```

---

### TrailMesh v1.5.0

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.5.0` |
| **Release Name** | `TrailMesh 1.5.0` |
| **Published Date** | 2026-11-02 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `9` |
| **Version Name** | `1.5.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.5.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.5.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.5.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.5.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `512ef6b81e1a7cda8a7793aab97147149048dcf43fb7ac6d3490cac2ee6fd7f3` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.5.0",
  "versionCode": 9,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Fixed Chat Delivery Status (#2): Live tracking for Queued, Sent, Relayed, Retrying, Delivered, and Failed states\n- Broadcast Checkmark Disambiguation: Group broadcasts show single-tick Sent instead of false Delivered double-tick\n- Instant 1-Second Emergency SOS (#4): Fast-path connectionless BLE beacon detection alerts nearby devices in < 300ms without GATT connection delays\n- Direct Parallel SOS Dispatch: Emergency packets bypass scheduler queues and broadcast simultaneously across all reachable nodes\n- Reactive Status Pipeline: Real-time UI updates via shared flow and atomic state flow mapping",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "512ef6b81e1a7cda8a7793aab97147149048dcf43fb7ac6d3490cac2ee6fd7f3"
}
```

---

### TrailMesh v1.4.1

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.4.1` |
| **Release Name** | `TrailMesh 1.4.1` |
| **Published Date** | 2026-10-31 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `8` |
| **Version Name** | `1.4.1` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.4.1 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.4.1/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.4.1/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.4.1/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `c4c194ca559ff6853eb66ea3abc47902110105fcb70e570a0586c5d127223fdf` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.4.1",
  "versionCode": 8,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Fixed Profile Screen Uptime Display: Accurately tracks TrailMesh app session uptime rather than device boot time\n- Real-time Uptime Updates: Profile screen displays live session duration refreshing automatically every minute\n- Preserved Core System: Reliable multi-hop BLE mesh networking, offline trek chats, QR companion invites, and 2-stage SOS escalation",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "c4c194ca559ff6853eb66ea3abc47902110105fcb70e570a0586c5d127223fdf"
}
```

---

### TrailMesh v1.4.0

| Attribute | Value |
|:----------|:------|
| **Release Tag** | `v1.4.0` |
| **Release Name** | `TrailMesh 1.4.0` |
| **Published Date** | 2026-10-31 |
| **Package ID** | `com.example.mini_project` |
| **Version Code** | `7` |
| **Version Name** | `1.4.0` |
| **Min SDK / Target SDK** | `26` / `37` |
| **Release URL** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/tag/v1.4.0 |
| **APK Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.4.0/trailmesh.apk |
| **Metadata Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.4.0/update.json |
| **Checksum Asset** | https://github.com/AshishBevinakatti/TrailMesh-Releases/releases/download/v1.4.0/trailmesh.apk.sha256 |
| **APK SHA-256 Digest** | `23a2f81c921ba8f6d50b1f22eb78f87c08819d07e94fd288e8e53f2c702dc1ca` |
| **Signing Certificate SHA-256** | `5C:94:E6:5A:73:2B:36:62:C4:C1:C7:16:5C:D3:13:08:31:AA:95:EE:FF:92:CE:B7:BB:C1:FF:E5:23:91:AC:BD` |

#### Published Metadata (`update.json`):
```json
{
  "versionName": "1.4.0",
  "versionCode": 7,
  "apkFileName": "trailmesh.apk",
  "releaseNotes": "- Offline QR Code Generation: Create scannable QR codes for trek invites without internet\n- CameraX QR Scanner: Fast offline camera scanner with reticle, laser, flashlight, and gallery fallback\n- 1-Tap Invite Sharing: Copy and share trek codes via Android share sheet\n- Faster 5-Minute OTA Updates: Reduced automatic update check frequency from 6 hours to 5 minutes\n- Active Background Polling: App periodically checks for new updates every 5 minutes while active\n- Preserved Core System: Reliable multi-hop BLE mesh networking, isolated trek chats, and 2-stage SOS escalation",
  "minimumSupportedVersionCode": 1,
  "forceUpdate": false,
  "apkSha256": "23a2f81c921ba8f6d50b1f22eb78f87c08819d07e94fd288e8e53f2c702dc1ca"
}
```

---

### TrailMesh v1.3.0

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

## Development Status

- **Latest published release:** `v1.9.0` (`versionCode: 17`).
- **Release Status:** Published to both the private source repository and the public distribution repository.
- **Signing:** v1.9.0 and later use the new Windows debug key. Do not change the key without a migration plan.

---

## Known Testing Limitations

> ⚠️ **Verification Notice:**
> - Automated unit test coverage for OTA updates (`UpdatePolicyTest`, `UpdateRepositoryTest`, `UpdateDownloaderTest`) runs during every build with 100% pass rate.
> - **End-to-end physical-device OTA installation has not yet been physically executed on hardware devices.**
> - Prior to production rollout, manual verification across Android 8.0 through Android 15 physical hardware is strongly recommended.
