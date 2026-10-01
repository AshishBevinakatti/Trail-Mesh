# TrailMesh — System Architecture

TrailMesh employs a modular, decoupled, and reactive layered architecture designed for battery-constrained, asynchronous, and intermittent wireless conditions.

---

## 1. High-Level Layer Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                    Jetpack Compose UI                       │
│  (Screens, NavGraph, ViewModels, Interactive Topology Graph) │
└──────────────────────────────▲──────────────────────────────┘
                               │ StateFlow / Events
┌──────────────────────────────▼──────────────────────────────┐
│                    Domain Layer (Engine)                    │
│  • Routing Engine (BFS, Path Reconstruction, Hop Invalidation)│
│  • Forwarding Engine (TTL, Loop Prevention, Next-Hop Select)│
│  • Peer & Topology Manager (Adjacency Graph, Link Health)   │
│  • Priority Packet Scheduler (SOS > TEXT > IMAGE)           │
│  • Transfer Engine (Image Chunker, Reassembler, SHA-256)    │
└──────────────────────────────▲──────────────────────────────┘
                               │
            ┌──────────────────┴──────────────────┐
            ▼                                     ▼
┌──────────────────────────────┐    ┌──────────────────────────────┐
│       Data Persistence       │    │        BLE Subsystem         │
│  • Room SQLite Database      │    │  • BleAdvertiser (Peripherals│
│  • Entities & DAOs           │    │  • BleScanner (Centrals)     │
│  • SharedPreferences         │    │  • GattServer & GattClient   │
│  • Store-and-Forward Buffer  │    │  • Packet Serializer/Parser  │
└──────────────────────────────┘    └──────────────────────────────┘
```

---

## 2. Component Breakdown

### 2.1 BLE Subsystem (`ble/`)
* **`BleAdvertiser`**: Operates the device as a BLE Peripheral. Broadcasts the 128-bit TrailMesh Service UUID (`0000TM01-0000-1000-8000-00805F9B34FB`), transmitting the truncated Local Node ID and active Trek ID in Manufacturer/Service data.
* **`BleScanner`**: Operates the device as a BLE Central. Scans with hardware-level service filters, filtering discovered beacons, calculating smoothed RSSI values, and triggering peer discovery events.
* **`GattServerManager`**: Hosts the TrailMesh GATT Service with two primary characteristics:
  * **RX Characteristic** (Write Without Response / Write Request): Receiving incoming packets from upstream peers.
  * **TX Characteristic** (Notify / Indicate): Emitting outgoing packets or acknowledgements to connected downstream peers.
* **`GattClientManager`**: Manages outgoing GATT connections, performs MTU negotiation (requesting up to 512 bytes for high-throughput chunking), writes packets, and subscribes to notifications.

### 2.2 Mesh & Routing Layer (`mesh/`)
* **`TopologyGraph`**: Represents the network as an in-memory dynamic directed graph using an adjacency list (`Map<NodeId, Set<NodeId>>`). Edges are populated by direct BLE link observations and exchange of route updates.
* **`BfsRouter`**: Executes Breadth-First Search (BFS) starting from the local node to compute the shortest-hop path to any destination node. Keeps predecessor maps to reconstruct the complete ordered sequence of nodes (`[Local, Hop1, Hop2, ..., Destination]`).
* **`RouteRecoveryEngine`**: Listens for connection drops or peer heartbeats timing out. When an edge drops:
  1. The edge is purged from `TopologyGraph`.
  2. All cached routes traversing that edge are invalidated.
  3. BFS is immediately re-executed for all pending outbound/relay packets.
  4. If an alternate path exists (e.g. via an alternate relay), packets are transparently rerouted.
  5. If no route currently exists, packets transition to `QUEUED` in the Store-and-Forward engine.
* **`MessageForwarder`**:
  * Evaluates incoming packets:
    * If `destination == localNode`: Validates and delivers packet locally.
    * If `destination != localNode`: Validates TTL > 1, decrements TTL, inspects seen packet cache, resolves next hop, and queues for outbound transmission.
  * Drops packets whose TTL reaches 0 or that have already been processed (loop prevention).

### 2.3 Store-and-Forward & Scheduling (`transfer/scheduler/`)
* **`PriorityPacketScheduler`**: Implements a multi-level priority queue with starvation prevention:
  * **HIGH (SOS)**: Transmitted before all others. Preempts current non-atomic tasks.
  * **MEDIUM (TEXT, ACK)**: Normal conversation messages and delivery confirmations.
  * **LOW (IMAGE_CHUNK)**: Background bulk transfers dispatched during idle windows.
* **Store-and-Forward**: Whenever the next hop or destination is unreachable, packets are preserved in Room database table `messages` with status `QUEUED`. A periodic retry worker attempts redelivery with exponential backoff once a peer connection event fires.

### 2.4 Security & Integrity (`security/`)
* **Checksum Verification**: Every packet carries a 32-bit CRC or SHA-256 slice over the payload.
* **Trek Isolation**: Packets with a mismatched `trekId` are immediately discarded at the BLE boundary to prevent cross-trek packet leaks.
* **Image Digest**: Complete image transfers are verified against an end-to-end SHA-256 digest before being rendered or marked complete.

### 2.5 Presentation Layer (`ui/`)
* Jetpack Compose single-activity architecture (`MainActivity`) driven by `NavHost`.
* ViewModels expose immutable `StateFlow` streams.
* Network visualization dynamically renders nodes and edges with visual indicators for link quality (RSSI) and active route highlighting.
