# Build, Testing and Verification

[[Home]] · [[E1 — Operating System and Computer Networking]] · [[E2 — Data Structures and Routing]] · [[E3 — DBMS: Local Persistence and Data Integrity]] · [[E4 — Mobile Application and User Interface]]

## 1. Build configuration

The Android project is built with Gradle Kotlin DSL. The application module configuration is in [app/build.gradle.kts](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/build.gradle.kts); version catalog entries are in [gradle/libs.versions.toml](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/gradle/libs.versions.toml).

## 2. Commands

Run these from the repository root on a machine with the Android/Java toolchain installed:

```bash
# Run local JVM unit tests
./gradlew testDebugUnitTest

# Build a debug APK
./gradlew assembleDebug

# Run Android instrumentation tests on a connected device/emulator
./gradlew connectedDebugAndroidTest
```

These are commands to run, not recorded results from this documentation task.

## 3. Representative tests by engine

| Engine | Test source | Main behaviour covered |
|---|---|---|
| E1 | [BleBeaconUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/BleBeaconUnitTest.kt#L11) | Beacon encoding/decoding and BLE constants. |
| E1 | [PacketSerializerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/PacketSerializerUnitTest.kt#L17) | Packet round-trip, SOS priority/integrity, image sequence, corruption, invalid Magic and TTL. |
| E1 | [PrioritySchedulerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/PrioritySchedulerUnitTest.kt#L17) | Priority dequeue, FIFO ordering, starvation avoidance, cancellation and dispatch. |
| E1 | [BatteryOptimizerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/BatteryOptimizerUnitTest.kt#L11) | Power-mode transitions and SOS override. |
| E2 | [BfsRoutingUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/BfsRoutingUnitTest.kt#L15) | BFS routes, cycles, unreachable nodes and route recovery cases. |
| E2 | [PeerManagerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/PeerManagerUnitTest.kt#L17) | Peer discovery, RSSI smoothing and stale peer pruning. |
| E2 | [TopologyGossipUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/TopologyGossipUnitTest.kt#L13) | Topology gossip parsing/merging and making far peers routable. |
| E2 | [MessageForwarderUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/MessageForwarderUnitTest.kt#L23) | Local delivery, duplicate suppression, relay queue and TTL. |
| E2 | [RouteRecoveryUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/RouteRecoveryUnitTest.kt#L23) | Link-loss route recovery and retry exhaustion. |
| E3 | [DatabaseEntityUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/DatabaseEntityUnitTest.kt#L19) | Entity/domain conversion and malformed-data fallback. |
| E4 | [ConversationBuilderUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/ConversationBuilderUnitTest.kt#L13) | Conversation grouping, sorting, unread markers and trek scope. |

## 4. What the test files prove (and do not prove)

A test source file shows that a test case has been authored. It does not, by itself, prove that the test passed on the current checkout. To demonstrate passing tests, run the Gradle command and retain the test report or console output. JVM unit tests also do not fully validate actual BLE radio behaviour between physical phones.

## 5. Physical device checks to demonstrate

- Two Android phones: BLE discovery, GATT connection and direct text delivery.
- Three phones: A → B → C multi-hop delivery.
- Five phones: disconnect a relay and verify whether an alternative route is selected.
- Disable connectivity: verify core message exchange is not using internet/mobile data.
- Background/lock screen: check scanning, connections and message handling under Android power/background restrictions.
- Image transfer: interrupt/reconnect and verify transfer status and checksum behaviour.
- SOS: activate on one device and verify alert reception and user notification on peers.

Record device model, Android version, permissions, test steps, expected result, actual result and evidence for every physical test.
