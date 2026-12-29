# Changelog

## v0.6.0 — 2026-12-29

### Added
- **Live Offline Banner**: detects loss of connectivity and prompts with **Downloads** and **Local Music** shortcuts (auto-hides when back online).
- **Now Playing Album & Multi-Artist links**: tap the song title to open its album; tap the artist name to open the artist page or choose from an Apple Music–style multi-artist sheet.
- **Home-screen Widget** (`WaveTuneWidgetProvider`): Spotify / Apple Music–style dark rounded 4×1 resizable widget with album art, title, artist, and Prev / Play-Pause / Next controls.
- **Tablet-responsive Search & Explore**: vinyl mood/genre grid scales cleanly to 3 columns (`≥600.dp`) and 4 columns (`≥840.dp`) with proportional vinyl discs and cover sleeves.
- **Queue language consistency**: AutoPlay radio ranks matching-language tracks first (Unicode script + South Asian / English cues) so English queues stay English and Hindi/Indic queues stay Hindi/Indic.

### Changed
- Removed the unused bottom-left infinity button from the Now Playing utility dock for a cleaner **Lyrics pill + Queue** layout.

## v0.5.1 — 2026-12-29

### Added
- **Private release signing key** (replaces the v0.5.0 debug key — users upgrading from v0.5.0 must export a backup, uninstall v0.5.0, then install v0.5.1 and import the backup).
- **In-app GitHub update checker** (`AppUpdater`): checks the latest release on GitHub, shows a red notification dot on the Settings icon in Home & Library when an update is available, downloads the APK directly with progress, opens Android's installer, and links to **What's new**.
- **Import JSON backup** button next to **Export JSON** in Settings so exported backups (listening history, liked songs, playlists, and settings) can be restored right inside the app.
- Added `REQUEST_INSTALL_PACKAGES` permission and `updates/` `FileProvider` cache path for in-app APK installation.

## v0.5.0 — 2026-12-28

### Added
- **4-tab Liquid Glass bottom pill** (`Home · Search · Library · Room`) with a live active indicator dot on `Room`.
- **ByTune-style `Room` screen** (`Listen together`, `Start a room` pill, `OR JOIN ONE` code input + `Join`, copy/share invite controls, host-only toggle, member pills, and save/restore of your previous session on leave).
- **Free $0 listen-together Rooms** with zero-setup same-Wi-Fi/hotspot LAN hub (7-char Crockford Base32 room code or raw IP) plus optional Supabase internet sync fallback.
- **ByTune / Apple Music–style sweep lyrics engine**: soft-edged left-to-right `BlendMode.DstIn` sweep across words and lines, unclipped `18.dp`-expanded diffuse white glow bloom, hardware `BlurEffect` depth-of-field on inactive rows, staggered fan handover scrolling, and backing-vocal styling.
- **Fused Search + Explore canvas** with grooved vinyl mood/genre cards, double-tap Search to open keyboard immediately, **Recent searches** with `×` removal & `Clear all`, **Based on your listening** artist pills, and **Jump back to** tracks.
- **R8-optimized release build** (~3.8 MB APK) with optional `keystore.properties` signing support.

### Changed
- Tapping a live Search suggestion song now clears focus, closes the keyboard, and returns cleanly to the Search tab while playing.
- Home tab now pops directly back to Home from Replay and nested Library screens.
- Now Playing updated with Spotify-style 5-button transport row and Apple Music–style utility dock (`AutoPlay · Lyrics pill · Queue`).
- Fixed startup freeze caused by unsupported `s` SVG path command in `WaveIcons.Room`, and refined `Room` icon geometry.
- Removed unused `ExploreScreen.kt` and added `LICENSE`, `NOTICE`, `README.md`, `.gitignore`, `CONTRIBUTING.md`, and `SECURITY.md`.
