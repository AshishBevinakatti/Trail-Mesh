# E1 — Operating System and Computer Networking

[[Home]] · [[System Architecture]] · [[E2 — Data Structures and Routing]]

## Approved engine summary

**Engine name:** Operating system and computer networking  
**Course areas:** Operating Systems + Computer Networks  
**Problem owned:** Concurrent BLE/message tasks, traffic priority and resource use.  
**Primary responsibility:** Schedules scan/receive/forward/store work; prioritizes SOS and media queues; manages queues, buffers, timeouts and retries.

## What to explain to faculty

E1 combines the smartphone's application execution model with the networking mechanisms used to exchange packets. The BLE components discover devices and provide a connection/transport path. The packet serializer converts structured packets into bytes. The scheduler decides which queued packet is sent next, while retry and battery components control work when links or resources are constrained.

This engine does not choose the mesh route itself. Route choice and next-hop decisions belong to E2.

## Source files to show

| Source file | Important symbol / lines | What the code does |
|---|---|---|
| `ble/BleManager.kt` | class L24; `startMeshServices` L108; `connectToPeer` L140; `sendPacket` L144; `broadcastPacket` L196 | Top-level BLE facade. Coordinates advertising, scanning, GATT client/server and outgoing packet operations. |
| `ble/advertiser/BleAdvertiser.kt` | class L17; `startAdvertising` L58; `stopAdvertising` L114 | Starts/stops BLE advertising with the TrailMesh beacon payload. |
| `ble/scanner/BleScanner.kt` | class L28; `processScanResult` L78; `startScanning` L99; `stopScanning` L183 | Scans for BLE advertisements and processes discovered scan results, including RSSI data. |
| `ble/gatt/GattClientManager.kt` | class L24; `connectToPeer` L277; `sendPacket` L329; queue flush L419; notification setup L445; disconnect L538 | Client-side connection, service readiness, writes, pending packet flushing and connection timeouts. |
| `ble/gatt/GattServerManager.kt` | class L26; `start` L188; `sendPacket` L246; `stop` L294 | Server-side GATT service, incoming write callbacks and outgoing notifications. |
| `ble/protocol/PacketSerializer.kt` | `serialize` L11; `deserialize` L42 | Converts a `MeshPacket` to bytes and parses received bytes back into a packet. |
| `ble/protocol/MeshPacket.kt` | `PacketHeader` L10; `MeshPacket` L33; checksum check L72; TTL decrement L78 | Defines packet header/payload and packet-level validation helpers. |
| `ble/advertiser/BeaconPayload.kt` | `BeaconPayload`, `toByteArray`, `fromByteArray` | Packs/unpacks beacon version, node ID, trek hash, SOS flag, battery and optional display name. |
| `transfer/scheduler/PriorityPacketScheduler.kt` | class L52; `enqueue` L96; `dequeue` L133; `start` L170; requeue L215 | Maintains priority queues and dispatches packets with retry callbacks. |
| `mesh/forwarding/StoreAndForwardEngine.kt` | class L18; `start` L44; `processPendingRetries` L72 | Periodically checks queued/pending messages and coordinates retry attempts. This file is physically under `mesh/` but is listed here for the E1 retry/scheduling responsibility. |
| `resource/battery/BatteryOptimizer.kt` | `PowerMode` L15; class L40; `updateBatteryLevel` L103; `setPowerMode` L120; `getCurrentDutyCycle` L127 | Adjusts scanning duty cycle and bulk-transfer allowance based on power mode/battery state. |

## Operating-system concepts visible in the code

- **Concurrency:** BLE callbacks, coroutine-based background work and StateFlow updates allow communication work and UI updates to proceed without blocking the main screen.
- **Scheduling:** `PriorityPacketScheduler` decides which packet is dequeued next; its queues distinguish HIGH, MEDIUM and LOW traffic.
- **Resource management:** `BatteryOptimizer` changes radio scan duty cycle and whether bulk image transfer is allowed.
- **Timeout and retry handling:** GATT manager tracks connection readiness/timeouts; `StoreAndForwardEngine` checks pending messages and retries.
- **State observation:** `StateFlow` exposes BLE scan/advertising status and scheduler state for other application components.

## BLE interaction summary

1. `BleAdvertiser` broadcasts a compact beacon.
2. `BleScanner` detects other TrailMesh advertisements.
3. The peer identity and RSSI are passed into E2's `PeerManager` (see E2 page).
4. A GATT client connects to a remote GATT server.
5. `PacketSerializer` serializes the packet before transport; the GATT client writes it and the server receives it.
6. Scheduler and retry logic manage when queued work is sent and what happens after failures/timeouts.

## Tests to open

| Test file | What it checks |
|---|---|
| [BleBeaconUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/BleBeaconUnitTest.kt#L11) | BLE UUID constants and beacon serialization/deserialization behaviour. |
| [PacketSerializerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/PacketSerializerUnitTest.kt#L17) | Packet round-trip, SOS priority/integrity, image chunk sequencing, corruption, invalid Magic and TTL decrement cases. |
| [PrioritySchedulerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/PrioritySchedulerUnitTest.kt#L17) | HIGH-priority selection, FIFO ordering, starvation avoidance, cancellation and worker dispatch. |
| [BatteryOptimizerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/BatteryOptimizerUnitTest.kt#L11) | Default power state, low-power transition, recovery, SOS override and battery clamping. |

## Suggested live code-review walkthrough

Open `BleManager.kt` → `BleScanner.kt` → `GattClientManager.kt` → `PacketSerializer.kt` → `PriorityPacketScheduler.kt` → `BatteryOptimizer.kt`. Explain what each piece does and show the related test file. Do not claim real-device range or background reliability from unit tests alone.
