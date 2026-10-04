# Multi-Hop Relay + Encrypted Messages (A → B → C)

Date: 2026-10-03
Goal: A reaches C through B with no direct link, and relay B never sees
plaintext. Extends to longer chains (A → B → C → D …).

## Why A → C Failed in the Field Test

1. **Nobody shared neighbor lists.** Each graph held only directly
   beaconed edges (A knew `{A-B}`). `mergeExternalAdjacency()` existed but
   nothing called it; `PEER_INFO` carried only display names;
   `ROUTE_REQUEST/RESPONSE` were unused. So C was unroutable (QUEUED
   forever), and after 120s without beacons C was even purged from the
   roster — unaddressable.
2. **Stale direct edge trap.** A beacon heard from far away still created a
   "direct" edge (beacon range > GATT range), so A attempted a doomed
   direct GATT write to C instead of relaying via B, with no fallback.
3. **Plaintext payloads.** `CryptoManager` (AES-128-GCM) existed but the
   sender never encrypted — a relay would have seen message text.

The relay code itself (`processIncomingPacket` → TTL decrement → BFS next
hop) was already correct; it just never received anything to relay.

## Fix

- **P1 — Neighbor gossip** (`mesh/peer/TopologyGossip.kt`, new).
  `PEER_INFO` v2 JSON `{"v":2,"name":..,"neighbors":[..]}` advertises
  same-trek neighbors; receivers merge edges (`mergeExternalAdjacency`),
  note unknown far peers address-less (`noteGossipedPeer`, no false direct
  edge), and skip purging gossip-fresh entries (5 min). Broadcast every 30s
  + on peer change/trek join through the existing TTL-4 flood. Legacy
  plain-name payloads still parse via the old path. Unknown flooded senders
  are noted, never edged.
- **P1b — Link vs node loss** (`RouteRecoveryEngine.onDirectLinkLost`,
  new). Beacon/GATT loss of a gossiped peer drops only the local edge and
  reroutes pending traffic; `onNodeLost` (node gone) is unchanged. The
  ViewModel picks by `isGossipFresh()`.
- **P2 — Relay fallback** (`MessageForwarder`, `BfsRouter`). Direct GATT
  failure cools the edge 60s (`DIRECT_COOLDOWN_MS`) and immediately reroutes
  via `sendViaRelay()`; `BfsRouter.findShortestRoute(.., ignoreFirstHopTo)`
  skips the stale direct first hop (incl. the direct-edge fast path).
- **P3 — E2E protection.** TEXT/SOS payloads are AES-128-GCM encrypted with
  the trek passkey on send (`MessageForwarder.cryptoProvider`,
  `SosManager.payloadEncrypt`) and revealed only at the final destination
  (`revealOnDelivery`, `SosManager.payloadDecrypt`,
  `MainViewModel` TEXT/SOS branch). Relays forward opaque bytes and never
  decrypt. ACK/PEER_INFO/route packets stay plaintext (routing needs them).
  No-passkey treks behave exactly as before; wrong-passkey receivers keep
  raw bytes instead of crashing. Honest limit: members share the trek
  passkey, so per-pair secrecy (B *cannot* decrypt even maliciously) needs a
  future ECDH exchange — today B's app never displays, stores, or logs
  plaintext, only ciphertext bytes.
- **P4 — Roster UI.** Gossip-fresh far members appear as "Relayed" in the
  trek roster (tappable into chat); `RouteToFriend`/chat resolve through the
  gossiped graph with no code change.

## Verification

- `./gradlew testDebugUnitTest` — 78 tests, 0 failures, incl. new
  `TopologyGossipUnitTest` (codec, legacy fallback, gossip→routable,
  first-hop skip, gossip peer bookkeeping) and `MultiHopRelayUnitTest`
  (duplicate idempotence, encrypted delivery, wrong-passkey fallback,
  plaintext treks, link-loss reroute, SOS crypto roundtrip).
- `./gradlew assembleDebug assembleRelease` — both build.

## Field Protocol (A —20m— B —20m— C, same trek + same passkey)

1. Install this build on all three, join one trek with a passkey, keep apps
   foreground. Wait ~60s (2 gossip rounds).
2. On A: roster shows C as "Relayed"; Route-to-friend shows A → B → C.
3. A sends chat to C: A shows hourglass → B logs relay → C shows the text
   and raises its alarm/list entry; A's tick flips to ✓✓ on E2E ACK.
4. Privacy check: `adb logcat -s MessageForwarder` on B — payload bytes are
   ciphertext; B shows nothing in chat/notifications for A↔C traffic.
5. Kill B's Bluetooth mid-chat and resend: A cools the A-B edge and queues;
   re-enable → auto-delivery. Collect `adb logcat | grep -E "FWD|GOSSIP|RECOVERY"`
   if anything sticks.
