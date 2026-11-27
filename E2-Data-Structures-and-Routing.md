# E2 — Data Structures and Routing Engine

[[Home]] · [[System Architecture]] · [[E1 — Operating System and Computer Networking]] · [[E3 — DBMS: Local Persistence and Data Integrity]]

## Approved engine summary

**Engine name:** Data Structures & Routing Engine  
**Course areas:** Data Structures & Algorithms + Computer Networks  
**Problem owned:** Dynamic peer graph, path discovery and route recovery.  
**Primary responsibility:** Maintains topology and routing state; finds next hops, suppresses loops/duplicates and recalculates routes.

## What to explain to faculty

E2 represents discovered phones as peers and represents direct/learned connections as a graph. It shares neighbor information using topology gossip. When a message must reach a device that is not directly connected, BFS searches the graph for a path. `MessageForwarder` uses routing results, duplicate filtering and TTL rules to decide whether to deliver locally or relay the packet.

## Source files to show

| Source file | Important symbol / lines | What the code does |
|---|---|---|
| `mesh/peer/PeerManager.kt` | class L20; `onBeaconReceived` L61; connection state L137; gossip peer L151; prune stale peers L250 | Tracks discovered peers, beacon-derived fields, connection state, RSSI smoothing/updates and stale-peer cleanup. |
| `mesh/topology/TopologyGraph.kt` | class L5; add/remove node L10–14; add/remove edge L22–30; neighbors L35; direct-neighbor update L51; external adjacency merge L64 | Stores nodes and adjacency relationships and merges topology information learned from neighbors. |
| `mesh/peer/TopologyGossip.kt` | object L17; `build` L21; `parse` L33 | Encodes and parses neighbor/topology summaries exchanged between devices. |
| `mesh/routing/BfsRouter.kt` | `findShortestRoute` L9 | Uses breadth-first search to find a route by minimum hop count in an unweighted graph. |
| `mesh/forwarding/MessageForwarder.kt` | class L30; `sendOutgoingMessage` L255; direct path L375; relay path L430; ACK handling L472; `processIncomingPacket` L584 | Performs destination checks, packet validation, duplicate/TTL handling, local delivery, ACK processing and forwarding. |
| `mesh/forwarding/DuplicatePacketFilter.kt` | class L15; `isDuplicate` L25; `markSeen` L35 | Tracks previously seen message identifiers/keys to prevent repeated packet processing. |
| `mesh/recovery/RouteRecoveryEngine.kt` | class L13; direct link lost L34; node lost L70; node connected L115 | Updates graph/route state and tries recovery when a peer or route becomes unavailable. |

## Data structures and algorithms

### Peer registry

`PeerManager` maintains peer objects and publishes an observable peer list. It uses the beacon's node identity as the peer key and updates the peer when new beacon/connection information arrives. Stale peers are pruned according to last-seen timing rules in the implementation.

### Adjacency graph

`TopologyGraph` represents the mesh as an adjacency map: each node maps to its known neighbors. Direct-neighbor data and gossip-learned adjacency are merged to provide a broader view of the mesh.

### BFS route discovery

`BfsRouter.findShortestRoute` searches an unweighted graph using breadth-first search. BFS is suitable when the route objective is the minimum number of hops, not geographic distance or link quality. Its standard complexity is O(V + E), where V is the number of vertices and E is the number of edges.

### Duplicate suppression and TTL

`DuplicatePacketFilter` identifies a packet already processed. TTL is decremented before forwarding and prevents packets from circulating indefinitely. Image chunks need a more specific deduplication key than only the transfer/message UUID because multiple chunks belong to one transfer.

### Route recovery

When a direct link or node is lost, `RouteRecoveryEngine` updates topology/route state and checks whether another path can be used. Pending messages can remain queued while the route is unavailable.

## Tests to open

| Test file | What it checks |
|---|---|
| [PeerManagerUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/PeerManagerUnitTest.kt#L17) | Ignore self-beacons, peer discovery/RSSI smoothing, state updates, stale pruning and display-name updates. |
| [BfsRoutingUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/BfsRoutingUnitTest.kt#L15) | Direct, multi-hop, shortest-path, cycle, unreachable-node and route-recovery cases. |
| [TopologyGossipUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/TopologyGossipUnitTest.kt#L13) | Gossip encode/parse, far-peer route discovery, stale first-hop filtering and graph-edge updates. |
| [MessageForwarderUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/MessageForwarderUnitTest.kt#L23) | Local delivery, duplicates, relay forwarding, queued relay flush and TTL expiry. |
| [RouteRecoveryUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/RouteRecoveryUnitTest.kt#L23) | Automatic route recovery after a relay is lost and retry exhaustion. |
| [MultiHopRelayUnitTest.kt](https://github.com/AshishBevinakatti/Mini-project/blob/b1f9d7caed440c6bd39928cb190c8972e9554860/app/src/test/java/com/example/mini_project/MultiHopRelayUnitTest.kt#L27) | Multi-hop relay behaviour and encrypted payload handling across relays. |

## Suggested live code-review walkthrough

Open `PeerManager.kt` → `TopologyGraph.kt` → `TopologyGossip.kt` → `BfsRouter.kt` → `MessageForwarder.kt` → `RouteRecoveryEngine.kt`. Draw a small graph on paper (A–B–D and A–C–D), ask BFS for a route, then explain what happens if B disconnects.
