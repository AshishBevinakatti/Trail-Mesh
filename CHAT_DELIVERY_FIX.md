# Chat Delivery Fix — Sent but Not Received

Date: 2026-10-02
Applies to: 1-hop direct text chat between two peers.

## Symptom

Both phones showed `Online • 1 hop` and double-tick (DELIVERED) on their own
messages, but neither phone ever displayed the other side's messages
(no incoming bubbles). See `ChatScreen.kt` status icons:
`QUEUED/SENDING` = hourglass, `FORWARDED` = "Relayed",
`DELIVERED` = double-tick.

## Root Causes

1. **Fake DELIVERED status** (`MessageForwarder.kt:104-108`).
   Direct send marked `DELIVERED` on GATT write success. GATT success only
   means the radio accepted bytes, not that the peer app received/saved them.
   Any app-level drop afterwards was invisible.
2. **ACKs always dropped as DUPLICATE** (`MessageForwarder.kt:50,175-181`).
   The sender pre-marked the data UUID via `duplicateFilter.markSeen()` at
   send time. Delivery ACKs reused the *same* UUID, so when the ACK arrived
   `markSeen()` returned false → `DUPLICATE`, before ACK handling ran.
   True end-to-end confirmation could never succeed.
3. **Unreliable server-notify path** (`BleManager.kt:137-149`).
   Client writes were preferred last. `notifyCharacteristicChanged()` returns
   SUCCESS even when the peer never enabled CCCD, causing silent loss with a
   fake DELIVERED on the sender.
4. **No retry for radio-accepted messages** (`TrailMeshDatabase.kt:359-372`).
   Retry query only covered `QUEUED/RETRYING`. Messages stuck in `SENDING`
   (GATT ok, no E2E ACK) or terminal `FAILED` were never retried.
5. **Fragile ID matching** (`ChatScreen.kt:86-103`, `PeerManager.kt`).
   BLE padding/case differences (`"TM-ABC"` vs `"tm-abc "`) could hide an
   incoming message that was actually saved.
6. **Advertise payload over 31 bytes** (`BleAdvertiser.kt`).
   Service UUID (16B) + manufacturer beacon (13B+name) in one
   `AdvertiseData` exceeds the BLE 31-byte limit on many chipsets, so beacons
   intermittently never went out. Split into advertise data (manufacturer)
   + scan response (service UUID).

## Fix

- `mesh/forwarding/MessageForwarder.kt`
  - Direct GATT success → `SENDING` (await E2E ACK), GATT failure →
    `RETRYING` (was `DELIVERED`/`FAILED`).
  - ACKs use a fresh UUID with payload `E2E_DELIVERED:<originalUuid>` /
    `HOP_ACK:<originalUuid>`; ACK parsing runs *before* the duplicate check;
    never downgrades `DELIVERED` → `FORWARDED`.
  - Relay sends `HOP_ACK` to the previous hop on successful forward.
  - Normalized `isForMe` (`trim().uppercase()` exact + prefix fallback) with
    explicit `CORRUPTED / DUPLICATE / NOT_FOR_ME` logging.
- `ble/BleManager.kt`
  - Prefer GATT client write (explicit confirmation + queue + reconnect);
    server notify only when `isNotificationReady()` (CCCD enabled), else
    client path. Added `isPeerReady()`.
- `ble/gatt/GattClientManager.kt`
  - Track `servicesReady`, `mtuByAddress`, `connectingAddresses/Gatts`;
    publish to `activeConnections` only on `STATE_CONNECTED`; MTU + packet
    size logging with long-write warning.
- `ble/gatt/GattServerManager.kt`
  - Track CCCD-enabled clients (`notifyReadyClients`); warn on notify
    without CCCD; added `isNotificationReady()`.
- `ble/advertiser/BleAdvertiser.kt`
  - Split advertise data (manufacturer) and scan response (service UUID) to
    stay within the 31-byte limit.
- `data/database/TrailMeshDatabase.kt`
  - `getPendingRetryMessages()` now also returns `SENDING/FORWARDED`.
- `mesh/forwarding/StoreAndForwardEngine.kt`
  - 30s `ACK_WAIT_TIMEOUT_MS` before resending `SENDING/FORWARDED`;
    direct-peer reachability check in addition to BFS; max 5 retries → `FAILED`.
