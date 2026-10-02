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

## Verification

- `./gradlew testDebugUnitTest` — all 64 tests pass, 0 failures
  (incl. `SosManagerUnitTest`: trigger, 20s repeat, cancel/resolve sync).
- `./gradlew assembleDebug assembleRelease` — both APKs build.
- Field test (2 phones, same trek, 2–3m, app foreground, no chat opened):
  Send SOS on A → red card + sound/vibration/notification on B.
  Debug with:
  `adb logcat | grep -E "BC|SOS|GATT_CLI|STORE_FWD"`.

## Built Artifacts (gitignored, rebuild locally)

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
