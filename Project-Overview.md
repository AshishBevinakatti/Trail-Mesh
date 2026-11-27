# Project Overview

[[Home]] · [[System Architecture]]

## 1. Project purpose

TrailMesh is an Android application intended to allow nearby trekkers' phones to exchange messages and emergency information using Bluetooth, without depending on a central internet service. If the destination is not directly reachable, other participating phones can act as relay nodes when the mesh has a usable route.

## 2. Main capabilities represented in the source tree

- BLE advertising and scanning to discover nearby TrailMesh devices.
- GATT client/server communication to exchange packet bytes.
- A custom beacon payload to announce node identity and a small amount of status information.
- A custom mesh packet header and serializer/parser.
- Peer tracking and a graph of known network connections.
- Topology gossip to share neighbor information.
- BFS route discovery and multi-hop forwarding.
- Duplicate-packet filtering, hop TTL handling, ACK processing and route recovery.
- Priority-based packet scheduling and store-and-forward retry handling.
- Text chat, SOS messaging and image transfer workflows.
- Local SQLite storage for treks, peers, messages, routes, transfers, acknowledgements and related records.
- Jetpack Compose screens, navigation and reactive application state.

These are source-code capabilities. Real-world range, reliability and background-running behaviour still require physical-device validation.

## 3. Technology snapshot

| Area | Technology / implementation |
|---|---|
| Platform | Android application |
| Language | Kotlin |
| UI | Jetpack Compose and Navigation Compose |
| Concurrency / UI state | Kotlin coroutines, StateFlow and SharedFlow |
| Nearby radio | Android Bluetooth LE APIs and GATT |
| Direct image transport | A Bluetooth Classic transport module is also present |
| Local persistence | Custom SQLiteOpenHelper-based database and repositories |
| Tests | JVM unit tests plus a minimal Android instrumentation test |

## 4. Four-engine view

- **E1 — OS + Computer Networking:** runs and schedules radio/message work; handles BLE transport and traffic/resource constraints.
- **E2 — Data Structures + Routing:** represents peers and links, calculates paths and decides how packets move through the mesh.
- **E3 — DBMS:** saves and retrieves application records and transfer state.
- **E4 — Mobile UI:** presents the application and converts user actions into ViewModel operations.

`MainViewModel` is the application's central coordinator. It constructs or references the main BLE, mesh, scheduler, persistence and feature components. It is an integration point, not a fifth approved engine.

## 5. Primary source locations

- App entry and screen shell: [app/src/main/java/com/example/mini_project/MainActivity.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/MainActivity.kt#L31)
- Central coordinator: [app/src/main/java/com/example/mini_project/ui/MainViewModel.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ui/MainViewModel.kt#L110)
- BLE subsystem: [ble/ directory](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/)
- Mesh subsystem: [mesh/ directory](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/)
- Persistence subsystem: [data/ directory](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/data/)
- UI screens: [ui/screens/ directory](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ui/screens/)
