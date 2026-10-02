# UI Light Theme + Layout Fixes (2026-10-02)

Reference: `TrailMesh_UI_Individual_References` board + per-screen photos in
`TrailMesh_HQ_Mobile_Backgrounds_1080x2400` (sources live outside the repo).

## Light reskin — Splash, Home, Chat, SOS

- Imported 3 backgrounds as `drawable-nodpi` (`bg_splash/home/sos.jpg`,
  ~300KB total): baked-in filename label strips cropped off, downscaled to
  720px wide. Chat stays plain cream per the reference (photo would hurt
  readability).
- New shared `ui/components/ScreenBackgrounds.kt` → `PhotoBackground()`
  (full-bleed crop + top/bottom readability scrims).
- Splash: real trekker photograph (`bg_splash.jpg`, 1440px, quality 95)
  replaces the vector `SplashMountainBackdrop` and the earlier AI backdrop.
- Home: real lone-peak photograph (`bg_home.jpg`, 1440px, quality 95)
  behind greeting (white text), white status/expedition/mesh cards; hero +
  action grid were already light.
- Chat: cream canvas, white header card, light-green outgoing / white
  incoming bubbles, white input bar.
- SOS: red sunset photo, floating back arrow, white headline, dark-glass
  location/details cards.
- `MainActivity` uses the light M3 scheme (`darkTheme = false`); bottom bar
  and status pills flipped to light. Remaining screens keep dark surfaces
  until their reskin phase — logic untouched everywhere.

## Layout fixes (field-test photos)

1. Chat input hidden behind keyboard: with edge-to-edge +
   `adjustResize`, the input `Row` needs `Modifier.imePadding()` to ride
   above the IME. Added in `ChatScreen.kt`.
2. SOS page couldn't scroll: the content `Column` was fixed height and the
   alert list was a nested `LazyColumn`. Page `Column` is now
   `verticalScroll()`-able and alerts render in a plain `Column`
   (`LazyColumn` cannot nest inside a scrolling column).

## Verification

- `./gradlew testDebugUnitTest` — 64 tests, 0 failures.
- `./gradlew assembleDebug assembleRelease` — both build; release APK has
  the reskin + fixes.
