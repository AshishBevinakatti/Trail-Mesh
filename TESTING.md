# TrailMesh — Testing Strategy & Verification Guide

This document defines the testing strategy, automated test suites, and live multi-phone validation procedures.

---

## 1. Automated Test Levels

### 1.1 Unit Tests (Local JVM)
Run with `./gradlew testDebugUnitTest`.
All 148 unit tests execute in a few seconds without emulator or device hardware:
* **`DomainModelUnitTest`** (4 tests): Entity constructors, direct route factory, status enums, proximity thresholds.
* **`BleBeaconUnitTest`** (6 tests): 13-byte compact binary beacon serialization, bitmask flags, SHA-256 trek ID hashing.
* **`PeerManagerUnitTest`** (4 tests): Live peer discovery registry, EWMA RSSI smoothing, heartbeat timeouts (30s active, 45s disconnect, 120s purge).
* **`PacketSerializerUnitTest`** (6 tests): 71-byte fixed header packing/unpacking, CRC-32 integrity validation, bit corruption rejection.
* **`DatabaseEntityUnitTest`** (5 tests): SQLite entity mapping, domain model conversions, foreign key representations.
* **`BfsRoutingUnitTest`** (5 tests): Graph adjacency list, single-hop direct path, multi-hop shortest BFS path, cycle detection, unreachable target handling.
* **`MessageForwarderUnitTest`** (5 tests): TTL decrement, loop drop, next-hop relaying, Hop-ACK generation (`FORWARDED`), End-to-End ACK (`DELIVERED`).
* **`ChatDeliveryReliabilityTest`** (12 tests): multi-hop ACK relay, reverse-path ACK routing, terminal status transitions, retry-window/exhaustion behavior, peer rediscovery after beacon gaps.
* **`RouteRecoveryUnitTest`** (3 tests): Edge eviction on dead relay node loss, database route invalidation, dynamic BFS rerouting of queued traffic.
* **`PrioritySchedulerUnitTest`** (5 tests): Strict priority queuing (HIGH > MEDIUM > LOW), FIFO ordering within tier, deficit round-robin starvation avoidance, cancellation filter.
* **`SosManagerUnitTest`** (3 tests): High-priority emergency broadcast triggering, 20-second repeat pulses, cancel/resolution sync, peer alert notifications.
* **`ImageChunkingUnitTest`** (5 tests): 320-byte binary chunking, sequential and out-of-order reassembly, missing chunk detection, SHA-256 tamper rejection.
* **`CryptoManagerUnitTest`** (6 tests): AES-128-GCM authenticated encryption/decryption roundtrip, wrong passkey rejection, ciphertext/IV tampering detection, trek authentication tokens.
* **`BatteryOptimizerUnitTest`** (5 tests): Power modes (`ACTIVE_HIKING`, `LOW_POWER`, `EMERGENCY_SOS`), automatic throttling at <20% battery, life-safety SOS override, battery clamping.

---

## 2. Multi-Device Live Physical Testing

Testing requires 2 to 5 physical Android phones:

| Stage | Devices | Description | Success Criteria |
|-------|---------|-------------|------------------|
| **Stage 1: P2P Direct** | Phone A, Phone B | Phone A creates trek "Himalaya 2026". Phone B joins. | Phone B discovers Phone A over BLE; both show in Nearby Peers. Direct text sent from A arrives at B. |
| **Stage 2: 3-Node Relay** | Phone A, Phone B, Phone C | Position: A (0m), B (20m), C (40m) where A cannot see C. | Phone A sends text to C. B receives packet, decrements TTL, forwards to C. C receives text and sends End-to-End ACK back to A. |
| **Stage 3: Route Recovery** | Phone A, Phone B, Phone C, Phone D, Phone E | Path: A → B → C → D. Alternate: B → E → D. | Turn off Bluetooth on C. Next text from A detects C failure, invalidates route, discovers E, routes via A → B → E → D. |
| **Stage 4: Store & Forward** | Phone A, Phone B | Turn off Bluetooth on B. | A sends message to B. Status marks `QUEUED`. Turn Bluetooth on B back on. A automatically transmits and B acknowledges. |
| **Stage 5: SOS Broadcast** | Phone A, B, C, D | Trigger SOS on Phone A. | High-priority SOS alert immediately displayed with audible/haptic alarm across all reachable nodes. |
| **Stage 6: Image Transfer** | Phone A, Phone B | Attach sample JPEG. | Progress bar increments chunk by chunk. Full image renders on receiver once SHA-256 matches. |

### Offline map cache (physical-device check)

1. Open Map → Offline Maps. Confirm that there is no bulk download action for the current Esri basemap; normal pan/zoom and strict offline mode are still available.
2. Bookmark a small current view in **Custom Map Area**, restart the app, and check that the bookmark can still be opened. **Forget** should remove only the bookmark, not tiles shared with other areas.
3. On a disposable debug installation with a known fully cached small area, confirm that **Recheck cache** reports cached tiles. Clear the app's *cache only*, restart, reopen the sheet and verify that full coverage is no longer reported although the saved bookmark remains. Repeat with a single missing tile or incomplete region, if you have a cache fixture.
4. Switch to strict offline mode before disabling internet and verify that cached areas render when present and uncovered tiles remain unavailable. A cached-coverage result is not a promise the cache will remain installed or render after every eviction.


### Pre-LoRa reliability checks

- **Group delivery:** On two or more test phones, send an ordinary group text with no peers, then bring one peer into range. Check that the text moves from queued to sent/unconfirmed, never confirmed Delivered. Repeat with a direct message: only an end-to-end acknowledgment should show Delivered. Use labeled drill traffic if checking SOS.
- **Database preservation:** Run `./gradlew :app:connectedDebugAndroidTest` on a spare device or emulator. `DatabasePreservationTest` uses separate disposable database files to check normal startup, preserved corruption fixtures, stopped downgrade, and a rolled-back migration. Do not use real trek history as a test fixture.
