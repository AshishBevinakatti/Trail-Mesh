# E3 — DBMS: Local Persistence and Data Integrity

[[Home]] · [[System Architecture]] · [[E2 — Data Structures and Routing]] · [[E4 — Mobile Application and User Interface]]

## Approved engine summary

**Engine name:** DBMS Engine — Local Persistence & Data Integrity  
**Course area:** Database Management Systems  
**Problem owned:** Reliable local storage of messages, peers, routes and transfer state.  
**Primary responsibility:** Owns persistent records, consistency, message status and retrieval after app restart.

## What to explain to faculty

TrailMesh stores structured application data locally on each Android device. `TrailMeshDatabase` creates and upgrades SQLite tables. DAO interfaces define operations for each record type. Repository classes expose application-friendly operations and convert between domain objects and database entities. Preferences hold small user/device settings outside the main relational database.

## Important implementation clarification

The source class `TrailMeshDatabase` extends Android's `SQLiteOpenHelper` and creates SQL tables/DAO implementations directly. Although Room-related dependencies and entity-style annotations appear in the project, the inspected database class is a custom SQLiteOpenHelper implementation, not a Room-generated database. Describe the actual implementation as SQLiteOpenHelper-backed storage.

## Source files to show

| Source file | Important symbol / lines | What the code does |
|---|---|---|
| `data/database/TrailMeshDatabase.kt` | class L37; `onConfigure` L112; `onCreate` L126; `onUpgrade` L273; transaction helper L557; DAO implementations L573 onward | Opens/configures SQLite, creates/upgrades tables, manages transactions and implements data operations. |
| `data/database/entity/Entities.kt` | TrekEntity L20; PeerEntity L73; MessageEntity L119; RouteEntity L179; ImageTransferEntity L226; ImageChunkEntity L259; AcknowledgementEntity L277; SosIncidentEntity L296 | Defines structured records and mapping to domain models. Additional event/checkpoint entities follow later in the file. |
| `data/database/dao/Daos.kt` | TrekDao L14; PeerDao L21; MessageDao L32; RouteDao L53; ImageTransferDao L62; AcknowledgementDao L74; SosIncidentDao L79; MemberEventDao L91; CheckpointDao L101 | Declares the persistence operations used by repositories and managers. |
| `data/repository/Repositories.kt` | TrekRepository L39; PeerRepository L81; ImageTransferRepository L234; SosRepository L282; MemberEventRepository L307; CheckpointRepository L329 | Encapsulates persistence access and translates records for application use. `MessageRepository` is also defined in this file. |
| `data/preferences/UserPreferences.kt` | class L29; node ID L78; display name L105; active trek L123–139; trek passkey L161–201; encryption setting L238–242 | Stores small key/value preferences and exposes observable preference state. |
| `transfer/image/ImageStore.kt` | object L11; outgoing save L14; incoming save L17 | Saves image bytes to app-local files and checks/deletes stored files. |

## Main data records

| Record/entity | Important fields | Purpose |
|---|---|---|
| TrekEntity | trek ID, trek name, creator, created time, status, privacy/passkey metadata | Stores trek/group configuration. |
| PeerEntity | peer ID, display name, trek ID, connection state, last seen, RSSI, battery, Bluetooth address | Stores discovered/known devices. |
| MessageEntity | message ID, sender, destination, trek, type, payload, priority, TTL, created time, status, retry count, hop count, direction | Stores outgoing/incoming chat and control-message records. |
| RouteEntity | source, destination, path, hop count, creation/expiry time, validity | Stores route information and validity. |
| ImageTransferEntity / ImageChunkEntity | transfer ID, participants, total/received chunks, checksum, status, chunk payload and sequence | Tracks large transfer progress and individual received chunks. |
| AcknowledgementEntity | message ID, sender, receiver, end-to-end flag, status, timestamp | Stores delivery/forwarding acknowledgement records. |
| SOS incident/ack records | incident ID, trek, sender, message, status, location/timestamps, responder acknowledgements | Stores emergency alerts and responses. |
| Checkpoint and member-event records | checkpoint/trek/member IDs, timestamps and check-in/event fields | Supports trek checkpoint and membership event history. |

## Consistency and retrieval points

- The database configures foreign-key support and uses transactions for grouped changes.
- DAO methods cover insertion/updating, lookup, status changes and deletion.
- Repositories provide a boundary between application logic and raw database access.
- Messages have explicit statuses; repository logic should avoid moving a terminal delivered/failed message back into a non-terminal state.
- Image transfers can persist transfer metadata and received chunk records; the image file itself is stored through `ImageStore`.

## Tests to open

- [DatabaseEntityUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/DatabaseEntityUnitTest.kt#L19) — entity/domain mapping and fallback handling for malformed route data or enum values.
- [DomainModelUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/DomainModelUnitTest.kt#L1) — domain model checks.
- [MessageStatusUpdateTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/MessageStatusUpdateTest.kt#L1) — message status update behaviour.
- [ChatDeliveryReliabilityTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/ChatDeliveryReliabilityTest.kt#L1) — reliability-related message state/delivery scenarios.

## Suggested live code-review walkthrough

Open `TrailMeshDatabase.kt` around `onCreate` and the DAO declarations, then open `Entities.kt`, `Daos.kt` and `Repositories.kt`. Show one example end-to-end: a message entity is stored through a repository and read back for a conversation. Explain which fields are keys and how the DAO retrieves messages for a conversation.
