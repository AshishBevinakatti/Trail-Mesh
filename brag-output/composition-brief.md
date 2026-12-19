# Hyperframes Composition Brief: TrailMesh

## Objective
Create a 46-second cinematic product-launch trailer for **TrailMesh** (1920x1080, 16:9, 30fps) with Kokoro voiceover narration, cinematic electronic music, and restrained SFX.

## Output
- Composition directory: `brag-output/composition/`
- Rendered video: `brag-output/brag.mp4`
- Format: landscape — 1920x1080 (30fps)
- Duration: 46 seconds (adjusted if needed to match generated VO WAV lengths)

## Source Material
- Project root: `/home/rohan_dev/Projects codebase/Mini-project`
- Primary files read: `README.md`, `UI_LIGHT_THEME.md`, `TrailMeshColors.kt`, `TrailMeshTypography.kt`, `TrailMeshLogo.kt`, `SplashScreen.kt`, `HomeScreen.kt`, `DashboardComponents.kt`, `TopologyScreen.kt`, `ChatScreen.kt`, `SosScreen.kt`
- Product name: TrailMesh
- Tagline / strongest claim: `"Offline Together. For Every Trail."`
- Key UI or visual moments to recreate:
  - `HomeScreen` light/emerald dashboard (`Good Morning, Ash!`, `Bluetooth ON`, `3 in range`, `Chat / Trek Map / Hikers / SOS Flare`, `Duty Cycle: Optimized`, `AES-128 GCM`)
  - `TopologyScreen` live multi-hop graph (`You` `#6B9BC1`, `Hiker` `#39B878`, `Relay Link` `#E58B45`, `Selected Hiker` card, `A → B → C → D` BFS path)
  - `ChatScreen` (`#C9F3C7` outgoing bubbles, `DELIVERED` / `QUEUED`) & `SosScreen` (`Emergency SOS` beacon over `bg_sos.jpg`)
  - Real project photos copied to `assets/images/`: `bg_splash.jpg`, `bg_home.jpg`, `bg_sos.jpg`, `bg_map.jpg`, `bg_route.jpg`, `ic_launcher.png`
- Copy that must appear verbatim:
  - `"TrailMesh"`
  - `"Offline Together. For Every Trail."`
  - `"Bluetooth ON"` / `"AES-128 GCM"` / `"Duty Cycle: Optimized"`
  - `"Emergency SOS"`

## Creative Direction
- Tone preset: `cinematic`
- Creative direction: Apple product reveal meets Netflix tech documentary — deep black, charcoal, crisp white, electric-blue (`#38BDF8`) + TrailMesh nature green (`#39B878` / `#C9F3C7`) accents, slow camera dollies, safe-zone centered typography for social cropping.
- Avoid:
  - Generic SaaS language or invented features
  - Cartoon graphics, watermarks, or noisy clutter
  - Unreadable interface text

## Visual Identity
- Background: `#04080B` / `#071A1F` (`BackgroundDark`) / `#0B2226` (`BackgroundPrimary`)
- Text: `#F5F7F4` (`TextPrimary`), `#FFFDF5` (`CreamWhite`), `#132225` (`TextDark` inside light cards)
- Accent: `#39B878` (`NatureGreenLight`), `#2FA66A` (`NatureGreenPrimary`), `#C9F3C7` (`MintSoft`), `#38BDF8` (electric blue), `#6B9BC1` (`MountainBlueLight`), `#E58B45` (`SunriseAmber`), `#E63946` (`EmergencyRed`)
- Display font: `Inter`
- Body font: `Inter`

## Audio
- Music: `assets/music/cinematic-trailer-score.mp3` (custom D-minor 100 BPM cinematic electronic trailer score)
- Voiceover: 4 Kokoro `am_michael` clips (`assets/vo/vo-scene2.wav`, `vo-scene3.wav`, `vo-scene4.wav`, `vo-scene5.wav`), music ducked to `0.20` during VO via `data-automation` volume lane.
- SFX: `assets/sfx/cinematic/impact-bass-1.mp3`, `impact-bass-2.mp3`, `riser.mp3`, `whoosh-cinematic.mp3`, `whoosh-short.mp3`, `ping.mp3`, `click-soft.mp3`, `assets/sfx/interface/drop_001.ogg`, `glitch_002.ogg`.
- Local vendor JS: `assets/vendor/gsap.min.js` (so `hyperframes check` and rendering run 100% offline with zero network requests).
