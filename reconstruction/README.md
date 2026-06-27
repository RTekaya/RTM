# SimpMusic — From-Scratch Reconstruction Documentation

This folder is a **complete, reconstruction-grade specification** of the SimpMusic app. It is written so that a fresh engineer — or a brand-new Claude Code session that has never seen this repo — can **rebuild the entire application from an empty directory** using only these documents.

**SimpMusic** is a FOSS YouTube Music client for **Android + Desktop** (with iOS targets at the shared layer and a Wear OS companion), built with **Compose Multiplatform**. It plays YouTube / YouTube Music ad-free in the background, with Spotify Canvas + lyrics, synced lyrics from multiple providers, AI lyric translation, DJ-style crossfade, SponsorBlock, Return YouTube Dislike, Discord Rich Presence, Android Auto, an app widget, listening analytics, and more. ~96k LOC across 21 Gradle modules.

> These docs describe the app **as it currently exists** in this repo. They are descriptive specs + reconstruction checklists, not a tutorial. Pair them with the live `gradle/libs.versions.toml` for exact versions.

---

## How to use these docs to rebuild the app

1. **Read this README**, then **`RECONSTRUCTION-ROADMAP.md`** (the phased, dependency-ordered build plan). Those two give you the map and the order.
2. Work **bottom-up by the dependency rule**: `common → service/* → data → domain → composeApp → apps`. Don’t start at the UI.
3. For each subsystem, open its numbered doc (below). Each ends with a **Reconstruction checklist** — concrete ordered steps — and **Cross-references** to related docs.
4. **Verify with diagnostics, not full builds** (per the repo’s `CLAUDE.md`): use JetBrains MCP `get_file_problems`/`getDiagnostics` while coding; only run Gradle when explicitly needed.
5. If starting a fresh Claude Code session, paste **`BOOTSTRAP-PROMPT.md`** as your first message.

---

## Table of contents

| # | Doc | What it covers |
|---|-----|----------------|
| 00 | [00-overview.md](00-overview.md) | Vision, platforms, capability summary, the four apps |
| 01 | [01-features.md](01-features.md) | **Exhaustive feature catalog** — every user-facing feature, where it lives, what implements it |
| 02 | [02-settings-and-preferences.md](02-settings-and-preferences.md) | Every DataStore key + every `SettingScreen` control (defaults/types) |
| 03 | [03-architecture.md](03-architecture.md) | Clean architecture, 21-module graph, dependency rule, KMP targets, source-set layout |
| 04 | [04-build-and-tooling.md](04-build-and-tooling.md) | Gradle, version catalog, build variants (FOSS/Full), signing, CI, Conveyor, KSP/Room/BuildKonfig, compiler flags |
| 05 | [05-domain-layer.md](05-domain-layer.md) | 16 repository interfaces, domain models/entities, `DataStoreManager`, player/handler/download contracts |
| 06 | [06-data-layer.md](06-data-layer.md) | Room DB + DAO, repository impls, DataStore, paging, mapping/parsing |
| 07 | [07-service-ytmusic.md](07-service-ytmusic.md) | YouTube Music InnerTube scraper, stream extraction, SponsorBlock/RYD, cookies |
| 08 | [08-service-spotify.md](08-service-spotify.md) | Spotify Canvas, lyrics, TOTP auth, playlist import |
| 09 | [09-service-lyrics.md](09-service-lyrics.md) | SimpMusic Lyrics + LRCLIB, LRC parsing, HMAC-signed insert/vote |
| 10 | [10-service-ai.md](10-service-ai.md) | OpenAI/Gemini client, lyric translation, song suggestions |
| 11 | [11-service-discord-and-ktor.md](11-service-discord-and-ktor.md) | Discord RPC (Kizzy gateway) + shared Ktor engine/HMAC/Brotli |
| 12 | [12-media-android.md](12-media-android.md) | ExoPlayer, DJ crossfade adapter + DSP, MediaSession, Android Auto, downloads |
| 13 | [13-media-desktop.md](13-media-desktop.md) | VLCJ dual-player crossfade, native bundling, macOS/Windows now-playing |
| 14 | [14-ui-screens.md](14-ui-screens.md) | Every screen + the player UI (mini/now-playing/fullscreen) |
| 15 | [15-ui-components-and-theme.md](15-ui-components-and-theme.md) | Reusable components, Material3-expressive theme, visual libs, pagination |
| 16 | [16-viewmodels-and-state.md](16-viewmodels-and-state.md) | `BaseViewModel`, the `SharedViewModel` hub, all feature VMs, StateFlow/SharedFlow conventions |
| 17 | [17-navigation.md](17-navigation.md) | Type-safe destinations + nav graphs + deep links |
| 18 | [18-di-koin.md](18-di-koin.md) | Full Koin module graph + startup wiring |
| 19 | [19-platform-abstraction.md](19-platform-abstraction.md) | Every `expect`/`actual` seam (the per-platform porting map) |
| 20 | [20-android-app.md](20-android-app.md) | Android entry, manifest, Glance widget, Auto, Wear bridge, backup, notifications |
| 21 | [21-desktop-app.md](21-desktop-app.md) | Desktop JVM entry, tray/mini-window, Conveyor/jpackage packaging, VLC bundling |
| 22 | [22-wear-app.md](22-wear-app.md) | Wear OS companion (remote control) + phone↔watch protocol |
| — | [RECONSTRUCTION-ROADMAP.md](RECONSTRUCTION-ROADMAP.md) | **Phased build plan with milestones + acceptance criteria** |
| — | [BOOTSTRAP-PROMPT.md](BOOTSTRAP-PROMPT.md) | Paste this into a fresh Claude Code session to start the rebuild |

