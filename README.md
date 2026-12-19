# TrailMesh — Offline Decentralized Mesh Communication for Trekking Groups

TrailMesh is a fully offline, multi-hop decentralized mesh networking system built on Android using Bluetooth Low Energy (BLE). It enables trekking parties and wilderness groups to communicate without cellular towers, Internet access, or Wi-Fi routers. Every participating Android device functions as an autonomous network node, dynamically relaying messages and packets across the group.

---

## 1. System Overview & Problem Statement

In mountainous, wilderness, or disaster environments:
* Cellular towers are absent or out of reach.
* Satellite equipment is heavy, expensive, and limited in battery.
* Wi-Fi infrastructure does not exist.
* Trek members naturally disperse along trails, moving in and out of direct line-of-sight BLE range (typically 10–30 meters outdoors).

**TrailMesh** solves this by establishing a peer-to-peer ad-hoc BLE mesh network:
* If Member **A** needs to reach Member **D**, and **D** is 80 meters ahead:
  `A` connects to `B`, `B` relays to `C`, and `C` delivers to `D` (`A → B → C → D`).
* If relay node `C` falls behind or steps out of range, TrailMesh detects the broken link, invalidates the route, and discovers an alternate path (e.g., `A → B → E → D`).
* If destination `D` is temporarily unreachable, messages are stored locally in a persistent queue (`QUEUED`) and automatically delivered once connectivity is re-established (**Store-and-Forward**).
* Critical **SOS** alerts preempt standard data traffic, transmitting immediately with highest priority.

---

## 2. Core Capabilities

1. **Autonomous Offline Peer Discovery**: BLE advertising and scanning using unique TrailMesh Service UUIDs and compact beacon payloads.
2. **Dynamic Mesh Formation & Adjacency Graph**: Nodes maintain live peer adjacency tables with link health derived from BLE RSSI.
3. **Multi-Hop Routing (BFS Shortest-Hop)**: Graph pathfinding with predecessor tracking to minimize relay latency.
4. **Route Recovery on Relay Loss**: Automatic edge eviction, route invalidation, and alternate route discovery without human intervention.
5. **Store-and-Forward Queue**: Transactional Room database persistence for offline buffering and backoff retries.
6. **Prioritized Packet Scheduler**: Strict three-tier priority scheduling:
   * **HIGH**: Emergency SOS beacons.
   * **MEDIUM**: Text chat messages & acknowledgements.
   * **LOW**: Compressed image chunks.
7. **Delivery Acknowledgements**: Explicit differentiation between Next-Hop (Hop ACK) and End-to-End Destination Delivery (`DELIVERED`). Group broadcast has no per-recipient acknowledgment: after radio dispatch it is shown as sent, with receipt unconfirmed.
8. **Chunked Image Transfer**: Lossy JPEG compression, packet chunking, checksum sequencing, selective retransmission, and SHA-256 integrity verification.
9. **Approximate Proximity**: RSSI-based distance estimation categorized into `NEAR`, `MEDIUM`, `FAR`, and `UNKNOWN`.
10. **Network Topology & Route Visualization**: Real-time visual representation of the mesh graph and exact hop-by-hop route to any friend.

---

## 3. Technology Stack

* **Language**: Kotlin 2.2.10
* **Platform**: Android SDK 37 (Min SDK 26 - Android 8.0 Oreo)
* **UI**: Jetpack Compose with Material 3 & Navigation Compose
* **Concurrency**: Kotlin Coroutines & Reactive StateFlow
* **BLE APIs**: Android `BluetoothLeScanner`, `BluetoothLeAdvertiser`, `BluetoothGattServer`, `BluetoothGatt`
* **Local Persistence**: Room SQLite Database
* **Build System**: Gradle 9.4.1 (Kotlin DSL)

---

## 4. Hardware & Platform Requirements

* Android 8.0 (API 26) or higher.
* Bluetooth Low Energy (BLE) peripheral and central support (present on virtually all modern smartphones).
* Android 12+ runtime permissions:
  * `BLUETOOTH_SCAN` (with `neverForLocation` flag where appropriate)
  * `BLUETOOTH_ADVERTISE`
  * `BLUETOOTH_CONNECT`
* Android 11 and lower:
  * `ACCESS_FINE_LOCATION` (required by Android OS for BLE scanning)

---

## 5. Quick Start & Build Instructions

### Prerequisites
* JDK 17 or JDK 21 configured.
* Android Studio Ladybug / Meerkat or Android Command Line Tools with SDK Platform 37.

### Building from Command Line
```bash
# Clone the repository
git clone <repo-url>
cd TrailMesh

# Run unit tests
./gradlew testDebugUnitTest

# Assemble debug APK
./gradlew assembleDebug
```
The compiled APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## 6. Project Architecture & Documentation Links

* [AGENTS.md](AGENTS.md) — Mandatory guidelines and context for AI coding agents and contributors.
* [docs/RELEASE_APPROVAL_POLICY.md](docs/RELEASE_APPROVAL_POLICY.md) — Mandatory release approval policy and gating rules.
* [docs/GIT_REPOSITORY_ARCHITECTURE.md](docs/GIT_REPOSITORY_ARCHITECTURE.md) — Private source code vs. public OTA distribution repository architecture.
* [docs/OTA_UPDATE_ARCHITECTURE.md](docs/OTA_UPDATE_ARCHITECTURE.md) — Detailed OTA update subsystem architecture and security.
* [docs/RELEASE_AND_DEPLOYMENT_GUIDE.md](docs/RELEASE_AND_DEPLOYMENT_GUIDE.md) — Canonical release publication and verification guide.
* [docs/AI_AGENT_PROJECT_CONTEXT.md](docs/AI_AGENT_PROJECT_CONTEXT.md) — AI agent operational rules, signing key preservation, and verification procedures.
* [docs/RELEASE_HISTORY.md](docs/RELEASE_HISTORY.md) — Release history, checksums, and changelog.
* [ARCHITECTURE.md](ARCHITECTURE.md) — Detailed layered architectural breakdown.
* [PROTOCOL.md](PROTOCOL.md) — Application-layer packet structure, binary layout, and state machine.
* [TESTING.md](TESTING.md) — Unit test suites, integration tests, and multi-phone physical test guides.
* [LIMITATIONS.md](LIMITATIONS.md) — Real-world BLE constraints, MTU limits, and platform realities.
* [OTA_UPDATES.md](OTA_UPDATES.md) — GitHub Releases OTA update architecture, publishing, signing, and testing.
* [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) — Step-by-step release and device-verification checklist.
