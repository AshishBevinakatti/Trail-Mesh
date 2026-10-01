# TrailMesh — Technical Limitations & Real-World Constraints

This document honestly outlines the technical limitations of Bluetooth Low Energy (BLE) on Android and the engineering decisions made in TrailMesh.

---

## 1. BLE Physical & Android OS Constraints

### 1.1 Maximum Concurrent BLE Connections
* Android smartphones have a hardware/driver ceiling on the number of simultaneous active GATT connections (typically 4 to 7 concurrent peripheral links depending on chipset: Qualcomm, MediaTek, Exynos).
* **Mitigation in TrailMesh**: Short-lived transactional connections for packet dispatch and connection reuse where appropriate, supplemented by BLE advertising/scanning for broadcast beacons.

### 1.2 GATT MTU Constraints
* Default BLE MTU is 23 bytes (3 bytes GATT header + 20 bytes effective payload).
* Android allows MTU exchange up to 512 bytes via `requestMtu(517)`.
* **Mitigation in TrailMesh**: TrailMesh dynamically requests MTU 512 upon connection. If the remote peer or controller limits MTU to a smaller size (e.g., 185 or 23), TrailMesh adjusts chunk sizing dynamically to avoid fragmentation errors.

### 1.3 Android Background Scans & OS Throttling
* Android OS restricts background BLE scanning (e.g. limiting scans to a few seconds every few minutes if the screen is off or app is backgrounded to preserve battery).
* **Mitigation in TrailMesh**: A Foreground Service with an ongoing notification (`TrailMesh Active Trek Service`) maintains the necessary BLE wake locks and prevents Android from killing the scanner.

### 1.4 Signal Attenuation & Multipath
* BLE 2.4 GHz signal suffers severe attenuation through human bodies, dense wet foliage, rock faces, and precipitation.
* Indoor BLE range: ~10m. Open field outdoor BLE range: ~20–40m.
* **Proximity Limitation**: RSSI is non-linear and susceptible to noise. TrailMesh strictly classifies proximity as `NEAR` (RSSI > -65 dBm), `MEDIUM` (-65 to -85 dBm), `FAR` (< -85 dBm), and `UNKNOWN`. We never claim sub-meter accuracy or directional bearing.

---

## 2. Bandwidth & Image Transfer Realities
* BLE 4.2 / 5.0 raw throughput ranges from 10 kbps to 100 kbps in practice due to connection interval constraints (typically 15ms–45ms intervals).
* Sending a multi-megabyte photo over multi-hop BLE would overwhelm the mesh and cause severe packet drops.
* **TrailMesh Rule**: Images are aggressively downscaled and compressed to thumbnail / preview size (target < 30 KB), split into small chunks (~200–400 bytes), and scheduled at LOW priority so they never starve emergency SOS or text messages.
