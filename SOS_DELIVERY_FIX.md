# SOS Fix — Alert Never Reaching / Never Noticed

Date: 2026-10-02
Applies to: emergency SOS broadcast to nearby peers.

## Symptom

Pressing Send SOS showed the local SOS card on the sender, but the other
phone showed nothing — no SOS card, no notification, no sound.

## Root Causes

1. **Broadcast only went to GATT-connected peers**
   (`MainViewModel.broadcastPacket`). Beacon-discovered peers sit in
   `DISCONNECTED` until something opens GATT — and only `ChatScreen`
   auto-connects. Triggering SOS without ever opening chat meant
   `connectedPeers` was empty, so the pulse was enqueued nowhere, silently.
   Chat worked because chat connects first; SOS had no such step.
2. **No alarm on receive**. `SosManager.onEmergencyAlertReceived` was never
   assigned, so a delivered SOS was a silent DB row. Unless someone stared
   at the SOS/Notifications screen, it looked like nothing arrived.
3. Missing `VIBRATE` permission declaration for the alarm pattern.

## Fix

- `ui/MainViewModel.kt`
  - `broadcastPacket()` fans out to ALL known peers with a BT address
    (`getConnectedPeers() + getAllPeers()`, distinct) — same approach as
    `MessageForwarder`'s broadcast path. `gattClient.sendPacket()` connects
    on demand, so SOS now reaches seen-but-never-chatted peers. Warn-logs
    when zero addressable peers exist instead of dropping silently.
  - Wired `sosManager.onEmergencyAlertReceived` → `triggerSosAlarm()`:
    HIGH-importance `trailmesh_sos` notification channel + heads-up
    notification (tap opens the app) + SOS vibration pattern
    (... --- ...) + alarm ringtone (notification sound fallback).
    Everything guarded — alarm failure can never break packet flow.
    Skips the system notification gracefully when `POST_NOTIFICATIONS`
    isn't granted (vibrate + sound still fire).
- `AndroidManifest.xml` — declared `android.permission.VIBRATE` (normal,
  auto-granted) for the alarm pattern.

## Behavior Now

Send SOS → hourglass/local card on sender → pulse reaches every seen peer
(connected or not) → receiver shows red SOS card (SOS screen +
Notifications) + loud notification + SOS vibration + alarm tone → repeats
every 20s until cancelled → cancel broadcasts `[RESOLVED]`.

## Follow-up: Stoppable Alarm + Reply + No-Restart Tap

Symptom: endless ringtone with no stop/reply option; tapping the
notification restarted the app instead of resuming it.

Causes: ringtone played on a throwaway variable (no `stop()` anywhere);
notification had no actions and the SOS screen no reply button;
`MainActivity` was standard `launchMode` with flag-less tap intents, so
every tap created a fresh Activity + ViewModel (BLE re-init).

Fix:

- `ui/MainViewModel.kt` — ringtone held in `activeSosRingtone` with
  `stopSosAlarm()` (stops tone + 90s auto-stop timer + tracked
  notifications); notification carries `I'm coming` (sends TEXT reply to
  the SOS sender and opens that chat), `Mute alarm`, and View actions via
  `PendingIntent`s with routing extras; `handleSosNotificationAction()`
  serves taps for cold start and `onNewIntent`; second SOS restarts rather
  than stacks the tone; alarm stopped in `onCleared()`.
- `MainActivity.kt` — `singleTop` (manifest) + `onNewIntent`/`onCreate`
  routing through `handleSosIntent()`; `MainAppScreen` collects `sosNavEvent`
  to jump to SOS screen or the reply chat without losing state.
- `ui/screens/sos/SosScreen.kt` — stops the alarm on open; incoming SOS
  cards get `I'm coming` (replies + mutes) and `Mute` buttons.

## Verification

- `./gradlew testDebugUnitTest` — all 64 tests pass, 0 failures
  (incl. `SosManagerUnitTest`: trigger, 20s repeat, cancel/resolve sync).
- `./gradlew assembleDebug assembleRelease` — both APKs build.
- Field test (2 phones, same trek, 2–3m, app foreground, no chat opened):
  Send SOS on A → red card + sound/vibration/notification on B.
  Debug with:
  `adb logcat | grep -E "BC|SOS|GATT_CLI|STORE_FWD"`.

## Follow-up: Sender Reach Feedback (2026-10-02 evening)

Broadcast has no ACKs by design, so "SOS not delivered" was invisible to
the sender. `broadcastPacket()` now publishes each fan-out size to
`lastBroadcastReach`, and the SOS screen shows "pulse fanned out to N
hiker(s), repeats every 20s" (or "reached nobody — no hikers in range").
Same-ID repeat pulses are kept deliberately (dedup, no alarm spam).

## Built Artifacts (gitignored, rebuild locally)

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
