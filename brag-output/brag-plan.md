# Brag Plan: TrailMesh

## What is this app?
TrailMesh is a fully offline, multi-hop decentralized Bluetooth Low Energy (BLE) mesh communication Android app built in Kotlin and Jetpack Compose for trekking parties and wilderness groups — enabling encrypted chat, live network topology, offline GPS maps, and preemptive SOS distress alerts with zero cellular towers, internet, or Wi-Fi.

## The angle
Adapt a Hollywood trailer / Apple-style product reveal for **TrailMesh**: start in pitch darkness with zero signal, show how standard messengers go silent the moment hikers spread beyond direct 10–30m BLE range, ignite a self-healing multi-hop relay (`A → B → C → D`), and reveal TrailMesh's real Android Material 3 UI, live mesh topology, encrypted store-and-forward chat, and emergency SOS flare.

## Hook (first 2–3 seconds)
Pure deep darkness (`#04080B`) with a pulsing electric-blue & emerald heartbeat node, subtle alpine ridge silhouette (`bg_home.jpg`), and high-contrast display typography:
- `0.5s`: **"NO TOWERS. NO WI-FI. NO SIGNAL."**
- `3.3s`: **"HOW DOES YOUR TEAM STAY CONNECTED?"**

## Key moments (the middle)
- **Scene 2 (Problem):** Scattered hikers drifting past direct 10–30m BLE range; standard messengers stall with `OUT OF RANGE` / `QUEUED`.
- **Scene 3 (Build-up):** Midnight-blue & emerald mesh grid awakens; nodes `A → B → C → D` link via glowing relay edges as the `TrailMeshLogoEmblem` wireframe draws in; **"INTRODUCING..."**
- **Scene 4 (Product Reveal):** Three authentic TrailMesh UI cards in sleek glass device frames using real app copy, palette, and backdrops:
  1. Home Dashboard (`Good Morning, Ash!`, `Active Trek`, `Bluetooth ON`, `3 in range`, 2x2 Quick Action Grid, `Duty Cycle: Optimized`, `AES-128 GCM`)
  2. Live Mesh Topology (`Trail Mesh Topology`, `You` blue node, `Hiker` green nodes, `Relay Link` amber lines, `Possible Route` dotted path, `Selected Hiker` card, BFS shortest-hop routing)
  3. Encrypted Chat & Emergency SOS (`ChatScreen` mint outgoing bubbles with `DELIVERED` / `QUEUED` status + `SosScreen` red concentric distress beacon over `bg_sos.jpg`)
- **Scene 5 (Emotional Payoff):** Warm alpine photography (`bg_splash.jpg`, `bg_route.jpg`) with grounded capability pills: `MULTI-HOP BLE RELAY`, `STORE-AND-FORWARD QUEUE`, `END-TO-END DELIVERY ACKS`, `PREEMPTIVE SOS ALERTS`.

## Outro / punchline
Cut to deep black. The `TrailMeshLogoEmblem` mountain peak + mesh base emblem illuminates with a refined electric-blue and nature-green glow:
- **"TRAILMESH"**
- **"OFFLINE TOGETHER. FOR EVERY TRAIL."** *(verbatim from `SplashScreen.kt`)*
- **"ANDROID • BLUETOOTH LOW ENERGY • ZERO INFRASTRUCTURE"**
- URL badge: **`github.com/AshishBevinakatti/TrailMesh-Releases`**

## User flow worth showing
1. **Entry (`HomeScreen`):** Trek group active (`Bluetooth ON`, `3 in range`, `AES-128 GCM`).
2. **Key Action (`TopologyScreen`):** Live BLE mesh discovers peers and computes multi-hop BFS shortest path (`A → B → C → D`) across `Relay Link` nodes.
3. **Result (`ChatScreen` & `SosScreen`):** Messages deliver end-to-end (`DELIVERED`) or buffer in Room (`QUEUED`), while emergency SOS preempts traffic immediately.

## Tone
- Preset: `cinematic`
- Creative direction: Premium Apple-meets-Netflix technology launch trailer (45s extended 6-scene arc, 16:9 1080p with Kokoro narration)
- Interpretation: Deep atmospheric dark ground with electric-blue and TrailMesh emerald accents, deliberate trailer pacing, bold safe-zone typography, and clean camera dollies/wipes without cartoon clutter.

## Format: landscape — 1920x1080 (30fps)
## Duration: 46 seconds (adapted to exact VO clip timings within the 40–50s target)

