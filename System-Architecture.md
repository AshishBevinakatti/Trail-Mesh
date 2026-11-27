# System Architecture

[[Home]] · [[E1 — Operating System and Computer Networking]] · [[E2 — Data Structures and Routing]] · [[E3 — DBMS: Local Persistence and Data Integrity]] · [[E4 — Mobile Application and User Interface]]

## 1. Simple architecture

The application is easiest to understand as four approved engines connected through the Android application coordinator (`MainViewModel`).

```mermaid
flowchart TD
    USER["TrailMesh User"] --> UI["E4: Mobile UI<br/>Jetpack Compose"]
    UI <--> VM["MainViewModel<br/>Application coordinator"]
    VM <--> E1["E1: OS + Computer Networking<br/>BLE, GATT, scheduling, retries"]
    VM <--> E2["E2: Data Structures + Routing<br/>Peers, graph, BFS, forwarding"]
    VM <--> E3["E3: DBMS<br/>SQLite, DAOs, repositories"]
    E2 <--> E1
    E1 <--> PHONE["Nearby TrailMesh phones"]
    E2 <--> E3
    E4 <--> E3
```

## 2. What each part does

| Part | Explanation | Main code reference |
|---|---|---|
| User interface (E4) | Displays screens and captures actions such as sending a message or activating SOS. | [app/src/main/java/com/example/mini_project/MainActivity.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/MainActivity.kt#L31) |
| MainViewModel | Coordinates UI state, BLE, peer/routing components, repositories and user actions. | [app/src/main/java/com/example/mini_project/ui/MainViewModel.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ui/MainViewModel.kt#L110) |
| E1 radio and transport | Advertises/scans for peers, creates GATT links and transports serialized packets. | [app/src/main/java/com/example/mini_project/ble/BleManager.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/BleManager.kt#L24) |
| E2 mesh and routing | Maintains peer graph, discovers a route and forwards packets toward a destination. | [app/src/main/java/com/example/mini_project/mesh/forwarding/MessageForwarder.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/forwarding/MessageForwarder.kt#L30) |
| E3 persistence | Stores and retrieves app records using SQLite-backed DAO/repository code. | [app/src/main/java/com/example/mini_project/data/database/TrailMeshDatabase.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/data/database/TrailMeshDatabase.kt#L37) |
| Other cross-cutting support | SOS, images, encryption, location and battery policies use the core engines. | `sos/`, `transfer/`, `security/`, `location/`, `resource/` packages |

## 3. MainViewModel as integration point

The ViewModel creates the preferences and database/repositories, exposes StateFlow values for the UI, and holds references to the principal BLE and mesh components. See the declarations around lines 110–370 in [MainViewModel.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ui/MainViewModel.kt#L110).

Important component declarations include `PeerManager`, `TopologyGraph`, `DuplicatePacketFilter`, `BatteryOptimizer`, `ImageReassembler`, `PriorityPacketScheduler`, `BleManager`, `MessageForwarder`, `RouteRecoveryEngine`, `StoreAndForwardEngine` and `SosManager`.

## 4. Important boundary between E1 and E2

- E1 moves bytes over BLE and manages radio/transport work, queue priority and retry scheduling.
- E2 decides the network-level next hop: which peer should receive the packet, whether the packet is a duplicate, whether TTL has expired, and whether a route must be recalculated.
- Some source files live in a package whose name reflects implementation history rather than the course-engine allocation. For example, `StoreAndForwardEngine.kt` is under `mesh/forwarding/`, but its retry/queue responsibility is included in E1's course-engine scope for this documentation.

## 5. Data persistence boundary

E3 owns durable records. The UI and networking layers use repositories/DAO interfaces rather than embedding SQL queries in screen code. The database is implemented with `SQLiteOpenHelper`; see [[E3 — DBMS: Local Persistence and Data Integrity]].