- `ui/MainViewModel.kt`
  - Refresh message list on ACK arrival; warn-log on checksum failure.
- `ui/screens/chat/ChatScreen.kt`
  - Normalized (`trim().uppercase()`) conversation filter with prefix fallback.

## New Status Contract

| Status | Meaning | Icon |
|--------|---------|------|
| `SENDING` | Radio accepted, awaiting E2E ACK | hourglass |
| `FORWARDED` | Relay hop confirmed (multi-hop) | "Relayed" |
| `DELIVERED` | E2E ACK received, peer saved it | double-tick |
| `QUEUED/RETRYING` | No route / GATT failed, auto-retry (15s loop) | hourglass |
| `FAILED` | Retries exhausted (5) | "Failed" + resend |

## Verification

- `./gradlew testDebugUnitTest` — all 64 tests pass, 0 failures
  (incl. `MessageForwarderUnitTest`: local delivery, duplicate rejection,
  relay buffering, TTL expiry).
- `./gradlew assembleDebug assembleRelease` — both APKs build.
- Field test (2 phones, same trek, 2–3m, app foreground):
  Send → hourglass → peer shows incoming bubble → sender flips to
  double-tick. Debug with:
  `adb logcat | grep -E "FWD|GATT_CLI|GATT_SRV|STORE_FWD"`.

## Built Artifacts (gitignored, rebuild locally)

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

## Follow-up: Inconsistent Ticks + Tap-to-Resend (2026-10-02 evening)

Symptom (field test, 2 phones): messages arrived both ways, but only one
bubble ever flipped to double-tick — the rest stuck on hourglass for hours,
and some bubbles showed no icon at all.

Causes:

1. E2E ACK is a single best-effort shot whose result is ignored. The link
   flapped mid-test (header went `1 hop` → `Multi-hop`), so lost ACKs stayed
   lost. Worse, the sender's store-forward DATA retries were then dropped by
   the receiver as `DUPLICATE` *without re-ACKing* — permanently stuck.
2. `RETRYING` rendered no icon (`else -> {}` branch) — blank bubbles.
3. No manual recovery for long-stuck messages.

Fix:

- `MessageForwarder.processIncomingPacket`: on `DUPLICATE` of an already-saved
  unicast TEXT/SOS, re-send the E2E ACK (idempotent). This closes the loop:
  any sender retry after a lost ACK now flips the tick.
- `sendDeliveryAck`: on direct-path failure, falls back to the BFS next hop
  (when different), with result logging.
- `ChatScreen.ShowcaseMessageBubble`: `RETRYING` shows the hourglass;
  `FAILED` reads "tap to resend"; outgoing stuck bubbles are tappable.
- Manual resend path: `MessageDao.resetMessageForRetry()` +
  `MessageRepository.resetMessageForRetry()` (back to `QUEUED`, fresh
  retry budget, keeps position) + `MainViewModel.resendMessage()`.
- `SOS_DELIVERY_FIX.md`: SOS sender now sees pulse fan-out
  (`lastBroadcastReach`, "reached N hikers"), since broadcast has no ACKs
  by design.

## Follow-up: Multi-Hop ACKs, Terminal Status, and Retry Storms (2026-10-31)

Symptom: messages were sometimes sent quickly and sometimes late; messages
that visibly arrived on the other phone often stayed on hourglass/`Relayed`
instead of flipping to DELIVERED. The problem was worst after a link flap or
when the sender and destination were more than one hop apart.

Root causes:

1. **ACKs were consumed before the destination check**
   (`MessageForwarder.processIncomingPacket`). Every `ACK` returned early, so
   an End-to-End ACK addressed to the original sender was swallowed by the
   first relay. Multi-hop messages could be delivered and saved while the
   sender never saw a delivery confirmation.
2. **ACK return path ignored the actual reverse link.** The receiver resolved
   the sender only through `PeerManager`/BFS. If topology bookkeeping had not
   caught up, the ACK was dropped even though data had just arrived over a
   known GATT link.
3. **Status writes could move backwards.** A slow GATT/relay callback or retry
   pass could overwrite `DELIVERED` with `SENDING`, `FORWARDED`, `RETRYING`
   or `FAILED` minutes later.
4. **Retry exhaustion was unreachable.** `getPendingRetryMessages()` used
   `retryCount < MAX_RETRIES`, so the “mark FAILED” branch never saw an
   exhausted message; stuck rows stayed `RETRYING` forever.
