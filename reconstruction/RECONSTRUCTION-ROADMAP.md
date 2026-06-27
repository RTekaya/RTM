# SimpMusic — Reconstruction Roadmap

A **phased, dependency-ordered** plan to rebuild SimpMusic from an empty repository. Each milestone has a **goal**, the **modules/docs** it covers, **concrete steps**, and an **acceptance criterion**. Order respects the strict dependency rule (`common → service → data → domain → composeApp → apps`) and brings up a runnable skeleton early.

Golden rules:
- Build **bottom-up**. Don’t write UI before the domain contracts and at least one service exist.
- **Verify with IDE diagnostics** (JetBrains MCP `getDiagnostics`/`get_file_problems`), not full Gradle builds, except at the explicit "build the app" milestones.
- Keep the engine seam clean: nothing in `commonMain` may import ExoPlayer or VLCJ — go through `MediaPlayerInterface` + `loadMediaService()`.
- Copy exact versions from `gradle/libs.versions.toml` (`04-build-and-tooling.md`).

---

## Milestone 0 — Project skeleton + build wiring
**Goal:** an empty multi-module KMP project that configures and resolves.
**Docs:** `03-architecture.md`, `04-build-and-tooling.md`.
**Steps:**
1. `settings.gradle.kts` with all 21 `include`s + the `core/` submodule path remapping; `gradle/libs.versions.toml` (copy verbatim); root `build.gradle.kts`; `gradle.properties` (config-cache, `isFullBuild` plumbing).
2. Create empty modules with their plugins/targets: `:common`, `:domain`, `:data`, the six services, the four media modules, `:composeApp`, `:androidApp`, `:desktopApp`, `:wearApp`, `:crashlytics(-empty)`.
3. Add the experimental Kotlin compiler flags to `:composeApp` (`-Xcontext-parameters`, `-Xwhen-guards`, `-Xexpect-actual-classes`, `-Xmulti-dollar-interpolation`); KSP + Room + BuildKonfig where used.
**Acceptance:** `./gradlew projects` lists all modules; Gradle sync succeeds; no source yet.

## Milestone 1 — `:common`
**Goal:** shared constants, `Config`, logger, extensions.
**Docs:** `03`, references in `18-di-koin.md` (`Config.SERVICE_SCOPE`, `MEDIA_NOTIFICATION`).
**Steps:** implement `Config` (scope names, URLs), `Logger`, common extension helpers + constants used everywhere.
**Acceptance:** `:common` compiles; `Config.SERVICE_SCOPE`/`MEDIA_NOTIFICATION` resolve.

## Milestone 2 — `:domain` (the contracts)
**Goal:** every interface + model the rest of the app implements/consumes.
**Docs:** `05-domain-layer.md` (+ player contracts summarized in `12`/`13`).
**Steps:**
1. Domain models/entities/DTOs (`data/model/**`, `data/entities/**`, `data/player/GenericMediaItem` etc., analytics query models).
2. `DataStoreManager` interface (all keys — cross-check `02-settings-and-preferences.md`).
3. `MediaPlayerInterface`, `MediaPlayerListener`, `MediaPlayerHandler`, `DownloadHandler`.
4. The 16 repository interfaces.
**Acceptance:** `:domain` compiles with zero deps on `:data`/services/media; all 16 repos + player contracts present.

## Milestone 3 — `:ktorExt` + `:common` HTTP foundation
**Goal:** shared HTTP engine, HMAC, Brotli.
**Docs:** `11-service-discord-and-ktor.md` (Part B).
**Steps:** `getEngine()` expect/actual (OkHttp/Darwin), `Hmac` + `HmacUri`, `createBrotliEncoder()`.
**Acceptance:** a Ktor `HttpClient(getEngine())` builds on each target; HMAC signs a sample URI.

## Milestone 4 — YouTube Music scraper (`:kotlinYtmusicScraper`)
**Goal:** the core data source — search/browse/next/player + stream URLs.
**Docs:** `07-service-ytmusic.md`.
**Steps:** InnerTube client (contexts/headers/visitorData/poToken), request bodies, response models, pages/parsers, the extractor abstraction (NewPipe/Brave/PipePipe + ytdlp models), SponsorBlock + RYD, cookie/account handling.
**Acceptance:** (unit-level) a search query and a "get streaming URL for a videoId" call return parsed models against live YouTube.

