# TrailMesh — Application Layer Protocol (TM-ALP v1)

TrailMesh uses an explicit, compact application-layer packet protocol designed for transmission over BLE GATT characteristics and L2CAP channels.

---

## 1. Packet Types

| Type Code | Name | Description |
|-----------|------|-------------|
| `0x01` | **HELLO** | Initial handshake advertising node identity, display name, and active trek ID. |
| `0x02` | **PEER_INFO** | Exchange of direct neighbor lists for distributed topology discovery. |
| `0x03` | **ROUTE_REQUEST** | Broadcast probe to find a path to an unknown destination node. |
| `0x04` | **ROUTE_RESPONSE** | Unicast reply containing full path to destination. |
| `0x10` | **TEXT** | Standard text chat message. |
| `0x20` | **IMAGE_START** | Metadata for upcoming image transfer (file size, chunk count, SHA-256 digest). |
| `0x21` | **IMAGE_CHUNK** | Binary chunk payload with sequence index and chunk CRC. |
| `0x22` | **IMAGE_END** | Finalization signal and request for missing chunk bitmap. |
| `0x30` | **ACK** | Acknowledgement packet (supports both Hop-ACK and Destination End-to-End ACK). |
| `0x40` | **SOS** | Highest-priority emergency distress beacon. |
| `0x50` | **HEARTBEAT** | Periodic keepalive verifying active link liveness. |
| `0x51` | **GOODBYE** | Graceful disconnection notice enabling immediate topology cleanup. |

---

## 2. Packet Binary Header Structure

Every packet has a fixed 32-byte binary header followed by variable-length payload:

```
 0                   1                   2                   3
 0 1 2 3 4 5 6 7 8 9 0 1 2 3 4 5 6 7 8 9 0 1 2 3 4 5 6 7 8 9 0 1
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|  Magic (0x54) |  Magic (0x4D) | Version (0x01)| Packet Type   |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                           Message ID                          |
|                            (UUID)                             |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                           Source ID                           |
|                         (Node Hash)                           |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                        Destination ID                         |
|                         (Node Hash)                           |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                           Trek ID                             |
|                         (Trek Hash)                           |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|      TTL      |   Priority    |         Sequence Number       |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|         Total Chunks          |         Payload Length        |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                    CRC-32 / Integrity Digest                  |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                        Payload Data...                        |
|                                                               |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
```

### Field Definitions:
* **Magic Bytes**: `0x54`, `0x4D` ('T', 'M') identifying a valid TrailMesh packet.
* **Version**: Current protocol version (`0x01`).
* **Packet Type**: Enum matching table above.
* **Message ID**: 16-byte UUID uniquely identifying the high-level message or transfer.
* **Source / Destination / Trek ID**: Unique 8-byte identifiers or string-truncated hashes. Broadcast destination is indicated by `0xFFFFFFFFFFFFFFFF`.
* **TTL (Time to Live)**: Initialized to `8` or `16`. Decremented at each relay hop. Dropped when reaching `0`.
* **Priority**:
  * `0x03` = HIGH (SOS)
  * `0x02` = MEDIUM (TEXT, ACK)
  * `0x01` = LOW (IMAGE)
* **Sequence Number / Total Chunks**: Used for ordering multi-chunk image transfers.
* **Payload Length**: Length of the following data segment in bytes.
* **CRC-32**: Checksum covering the payload bytes to detect bit errors over the BLE link.

---

## 3. Acknowledgement State Machine

```
   [Sender]                                      [Relay]                                    [Destination]
      |                                             |                                             |
      |--------- Data Packet (TTL=4) -------------->|                                             |
      |<-------- Hop ACK (Status: FORWARDED) -------|                                             |
      |                                             |--------- Data Packet (TTL=3) -------------->|
      |                                             |<-------- Hop ACK ---------------------------|
      |                                             |                                             |
      |                                             |                                    [Deliver Message]
      |                                             |<-------- End-to-End Delivery ACK -----------|
      |<-------- End-to-End Delivery ACK -----------|                                             |
[Status: DELIVERED]
```

1. **Hop ACK**: Sent immediately by the next hop upon receiving a valid packet. Notifies the sender that the packet has safely crossed the first wireless hop.
2. **End-to-End Delivery ACK**: Generated solely by the final destination node once the payload has been unpacked, verified, and persisted. Routers forward this back to the originating sender along the reversed path.
