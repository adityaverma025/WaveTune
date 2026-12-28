# Changelog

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
