# WaveTune

**A free, open-source native Android music player inspired by [ByTune](https://github.com/rishiteja21/ByTune) — built with Kotlin, Jetpack Compose, Haze Liquid Glass, and Media3.** No ads, no subscription, word-synced sweep lyrics, offline downloads, local music, Replay stats, and free listen-together Rooms.

**[Download APK](https://github.com/adityaverma025/WaveTune/releases/latest)** · **[Features](#features)** · **[Screenshots](#screenshots)** · **[Rooms](#listen-together-rooms)** · **[Build from Source](#build-from-source)** · **[Changelog](CHANGELOG.md)** · **[License](#license)**

[![Latest release](https://img.shields.io/github/v/release/adityaverma025/WaveTune?label=release&color=111111)](https://github.com/adityaverma025/WaveTune/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20(API%2026%2B)-1f6f5c)](#installation)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2%20·%20Compose-7F52FF)](#tech-stack)
[![License](https://img.shields.io/github/license/adityaverma025/WaveTune?color=a8324a)](LICENSE)

---

## Features

- **Streaming & Discovery** — Personalized Home feed (Jump back in, Made for you 2×2 Daily Mixes, `MORE LIKE` artist rows), YouTube Music catalog search with live typeahead suggestions, and **Search + Explore fused** into one tab with ByTune-style grooved vinyl mood/genre cards.
- **Reliable Audio Playback** — Powered by **Media3 (ExoPlayer)** with foreground service playback, dual-deck equal-power crossfade, skip silence, pitch-preserving playback speed, loudness leveling, 10-band equalizer, sleep timer, and endless AutoPlay.
- **Word-Synced Sweep Lyrics** — Fetches concurrently from 10 lyric sources (`lrc.red`/BiniLyrics, BetterLyrics, Portato, LyricsPlus, Unison, YouTube Music timed, KuGou, LRCLIB, Musixmatch, Genius). Features a soft-edged left-to-right `BlendMode.DstIn` sweep, unclipped diffuse white glow bloom on held notes, hardware depth-of-field blur on inactive lines, staggered fan handover scrolling, and backing-vocal styling.
- **Liquid Glass UI** — Full-bleed artwork dissolve, ambient cover-tinted mesh backdrop, Haze Liquid Glass floating bottom pill (`Home · Search · Library · Room`), custom sleek sliders, and spring micro-interactions.
- **Smart Search** — Single-tap opens Search with vinyl mood tiles; **double-tap the Search tab** to focus the field and open the keyboard immediately. Empty focused state shows **Recent searches** (with `×` removal & `Clear all`), **Based on your listening** artist pills, and **Jump back to** tracks.
- **Listen-Together Rooms ($0)** — Free same-Wi-Fi/hotspot LAN sync with zero setup or accounts (7-char Crockford Base32 room code), plus optional Supabase free-tier internet sync in Settings. Saves and restores your previous playback when you leave.
- **Offline Downloads & Local Music** — Download tracks as seekable `.m4a`/`.webm` files with progress tracking, and browse local MediaStore audio with non-music filtering (hides WhatsApp voice notes and short recordings).
- **Playlist Import** — Paste a public Spotify or Apple Music playlist link, or a plain `Artist - Title` list, with no login required.
- **Replay Stats & Share Card** — Week / Month / Year / All-time stats, listening-by-hour chart, streak counter, top songs/artists/albums, and 1080×1920 PNG story card sharing.
- **Animated Canvas Covers & Backups** — Optional looping video covers and JSON backup export/import.

## Screenshots

| Home | Search & Explore | Now Playing |
| :---: | :---: | :---: |
| ![Home feed with 4-tab pill](docs/screenshots/home.png) | ![Fused Search with vinyl mood cards](docs/screenshots/search.png) | ![Full-bleed Now Playing sheet](docs/screenshots/now-playing.png) |

| Sweep Lyrics | Room |
| :---: | :---: |
| ![Word-synced lyrics with diffuse glow and blur](docs/screenshots/lyrics.png) | ![ByTune-style Listen together Room screen](docs/screenshots/room.png) |

## Listen-Together Rooms

WaveTune includes two free ways to listen together:

1. **Same Wi-Fi / Hotspot (default, $0, zero setup):**
   - Open the **Room** tab and tap **Start a room**.
   - Share the 7-character room code (or local IP from the **Invite** sheet).
   - Friends on the same Wi-Fi or mobile hotspot enter the code and tap **Join**.
   - Track changes, play/pause, seeks, and queue additions sync over a lightweight LAN hub. What you were playing is set aside when you join and restored when you leave. Local files on your device cannot play in a room.
2. **Over the Internet (optional, Supabase free tier):**
   - Deploy ByTune's `0002-rooms.sql` to a free Supabase project and paste your project URL + anon key in **Settings**.

## Installation

1. Download **`app-release.apk`** (~3.8 MB, R8-minified & ART-profile optimized) from [Releases](https://github.com/adityaverma025/WaveTune/releases/latest).
2. Enable **Install unknown apps** if prompted and install on **Android 8.0+ (API 26+)**.

## Build from Source

**Requirements:** JDK 17+, Android SDK (compileSdk 37, build-tools 36.0.0), Gradle 9.5+.

```bash
git clone https://github.com/adityaverma025/WaveTune.git
cd WaveTune
```

Create `local.properties` pointing to your Android SDK:

```properties
sdk.dir=/path/to/Android/Sdk
```

Build the debug or R8 release APK:

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Optional release signing: add a `keystore.properties` file in the repo root (git-ignored) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. If omitted, `assembleRelease` falls back to debug signing so anyone can build cleanly out of the box.

## Tech Stack

- **Language & UI:** Kotlin 2.2, Jetpack Compose, Material 3, Navigation Compose
- **Audio:** AndroidX Media3 (ExoPlayer + MediaSessionService + OkHttpDataSource)
- **Visuals & Imaging:** Haze 1.7 (Liquid Glass), Coil 3, custom Canvas/Skia shaders
- **Networking & Persistence:** OkHttp 5, Kotlinx Serialization, Coroutines, DataStore Preferences

## Contributing & Security

See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md).

## License & Credits

WaveTune is licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

- Inspired by and adapted from **[ByTune](https://github.com/rishiteja21/ByTune)** by Rishiteja Thabeti (GPL-3.0). Per ByTune's `NOTICE`, WaveTune uses its own name, package ID (`com.wavetune.app`), and soundwave logo.
- Upstream credits referenced by ByTune: **BitChord** (GPL-3.0) and **ZCode** (Apache-2.0).

## Disclaimer

WaveTune is an independent open-source project and is not affiliated with, endorsed by, or sponsored by YouTube, Google, JioSaavn, Spotify, or Apple. Please respect applicable terms of service and copyright laws in your region.