## Visual identity (from the project)
- Background: `#071A1F` (`BackgroundDark`) / `#0B2226` (`BackgroundPrimary`) / `#04080B` (cinematic deep black)
- Accent: `#39B878` (`NatureGreenLight`), `#2FA66A` (`NatureGreenPrimary`), `#C9F3C7` (`MintSoft`), `#38BDF8` / `#6B9BC1` (electric & `MountainBlueLight`), `#E58B45` (`SunriseAmber`), `#E63946` (`EmergencyRed`)
- Text: `#F5F7F4` (`TextPrimary`), `#FFFDF5` (`CreamWhite`), `#132225` (`TextDark` on light cards)
- Display font: `Inter`
- Body font: `Inter`
- Strongest visual element: `TrailMeshLogoEmblem` (mountain peaks + base mesh link), `TopologyScreen` live multi-hop graph, `HomeScreen` dashboard cards, `SosScreen` concentric beacon, and real photographs (`bg_splash.jpg`, `bg_home.jpg`, `bg_sos.jpg`, `bg_map.jpg`, `bg_route.jpg`).

## Share copy (draft)
No towers. No Wi-Fi. No signal. TrailMesh keeps trekking groups connected across mountains with offline multi-hop Bluetooth LE mesh networking, live topology, encrypted chat, and priority SOS.

## Voiceover script (Kokoro `am_michael`, speed `0.95`)
- **Scene 2 (`vo-scene2.wav`, ~7.0s):** "When the trail leaves coverage behind, standard messengers go silent."
- **Scene 3 (`vo-scene3.wav`, ~14.0s):** "Every phone becomes a relay. Every hiker, a node."
- **Scene 4 (`vo-scene4.wav`, ~21.0s):** "TrailMesh. Offline multi-hop Bluetooth mesh for trekking groups — live topology, encrypted chat, and priority SOS."
- **Scene 5 (`vo-scene5.wav`, ~32.6s):** "Because when the mountain tests your team, no one walks out of reach."

## Audio direction
- Role: Cinematic electronic trailer score + authoritative English male narration (`am_michael`)
- Music: `cinematic-trailer-score.mp3` (custom-synthesized D-minor 100 BPM cinematic trailer score: deep sub-bass drone, heartbeat pulse, rising string build-up, tech pulse groove, emotional swell, and clean reverberant finale)
- Music treatment: Soft fade-in (`0.0s–1.0s`) to `0.42`, ducks cleanly to `0.20` during each VO segment via `data-automation` volume lane, rises to `0.46` on Scene 5 emotional peak and Scene 6 logo slam, then `data-fade-out="2.0"` to black.
- Music cue guidance: Beat-aligned directly to the 46s storyboard (`0.45s`/`1.65s` heartbeat, `3.22s` hook bass impact, `13.5s` build-up, `15.2–20.2s` riser into `20.5s` reveal drop, `32.0s` payoff lift, `40.35s` final brand impact).
- Audio-reactive treatment: Subtle — 10Hz RMS envelope (`assets/music/envelope.js`) modulates the central electric-blue/emerald hero halo opacity and scale subtly.
- SFX posture: Trailer impacts, risers, and cinematic whooshes (`impact-bass-1.mp3`, `impact-bass-2.mp3`, `riser.mp3`, `whoosh-cinematic.mp3`, `whoosh-short.mp3`, `ping.mp3`, `click-soft.mp3`, `glitch_002.ogg`, `drop_001.ogg`).
- Restraint rule: Never fight the voiceover; keep SFX crisp and balanced beneath narration.

## Storyboard

### Scene 1 — The Hook — 6.5s (0.0s → 6.5s)
Deep black opening. Faint electric-blue & emerald pulse node expands from center; subtle dark mountain silhouette (`bg_home.jpg`). Text card 1: `"NO TOWERS. NO WI-FI. NO SIGNAL."` (0.5s, holds 2.3s). Text card 2: `"HOW DOES YOUR TEAM STAY CONNECTED?"` (3.3s, holds 3.0s).
Sequential/interaction: Sequential two-beat title reveal with pulsing node ring.
Audio intent: Electronic heartbeat (`bong_001.ogg`) + bass impact on second question (`impactSoft_medium_001.ogg`).
Transition mood: dramatic crossfade → Scene 2