## Milestone 5 — `:data` (Room + repositories) → first end-to-end data
**Goal:** persistence + repository implementations wiring the scraper to domain.
**Docs:** `06-data-layer.md`, `18-di-koin.md`.
**Steps:**
1. Room `MusicDatabase` + `DatabaseDao` + entities + migrations + schema export; platform `MusicDatabase.{android,jvm,ios}.kt` (bundled SQLite).
2. DataStore impl (`DataStoreManagerImpl`) for all keys.
3. Repository impls (start with `Home`, `Search`, `Song`, `Stream`, `Common`), mapping/parsing, paging sources.
4. `databaseModule` + `repositoryModule` + `Loader.loadAllModules()` (+ `expect loadMediaService()` stub).
**Acceptance:** **DI smoke test** — `startKoin { loadAllModules() }` (with a stub `loadMediaService`) resolves a repository and the DB with no missing bindings; a `HomeRepository.getHome()` returns data.

## Milestone 6 — Android playback (`:media3` + `:media3-ui`)
**Goal:** real audio playback on Android behind the domain contracts.
**Docs:** `12-media-android.md`.
**Steps:** `ExoPlayerAdapter` → `CrossfadeExoPlayerAdapter` (+ `BiquadFilter`/`CrossfadeFilterAudioProcessor`, `DelegatingForwardingPlayer`), `SimpleMediaService` + `SimpleMediaSessionCallback`, `DownloadUtils`/`MusicDownloadService`, `MediaServiceHandlerImpl` (`:data` androidMain), `Media3ServiceModule`, `MediaPlayerView`.
**Acceptance:** a minimal Android harness plays a YouTube Music track in the background with a media notification; DJ crossfade works between two 256 kbps songs.

## Milestone 7 — Shared UI shell + first screens (`:composeApp`)
**Goal:** a navigable app that plays from Home/Search.
**Docs:** `15`, `16`, `17`, `14` (Home/Search/Album/Artist/Playlist + Mini/NowPlaying), `19`.
**Steps:** theme + components; `BaseViewModel` + `SharedViewModel` + Home/Search/Album/Artist/Playlist VMs; navigation graph; `App.kt` scaffold (bottom nav + `MiniPlayer` + now-playing overlay); the necessary `expect`/`actual` seams (`MediaPlayerView`, WebView, etc.).
**Acceptance:** Android app launches → Home loads → search → tap a song → it plays → mini-player expands to now-playing with controls + queue.

## Milestone 8 — Lyrics, Spotify, AI, Discord (the service features)
**Goal:** the differentiating features.
**Docs:** `09-service-lyrics.md`, `08-service-spotify.md`, `10-service-ai.md`, `11-service-discord-and-ktor.md`.
**Steps:** lyrics providers + `LyricsView` + vote/share; Spotify auth (TOTP) + canvas + lyrics + playlist import UI; `AiClient` + lyric translation; Kizzy Discord RPC + login + handler push; remaining repos (`Artist`, `Album`, `Podcast`, `Analytics`, `LocalPlaylist`, `Account`, `Update`, `LyricsCanvas`, `SpotifyImport`).
**Acceptance:** synced lyrics show + translate; Spotify canvas plays; a public Spotify playlist imports; Discord presence appears; analytics dashboard populates.

## Milestone 9 — Library, settings, accounts, full screens
**Goal:** feature-complete shared UI.
**Docs:** `14` (Library/LocalPlaylist/Settings/Notification/RecentlySongs/Analytics/Login/Fullscreen), `02-settings-and-preferences.md`, the login flows in `08`/`11`.
**Steps:** Library + local/dynamic playlists, full `SettingScreen` (map every control in `02`), YouTube/Spotify/Discord login screens, notifications, fullscreen 1080p video player, multi-account.
**Acceptance:** every screen in `14-ui-screens.md` reachable and functional; every setting in `02` persists and takes effect.

