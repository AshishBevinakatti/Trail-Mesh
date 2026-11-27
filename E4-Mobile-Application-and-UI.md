# E4 — Mobile Application and User Interface Engine

[[Home]] · [[System Architecture]] · [[E3 — DBMS: Local Persistence and Data Integrity]]

## Approved engine summary

**Engine name:** Mobile Application & User Interface Engine  
**Course areas:** Web Technology / Mobile Application Development  
**Problem owned:** Clear user interaction and trustworthy display of peer, route and message state.  
**Primary responsibility:** Owns user flows, chat/SOS controls, notifications, route/status presentation and user-facing error handling.

## What to explain to faculty

E4 is the user-facing part of TrailMesh. The app is built with Jetpack Compose. Navigation Compose selects screens. Screens observe `MainViewModel` state using `collectAsState()`, and send user actions back to ViewModel functions. The ViewModel coordinates networking and persistence operations so the UI does not need to implement BLE or SQL itself.

## Source files to show

| Source file | Important symbol / lines | What the code does |
|---|---|---|
| `MainActivity.kt` | class L31; `onCreate` L36; `MainAppScreen` L117 | Android activity entry point and main Compose screen shell. |
| `ui/navigation/NavGraph.kt` | `AppNavGraph` L35 | Declares navigation graph and connects navigation destinations to screens. |
| `ui/navigation/Screen.kt` | sealed `Screen` class L21; routes L22–51 | Defines route names and screen destinations such as Home, Group, Hikers, Topology, Chats, Chat, Image Transfer, SOS, Settings and Diagnostics. |
| `ui/MainViewModel.kt` | class L110; state setup L130–363; initialization L370; send text L2258; send image L2309; start radio L1241; trigger SOS L1744 | Central UI-facing state and action coordinator. Exposes flows for peers/messages/routes/SOS/transfers and calls the relevant services. |
| `ui/screens/home/HomeScreen.kt` | `HomeScreen` L68 | Main dashboard: active trek, peers, scan/Bluetooth status, battery/power state and conversations. |
| `ui/screens/chat/ChatsScreen.kt` | `ChatsScreen` L72 | Conversation list, filters and unread counts. |
| `ui/screens/chat/ChatScreen.kt` | `ChatScreen` L93 | Individual conversation, messages and image selection/camera actions. |
| `ui/screens/peers/NearbyPeersScreen.kt` | `NearbyPeersScreen` L79 | Nearby hikers, RSSI/location/distance and peer route information. |
| `ui/screens/sos/SosScreen.kt` | `SosScreen` L64 | SOS controls and incident/acknowledgement presentation. |
| `ui/screens/topology/TopologyScreen.kt` | `TopologyScreen` L63 | Visualizes local node, peers and adjacency information. |
| `ui/screens/trek/TrekDashboardScreen.kt` | `TrekDashboardScreen` L77 | Trek group dashboard, members, events, invitations and trek conversations. |
| `ui/screens/route/RouteToFriendScreen.kt` | `RouteToFriendScreen` L61 | Displays route/distance/hop information to a selected peer. |
| `ui/screens/transfer/ImageTransferScreen.kt` | `ImageTransferScreen` L59 | Displays image transfer direction, progress, chunks and transport mode. |
| `ui/screens/diagnostics/DiagnosticsScreen.kt` | `DiagnosticsScreen` L28 | Shows node, peer, message, route, advertising/scanning and connection diagnostics. |

## UI state approach

The ViewModel exposes `StateFlow` for screen state such as peers, messages, routes, active trek, SOS incidents, transfers and BLE scan/advertising status. Compose screens collect these values and recomposition updates the displayed content when the state changes.

## Example user flows

### Send a text message

1. User opens Chats and selects a conversation.
2. `ChatScreen` collects the current messages and peer data.
3. User types a message and invokes the ViewModel send action.
4. The ViewModel creates/persists the message and asks the forwarding/transport components to transmit it.
5. Message status updates are reflected in the UI through the observable state.

### Trigger SOS

1. User opens the SOS screen and activates the alert.
2. UI invokes the SOS action on `MainViewModel`.
3. ViewModel/SOS manager creates and broadcasts the emergency packet through the network components.
4. Incoming incident/ack state is exposed back to Compose for presentation and notifications.

## Tests and verification

- [ConversationBuilderUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/ConversationBuilderUnitTest.kt#L13) — conversation grouping, sorting, broadcast separation, peer ID resolution, unread counts and trek-scoped conversations.
- [TrekInvitesUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/TrekInvitesUnitTest.kt#L1) — trek invitation behaviour.
- [ExampleInstrumentedTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/androidTest/java/com/example/mini_project/ExampleInstrumentedTest.kt#L17) — only a basic instrumentation context test was identified in the inspected tree; it is not a comprehensive UI automation suite.

## Suggested live code-review walkthrough

Open `MainActivity.kt` → `NavGraph.kt` → `Screen.kt` → `MainViewModel.kt` → `HomeScreen.kt` → `ChatScreen.kt` → `SosScreen.kt`. Explain how a screen observes state, sends an action to the ViewModel and receives updated state. Do not describe the UI screen itself as doing BLE or SQL work.
