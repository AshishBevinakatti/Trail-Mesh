# Known Issues and Design Checks

[[Home]] · [[Message and Packet Flow]] · [[Build, Testing and Verification]]

This page keeps review-critical caveats visible. These are source/documentation consistency checks identified from the inspected repository snapshot. Recheck them against the latest default branch before making a release claim.

## 1. Packet header size documentation mismatch

`PacketHeader` plus the serializer's fixed-width fields add up to 72 bytes. However, repository documentation/comments have used other values (including 32 and 71 bytes). Do not quote a packet-header size until `MeshPacket.kt`, `PacketSerializer.kt`, `PROTOCOL.md` and related tests have been reconciled.

Relevant source:
- [MeshPacket.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/protocol/MeshPacket.kt#L10)
- [PacketSerializer.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/ble/protocol/PacketSerializer.kt#L11)
- [PROTOCOL.md](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/PROTOCOL.md)

## 2. Packet type code mismatch

The protocol document describes explicit type codes, while the inspected serializer writes the `MessageType` enum ordinal. Ordinals can change if enum order changes. Prefer explicit stable wire-code mappings and test backward/forward compatibility.

## 3. SQLite implementation vs Room dependencies

The project declares Room-related dependencies and the entity source uses entity annotations, but the active `TrailMeshDatabase` class extends `SQLiteOpenHelper` and implements DAOs manually. Architecture documents should describe this actual implementation accurately unless the database layer is deliberately migrated to Room.

Relevant source: [TrailMeshDatabase.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/data/database/TrailMeshDatabase.kt#L37).

## 4. Relay queue persistence

`MessageForwarder` contains an in-memory relay queue. Messages in that queue may not survive process termination. The DBMS engine should document which outgoing message records are persisted and which intermediate relay buffers are transient. Consider durable relay-queue storage if restart survival is a requirement.

Relevant source: [MessageForwarder.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/forwarding/MessageForwarder.kt#L30).

## 5. Background BLE execution

The inspected manifest did not show a dedicated mesh foreground service. Verify screen-off/background operation on actual devices and on the Android versions targeted by the project. If the product requirement is continuous BLE operation in the background, decide whether a correctly declared foreground service and its notification/permissions are required.

Relevant source: [AndroidManifest.xml](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/AndroidManifest.xml).

## 6. Retry/backoff documentation

The inspected `StoreAndForwardEngine` uses periodic pending-message checks and an ACK waiting timeout. Compare the implementation against any document that claims exponential backoff; do not describe exponential backoff as implemented unless the current source contains that calculation.

Relevant source: [StoreAndForwardEngine.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/main/java/com/example/mini_project/mesh/forwarding/StoreAndForwardEngine.kt#L18).

## 7. Security and validation review

The source includes payload encryption and CRC checking. CRC is an error-detection checksum, not cryptographic authentication. Review encryption fallback behaviour, authentication of control packets, key storage and peer trust separately. See `security/` and the packet validation path in `MessageForwarder.kt`.

## 8. UI test coverage

The inspected tree includes a conversation-builder unit test and a minimal instrumentation context test. Do not imply that all Compose screens have end-to-end UI automation. Add UI tests for the critical flows (send message, incoming message, SOS trigger/cancel, permission denial and image transfer progress) if they are required for acceptance.

## 9. Review checklist

- [ ] Confirm the four engine names and owners match the approved engine register.
- [ ] Reconcile header size and wire type codes in code, protocol document and tests.
- [ ] Confirm DBMS implementation description matches SQLiteOpenHelper.
- [ ] Decide whether relay queue data must persist across process death.
- [ ] Physically test BLE in foreground and background.
- [ ] Run Gradle tests and retain actual test reports.
- [ ] Review encryption/authentication and control-packet security.