## Milestone 10 — Desktop app (`:media-jvm`, `:media-jvm-ui`, `:desktopApp`)
**Goal:** the app runs on macOS/Windows/Linux.
**Docs:** `13-media-desktop.md`, `21-desktop-app.md`, `19`.
**Steps:** `VlcPlayerAdapter` + discoverers + `vlc-setup`/`vlc-natives`, `JvmMediaPlayerHandlerImpl`, macOS/Windows now-playing, `VlcModule`/`loadVlcModule`, desktop `expect` actuals (WebView+cookies, tray, mini-window, pickers), `DesktopApp.kt` entry, jpackage + Conveyor config.
**Acceptance:** `./gradlew :desktopApp:run --no-configuration-cache` plays audio with VLC crossfade, login WebView captures cookies, media keys reflect the song.

## Milestone 11 — Android platform extras
**Goal:** widget, Auto, backup, notifications, deep links.
**Docs:** `20-android-app.md`.
**Steps:** `SimpMusicApplication` (Koin/WorkManager/backup/crashlytics), `MainActivity` (intents/permissions/service bind), full manifest, Glance widget, `AutoBackupWorker`, artist-notification worker, Android Auto browse tree, deep-link intent-filters.
**Acceptance:** widget updates, Android Auto browses + plays, deep link opens an album, scheduled backup runs, lockscreen controls work.

## Milestone 12 — Wear OS companion (`:wearApp`)
**Goal:** watch remote control.
**Docs:** `22-wear-app.md` (+ phone bridge in `20`).
**Steps:** `WearConstants` (match phone), `WearApplication`/`WearListenerService`/`WearMediaViewModel`/`MediaControlScreen`, manifest; ensure phone `WearBridgeManager` + `WearCommandListenerService` push/apply.
**Acceptance:** play on phone → watch mirrors now-playing; tap next on watch → phone skips.

## Milestone 13 — Build variants, signing, CI, packaging, crashlytics
**Goal:** shippable artifacts.
**Docs:** `04-build-and-tooling.md`, `20`, `21`.
**Steps:** FOSS vs Full (`-PisFullBuild`) with `:crashlytics` vs `:crashlytics-empty` + Sentry; signing (`build_and_sign_apk.sh`, env vars, jks); GitHub Actions workflows; Conveyor msix/dmg/AppImage; Fastlane metadata.
**Acceptance:** signed FOSS + Full release APKs build; desktop installers produce per-OS packages.

---

## Definition of Done (maps to `01-features.md`)
The rebuild is complete when all of these work end-to-end:
- [ ] Background, ad-free playback of YouTube / YouTube Music; up to 256 kbps for premium.
- [ ] Browse Home, Charts (SimpMusic Chart), Moods & Genres, Podcasts; universal Search.
- [ ] Library: liked songs, followed artists, saved/downloaded content, local + dynamic playlists, YouTube Music sync.
- [ ] Listening analytics + local scrobble.
- [ ] Synced lyrics (SimpMusic Lyrics, LRCLIB, Spotify, YouTube transcript) + AI translation; vote/share lyrics.
- [ ] Spotify Canvas; Spotify login; playlist import.
- [ ] AI song suggestions (user’s OpenAI/Gemini key).
- [ ] Followed-artist notifications.
- [ ] Caching, offline download/playback.
- [ ] DJ-style crossfade (Android EQ-sweep; Desktop volume) incl. auto/BPM mode.
- [ ] SponsorBlock + Return YouTube Dislike.
- [ ] Sleep timer; 1080p video with subtitles.
- [ ] Android Auto; Glance app widget; Wear OS companion.
- [ ] Discord Rich Presence.
- [ ] Multi-YouTube-account; "send back to Google" history.
- [ ] Auto-backup/restore; full settings tree (`02`).
- [ ] Desktop (Win/macOS/Linux x64) builds and runs; FOSS + Full Android variants; Sentry in Full only.

See `BOOTSTRAP-PROMPT.md` to start a fresh session on this plan.
