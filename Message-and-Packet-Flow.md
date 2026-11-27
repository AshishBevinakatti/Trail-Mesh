# Message and Packet Flow

[[Home]] · [[E1 — Operating System and Computer Networking]] · [[E2 — Data Structures and Routing]] · [[E3 — DBMS: Local Persistence and Data Integrity]]

## 1. End-to-end text message flow

```mermaid
sequenceDiagram
    actor UserA as Sender
    participant UIA as Sender UI (E4)
    participant VMA as MainViewModel
    participant DB as Local SQLite (E3)
    participant MeshA as Routing/Forwarding (E2)
    participant BLEA as BLE transport (E1)
    participant Relay as Intermediate phone
    participant BLEB as Receiver BLE
    participant MeshB as Receiver packet handler
    participant UIB as Receiver UI (E4)

    UserA->>UIA: Compose and send text
    UIA->>VMA: sendTextMessage(...)
    VMA->>DB: Save outgoing message
    VMA->>MeshA: send outgoing message
    MeshA->>BLEA: Send packet to next hop
    BLEA->>Relay: GATT write/notification path
    Relay->>Relay: Validate, deduplicate, check TTL and route
    Relay->>BLEA: Forward to next hop (if required)
    BLEA->>BLEB: Deliver packet to destination phone
    BLEB->>MeshB: Deserialize and process packet
    MeshB->>DB: Persist received message/ACK state
    DB-->>UIB: Repository/ViewModel state update
    UIB-->>UserA: Receiver sees message after delivery
```

The exact callbacks and acknowledgement handling depend on the packet type and route. The diagram is a conceptual end-to-end view of the source responsibilities, not a claim that every BLE callback occurs synchronously in this order.

## 2. Packet format implementation

Primary source files:

- [MeshPacket.kt — PacketHeader and MeshPacket](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/protocol/MeshPacket.kt#L10)
- [PacketSerializer.kt — serialize](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/protocol/PacketSerializer.kt#L11)
- [PacketSerializer.kt — deserialize](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/protocol/PacketSerializer.kt#L42)

The header fields declared in `PacketHeader` are:

| Field | Kotlin type / declared width | Role |
|---|---|---|
| Magic | Short (2 bytes) | Identifies the TrailMesh packet format. |
| Version | Byte (1 byte) | Protocol version. |
| Type | MessageType enum (serialized as one byte in current serializer) | Packet category. |
| Message ID | UUID (16 bytes) | Unique message/transfer identifier. |
| Source ID | Fixed 12-character field | Sender identity. |
| Destination ID | Fixed 12-character field | Receiver or broadcast destination. |
| Trek ID | Fixed 12-character field | Trek/group scope. |
| TTL | Byte (1 byte) | Limits the number of forwarding hops. |
| Priority | Byte (1 byte) | Scheduling priority. |
| Sequence number | Short (2 bytes) | Chunk sequence for multi-part content. |
| Total chunks | Short (2 bytes) | Total number of chunks. |
| Payload length | Short (2 bytes) | Payload byte length. |
| Checksum | Long (8 bytes in serialized representation) | CRC-32 value carried in a Long field. |

**Header-size check:** Summing the declared serialized widths gives 72 bytes. Source comments and project documentation have contained other header-size figures; see [[Known Issues and Design Checks]] before quoting a size in a presentation.

## 3. BLE beacon payload

`BeaconPayload.kt` serializes a compact beacon carrying:

- version (1 byte)
- truncated/padded node ID (6 bytes)
- trek ID hash (4 bytes)
- flags including SOS state (1 byte)
- battery level (1 byte)
- optional trailing display name (up to 10 UTF-8 bytes)

The fixed part is 13 bytes before the optional display-name bytes. The beacon is not the same structure as the full mesh packet header.

Source: [BeaconPayload.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/advertiser/BeaconPayload.kt#L1).

## 4. Forwarding decisions

`MessageForwarder.processIncomingPacket` handles incoming packets. At a high level it checks packet validity, handles ACKs, detects duplicates, checks TTL and destination, delivers locally when it is the destination, or forwards toward another node if required. `BfsRouter` provides shortest-hop route calculation; `RouteRecoveryEngine` responds to lost links/nodes.

Sources: [MessageForwarder.processIncomingPacket](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/forwarding/MessageForwarder.kt#L584) · [BfsRouter.findShortestRoute](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/routing/BfsRouter.kt#L9) · [RouteRecoveryEngine link-loss handling](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/recovery/RouteRecoveryEngine.kt#L34).

## 5. Priority and reliability

`PriorityPacketScheduler` maintains HIGH, MEDIUM and LOW work queues and dispatches packets according to priority/starvation rules. `StoreAndForwardEngine` checks queued/pending messages and invokes retry logic. `MessageForwarder` owns network forwarding and ACK processing.

Source: [PriorityPacketScheduler](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/transfer/scheduler/PriorityPacketScheduler.kt#L52) · [StoreAndForwardEngine](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/forwarding/StoreAndForwardEngine.kt#L18).