### Scene 2 — The Problem — 7.0s (6.5s → 13.5s)
Dark charcoal grid. Four hiker nodes disperse along a ridge line beyond the 10–30m direct BLE circle; signal bars drop to 0 and a message card stalls (`QUEUED • OUT OF RANGE`). Minimal kinetic labels: `"10–30M DIRECT BLE RANGE"` and `"STANDARD APPS GO SILENT"`.
Sequential/interaction: Hiker nodes drift apart sequentially; link breaks into dashed red/gray; `QUEUED` badge lands.
Audio intent: VO line 1 (`vo-scene2.wav` at 7.0s); subtle signal drop accent (`glitch_002.ogg`, `drop_001.ogg`).
Transition mood: clean wipe → Scene 3

### Scene 3 — The Build-Up — 7.0s (13.5s → 20.5s)
Midnight-blue & emerald digital terrain. Nodes `A`, `B`, `C`, `D` ignite sequentially and connect via glowing amber/green/blue relay paths (`A → B → C → D`). Center wireframe of `TrailMeshLogoEmblem` draws in. Text: `"EVERY PHONE A RELAY"` (14.2s) → `"INTRODUCING..."` (18.2s).
Sequential/interaction: 4 nodes + 3 relay links ignite beat-by-beat; logo SVG stroke draws on.
Audio intent: VO line 2 (`vo-scene3.wav` at 14.0s); node link switches (`switch_002.ogg`); heavy swell impact at 20.2s (`impactSoft_heavy_003.ogg`).
Transition mood: dramatic zoom-in → Scene 4

### Scene 4 — The Product Reveal — 11.5s (20.5s → 32.0s)
Glass-framed Android UI showcase of real TrailMesh screens across 3 seamless beats:
- **Beat 4A (20.5s–24.2s):** `HomeScreen` (`Good Morning, Ash!`, Active Trek hero card, `Bluetooth ON`, `3 in range`, `Chat / Trek Map / Hikers / SOS Flare`, `Duty Cycle: Optimized`, `AES-128 GCM`).
- **Beat 4B (24.2s–28.2s):** `TopologyScreen` over `bg_map.jpg` (`Trail Mesh Topology`, `You` blue, `Hiker` green, `Relay Link` amber, `Selected Hiker` floating card, BFS shortest path `A → B → C → D`).
- **Beat 4C (28.2s–32.0s):** Dual showcase of `ChatScreen` (mint `#C9F3C7` bubbles, `DELIVERED` & `QUEUED`) + `SosScreen` (`Emergency SOS` beacon over `bg_sos.jpg`, `HIGH-PRIORITY DISTRESS FLARE`).
Sequential/interaction: Phone frames glide smoothly; topology nodes & route trace sequentially; chat bubble delivers; SOS beacon pulses.
Audio intent: `impactBell_heavy_000.ogg` at reveal (20.5s); VO line 3 (`vo-scene4.wav` at 21.0s); subtle `card-slide-1.ogg` and `click_003.ogg`.
Transition mood: cinematic crossfade → Scene 5

### Scene 5 — The Emotional Payoff — 8.0s (32.0s → 40.0s)
Real mountain photography (`bg_splash.jpg` and `bg_route.jpg`) with warm sunrise grading (`#F4B860` subtle amber rim) and slow cinematic Ken Burns zoom. Four concise grounded capability badges appear cleanly in the central safe area: `MULTI-HOP BLE RELAY`, `STORE-AND-FORWARD QUEUE`, `END-TO-END DELIVERY ACKS`, `PREEMPTIVE SOS ALERTS`.
Sequential/interaction: 4 capability pills stagger in and settle cleanly.
Audio intent: VO line 4 (`vo-scene5.wav` at 32.6s); music rises after VO finishes (37.2s).
Transition mood: clean hard cut to black → Scene 6

### Scene 6 — The Final Brand Moment — 6.0s (40.0s → 46.0s)
Pure deep black (`#04080B`). `TrailMeshLogoEmblem` emerges with refined electric-blue & emerald glow. Display text:
- `"TRAILMESH"`
- `"OFFLINE TOGETHER. FOR EVERY TRAIL."`
- `"DISCOVER WHAT KEEPS YOUR TEAM CONNECTED."`
- Bottom safe-zone badge: `github.com/AshishBevinakatti/TrailMesh-Releases`
Audio intent: `impactBell_heavy_003.ogg` at 40.38s (strong beat); music swells briefly then fades cleanly to black (`44.0s–46.0s`).

**Music mood for this video:** cinematic
**Audio summary:** Deep restrained electronic bed that opens under a rhythmic heartbeat, ducks cleanly beneath authoritative Kokoro narration across Scenes 2–5, hits on the Scene 4 product reveal and Scene 6 logo slam, and fades cleanly to black.