---

## Module map (21 Gradle modules)

```
Apps:    :androidApp   :wearApp   :composeApp (shared KMP UI)   :desktopApp
Core:    :common   :domain   :data            (core/ is a git submodule)
Service: :ktorExt :kotlinYtmusicScraper :spotify :aiService :lyricsService :kizzy
Media:   :media3 :media3-ui (Android/ExoPlayer)   :media-jvm :media-jvm-ui (Desktop/VLCJ)
Crash:   :crashlytics (Sentry, Full)   :crashlytics-empty (no-op, FOSS)
```

**Dependency rule (strict):** `composeApp → domain → data → service/* → common`. Higher depends on lower, never the reverse. `composeApp` reaches `data` only through `domain` interfaces. The player engine is swapped via `expect/actual loadMediaService()` (Media3 ↔ VLCJ) so nothing common depends on a specific engine.

---

## Tech stack at a glance

- **Language/UI:** Kotlin 2.3.21, Compose Multiplatform 1.11.0, **Material 3 Expressive**, Navigation Compose (type-safe)
- **DI:** Koin 4.2 (not Hilt) · **Async:** Coroutines/Flow (StateFlow state, SharedFlow events)
- **Persistence:** Room 2.8 (bundled SQLite, KMP) + DataStore Preferences
- **Networking:** Ktor 3.5 + OkHttp; kotlinx-serialization; Brotli; ksoup (HTML)
- **Media:** ExoPlayer/Media3 (Android, DJ crossfade via custom `AudioProcessor`) · VLCJ 4.12 (Desktop)
- **Images:** Coil 3 · **Color:** kmpalette (artwork → dynamic theme) · **Effects:** Haze blur, liquid-glass backdrop · **Lottie:** Compottie
- **Data sources:** YouTube Music hidden InnerTube API (NewPipe/Brave/PipePipe extractors) · Spotify Web API · LRCLIB + SimpMusic Lyrics · OpenAI/Gemini · SponsorBlock · ReturnYouTubeDislike · Discord Gateway
- **Build/dist:** Gradle Kotlin DSL + version catalog · BuildKonfig · jpackage + **Conveyor** (msix/dmg/AppImage) · FOSS vs Full (Sentry) variants
- **Targets:** Android, JVM/Desktop (Win/macOS/Linux x64), iOS (shared layer), Wear OS

---

## Conventions used throughout these docs
- Paths are relative to the repo root. `:moduleName` is the Gradle include; the path follows in parentheses.
- "expect/actual" = KMP compile-time platform split; `.android.kt`/`.jvm.kt`/`.ios.kt` suffixes mark platform-only files.
- Each doc’s **Reconstruction checklist** is the actionable summary; the prose explains *why* and *how*.
- **Verify ≠ build:** prefer IDE diagnostics; run Gradle only when explicitly required.

> Note: a few cross-reference numbers inside docs `00`–`09` (written in an earlier pass) may use slightly different ordinals than the final filenames above — always trust this README’s table for the canonical file names.
