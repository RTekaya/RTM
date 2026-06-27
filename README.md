# SimpMusic Reconstruction (RTM)

A from-scratch, in-progress rebuild of [SimpMusic](https://github.com/maxrave-dev/SimpMusic) — a FOSS YouTube Music client for **Android + Desktop** (with a **Wear OS** companion and iOS targets wired at the shared layer), built with **Kotlin Multiplatform + Compose Multiplatform**.

This repo is being rebuilt module-by-module against the reconstruction-grade specification in [`reconstruction/`](reconstruction/), following the phased plan in [`reconstruction/RECONSTRUCTION-ROADMAP.md`](reconstruction/RECONSTRUCTION-ROADMAP.md). See that roadmap for current progress; as of this README, the project skeleton (`:common`, `:domain`) is in place and `:data`/services/media/UI are still to come.

> **Status: work in progress.** The app does not build/run end-to-end yet — only the foundational modules exist so far. This README describes the target feature set and how the finished app will be built.

---

## Features (target)

Streams YouTube Music / YouTube ad-free, in the background, with a long list of features layered on top of the official experience:

- **Playback** — background, ad-free audio (up to 256 kbps for YouTube Premium accounts) and 1080p video with subtitles; play/pause, seek, shuffle, repeat, queue management, sleep timer.
- **DJ-style crossfade** — smooth track transitions with optional low/high-pass filter sweeps (Android ExoPlayer adapter) or dual-player crossfade (Desktop VLCJ), including an auto/BPM-aware mode.
- **Browsing & discovery** — Home feed, SimpMusic Charts, Moods & Genres, Podcasts, and universal search across songs/artists/albums/playlists/videos/podcasts.
- **Library** — liked songs, followed artists, downloaded/offline content, local + dynamic playlists, bidirectional YouTube Music playlist sync, recently played.
- **Lyrics** — synced lyrics from SimpMusic Lyrics, LRCLIB, Spotify, and YouTube transcripts, with AI-powered translation (user-supplied OpenAI/Gemini key) and crowd-sourced voting.
- **Spotify integration** — Canvas (looping video art), Spotify-sourced lyrics, and playlist import (with or without a Spotify login).
- **AI song suggestions** — personalized recommendations via a user-supplied OpenAI/Gemini API key.
- **SponsorBlock + Return YouTube Dislike** — skip sponsor segments and see dislike counts.
- **Discord Rich Presence** — show what you're listening to via the Kizzy Discord gateway client.
- **Listening analytics** — local, private scrobble-style stats (top tracks/artists/albums over time).
- **Multi-account & sync** — multiple YouTube account logins, optional "send back to Google" history sync.
- **Platform extras** — Android Auto, a home-screen widget, followed-artist notifications, Wear OS remote control, auto-backup/restore of your local database.
- **Privacy-respecting by default** — the FOSS build ships with zero trackers/analytics; an optional Full build adds Sentry crash reporting only.

Full detail: [`reconstruction/01-features.md`](reconstruction/01-features.md).

---

## Project structure

A 19-module Kotlin Multiplatform project following Clean Architecture:

```
composeApp (shared UI)  →  domain (contracts)  →  data (impls)  →  service/*  →  common
```

- **Apps**: `:androidApp`, `:wearApp`, `:composeApp` (shared KMP UI), `:desktopApp`
- **Core**: `:common`, `:domain`, `:data`
- **Services**: `:ktorExt`, `:kotlinYtmusicScraper`, `:spotify`, `:aiService`, `:lyricsService`, `:kizzy`
- **Media**: `:media3`/`:media3-ui` (Android/ExoPlayer), `:media-jvm`/`:media-jvm-ui` (Desktop/VLCJ)
- **Crash reporting**: `:crashlytics` (Sentry, Full build) / `:crashlytics-empty` (no-op, FOSS default)

See [`reconstruction/03-architecture.md`](reconstruction/03-architecture.md) for the full module graph and dependency rules.

---

## Building

Requires JDK 21. The Gradle wrapper is pinned to Gradle 9.3.1.

### Android (mobile)

```bash
./gradlew :androidApp:assembleDebug                              # FOSS debug build
./gradlew :androidApp:assembleRelease                             # FOSS release build
./gradlew :androidApp:assembleRelease -PisFullBuild=true          # Full build (Sentry; needs SENTRY_* in local.properties)
```

Output APKs land under `androidApp/build/outputs/apk/`.

### Desktop (Windows / macOS / Linux)

```bash
./gradlew :composeApp:vlcSetup --no-configuration-cache           # populate vlc-natives/ with VLC bindings (first run only)
./gradlew :desktopApp:run --no-configuration-cache                # run directly
./gradlew :desktopApp:writeConveyorConfig --no-configuration-cache # required once before packaging
./gradlew :desktopApp:buildLinuxAppImage --no-configuration-cache  # or buildMacZipAmd64 / buildMacZipAarch64 / buildWindowsMsix
```

Desktop packaging uses [Conveyor](https://www.hydraulic.dev/); the `conveyor` CLI must be installed separately for the package-building tasks (`run` works without it).

### Wear OS

```bash
./gradlew :wearApp:assembleRelease
```

### Tests

```bash
./gradlew test
./gradlew :androidApp:connectedAndroidTest
```

Full build/variant/CI details: [`reconstruction/04-build-and-tooling.md`](reconstruction/04-build-and-tooling.md).

---

## License

[GPL-3.0-or-later](LICENSE), matching the upstream project this reconstructs. This is a free, non-commercial, third-party client — it does not host any media; all audio/video stays on YouTube's servers. See [maxrave-dev/SimpMusic](https://github.com/maxrave-dev/SimpMusic) for the original project and its full legal disclaimer.