5. **Retry timing was wrong and racy.** The ACK wait was measured from
   `createdAt`, causing a resend every tick once a message was old.
   `processPendingRetries()` could run concurrently from several callbacks,
   and a new GATT connection did not trigger a retry until the next 15s tick.
6. **Direct-send cooldown was sticky.** One transient direct-write failure
   blocked direct sends for 60s even after the peer was reachable again, and
   the cooldown was still applied when a live GATT link existed.
7. **Topology edges were not restored after a short beacon gap.** Peer
   discovery only fired for new peers or name changes, so a peer that went
   briefly stale kept a missing edge and later traffic was queued.
8. **CCCD enable failures were final.** If the notification descriptor write
   failed once (busy stack / just-connected peer), the link never received
   ACKs or incoming packets and silently stayed RX-only.

Fixes:

- `mesh/forwarding/MessageForwarder.kt`
  - `HOP_ACK` remains link-local; a `E2E_DELIVERED` ACK is consumed only when
    its destination is this node, otherwise it is relayed toward the sender
    with a decremented TTL.
  - ACK relay now prefers the concrete reverse link the data arrived on
    (bounded, 10-minute reverse-hop cache), then a known direct address, then
    the BFS next hop, trying each target in order.
  - `sendDeliveryAck()` takes the data packet's `senderAddress` and tries it
    first, independent of peer/topology state.
  - ACK status updates apply only to known outgoing messages; terminal status
    transitions are enforced in `updateStatus()`.
  - Direct sends bypass and clear stale cooldowns when a live GATT link
    exists; if there is no relay path, direct is retried as the last resort.
  - A stale retry/recovery callback can no longer re-send a `DELIVERED` or
    exhausted `FAILED` message.
- `domain/model/Enums.kt`
  - `MessageStatus.canTransitionTo()`: `DELIVERED` is terminal; `FAILED` is
    terminal except for a late E2E ACK that proves delivery.
- `data/database/TrailMeshDatabase.kt`
  - Retry query includes `retryCount == MAX_RETRIES` so exhaustion is
    observable.
  - `updateMessageStatus()` SQL guard blocks terminal-state regressions while
    still allowing `FAILED -> DELIVERED`.
- `mesh/forwarding/StoreAndForwardEngine.kt`
  - 5s scan interval, 20s ACK wait, single-flight retry pass, and a throttled
    `triggerImmediateCheck()` for connection/discovery/route events.
  - ACK wait starts when the engine first observes `SENDING/FORWARDED`, or
    from the engine's own last attempt; `createdAt` is no longer used.
  - Re-reads each row before acting, skips terminal messages, and marks
    exhausted messages `FAILED` through the forwarder so the UI refreshes.
- `mesh/peer/PeerManager.kt`
  - Re-fires `onPeerDiscovered` when a peer returns after the alive timeout or
    changes BLE address, restoring the topology edge and retrying queued
    traffic.
- `ui/MainViewModel.kt`
  - Restores `CONNECTED` from a live GATT link when a beacon returns.
  - Connection events trigger an immediate store-and-forward pass; peer
    rediscovery uses the same throttled trigger.
  - ACK UI refresh only for ACKs that actually changed local status.
- `mesh/recovery/RouteRecoveryEngine.kt`
  - Deduplicates queued/pending rows and never resends terminal messages.
- `ble/gatt/GattClientManager.kt`
  - Retries a failed CCCD/notification enable once after 4s and then falls
    back to RX-only readiness instead of leaving the link stuck.

## Verification (2026-10-31)

- `./gradlew :app:testDebugUnitTest` — 148 tests, 0 failures, including new
  `ChatDeliveryReliabilityTest` cases for ACK relay, reverse-path relay,
  terminal transitions, retry windows/exhaustion, and peer rediscovery.
- `./gradlew :app:assembleDebug` and `:app:assembleRelease` — both APKs build
  successfully.
- `./gradlew :app:lintDebug` — no blocking findings.
- Released as **1.2.2** (`versionCode 5`), signed with the same certificate as
  the previous release so in-place OTA updates remain valid.
- Field validation still recommended for multi-hop (A → B → C) with a link
  flap: expect `SENDING -> FORWARDED -> DELIVERED` and log lines prefixed
  `[FWD]`, `[GATT_CLI]`, `[STORE_FWD]`.
