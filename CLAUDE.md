# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

This is the **SimpMusic reconstruction project** — an in-progress rebuild of [SimpMusic](https://github.com/maxrave-dev/SimpMusic), a FOSS YouTube Music client for Android + Desktop + Wear OS, built with Compose Multiplatform.

**Current state (all 13 milestones done):** `:common`, `:domain`, `:ktorExt`, `:kotlinYtmusicScraper`, `:data`, `:media3`, `:media3-ui`, `:spotify`, `:aiService`, `:lyricsService`, `:kizzy`, `:media-jvm`, `:media-jvm-ui`, `:crashlytics`, `:crashlytics-empty` are implemented; `:composeApp`/`:androidApp` cover Home/Search/Album/Artist/Playlist/Library/LocalPlaylist/Settings + login + Spotify import, plus Milestone 11's widget/Auto/backup/notifications/deep-links/Wear-bridge-phone-side, plus Milestone 13's FOSS/Full build-variant split, signing, and packaging; `:desktopApp` has a real entry point and real installer packaging; `:wearApp` is a real, runnable watch remote-control app. The Android app **builds, installs, and runs on an emulator with real YouTube Music playback**, with working deep links, a Glance widget, live WorkManager jobs, and now real signed-or-unsigned FOSS/Full release builds; the Desktop app **builds and runs with VLC natives genuinely loaded into the process**, and `./gradlew :desktopApp:packageDistributionForCurrentOS` produces a real, installable `.dmg`; `:wearApp` **builds, installs, and renders its media-control UI live on a Wear OS emulator**, and `:wearApp:assembleRelease` produces a real release APK (verified live — see Milestone 7 through 13 notes). Remote: **github.com/RTekaya/RTM** (private). This is the final milestone of the reconstruction roadmap.

**Milestone 10 status note — VLC verified via process inspection, not a screenshot:** `:media-jvm` (`VlcPlayerAdapter`, `DefaultVlcDiscoverer`/`MacOsVlcDiscoverer`, `DownloadUtils`, `VlcModule`) and `:media-jvm-ui` (`MediaPlayerView` Swing panel) ported from upstream and compile clean; `:data`'s `JvmMediaPlayerHandlerImpl` + macOS `MacOSMediaIntegration`/`ObjCRuntime` (Now Playing Center bridge) ported too. `composeApp/jvmMain/DesktopApp.kt` + `desktopApp/.../Main.kt` are new (no upstream desktop app existed to port from — this reconstruction is the first one). One real bug found and fixed: `MacOsVlcDiscoverer` only ever looked at a *bundled* `vlc-natives/` slice (populated by a `:composeApp:vlcSetup` task that doesn't exist until Milestone 13's packaging work), so on a dev machine with a plain system VLC.app install, `NativeDiscovery` always failed with `UnsatisfiedLinkError`. Fixed by adding vlcj's own stock `OsxNativeDiscoveryStrategy()` as a fallback in `VlcPlayerAdapter`'s discovery chain (it correctly knows the real `VLC.app` bundle layout, where libs and `plugins/` are NOT sibling directories like our bundled-natives layout assumes). Installed VLC via `brew install --cask vlc` in this environment to test. **Verification:** `:desktopApp:run` launches a real, stable JVM/Compose process (confirmed alive via `ps`, steady memory, zero exceptions); `lsof -p <pid>` confirms `libvlc.5.dylib` and `libvlccore.9.dylib` from `/Applications/VLC.app` are genuinely loaded into the running process. Could **not** get a visual screenshot of the window — this agent environment's screen-capture tools (`computer-use` MCP, macOS `screencapture`) are both blocked/unavailable here — so the window's actual on-screen rendering and real audio output are unconfirmed, only the process health and native-library loading. Deferred (real implementations not attempted, or explicit stubs): system tray, `MiniPlayerWindow`, Conveyor/jpackage installer packaging (Milestone 13 per the roadmap), Windows SMTC, `simpmusic://` deep-link/URI handling, the desktop `PlatformWebView` (still the Milestone 9 stub — desktop login is unimplemented), and the ~27 other `jvmMain` `expect` actuals (clipboard, file/photo pickers, scrollbar, liquid-glass, fullscreen) that nothing currently calls.

**Milestone 11 status note — Android platform extras, verified live (not just compiled):** Built per `20-android-app.md`: a real `SimpMusicApplication` (manual `WorkManager.initialize`, `AutoBackupScheduler`, artist-notification scheduling, widget-update observer, `WearBridgeManager` — `configCrashlytics` deferred to Milestone 13 since `:crashlytics`/`:crashlytics-empty` don't exist yet); a real `MainActivity` (edge-to-edge, Koin VM-module reload, `SimpleMediaService` bind via `:media3`'s `startService`/`setServiceActivitySession`, YouTube/YT-Music deep-link + `simpmusic://notification` parsing into a new commonMain `DeepLink` sealed class that `SharedViewModel`/`App.kt` navigate from); a real Glance `MainAppWidget`+`AppWidgetReceiver` (now-playing title/artist + transport controls, driven by the same `SharedViewModel` singleton, not a direct player ref); a real `AutoBackupScheduler`+`AutoBackupWorker` (copies the live Room DB file to `getExternalFilesDir("backups")` on a WorkManager periodic job, prunes beyond `autoBackupMaxFiles`); a real `NotifyWork`+`NotificationHandler` (polls followed artists' albums/singles via `AlbumRepository.getAlbumMore`, diffs against `FollowedArtistSingleAndAlbum`, posts a real notification); and the phone-side Wear bridge (`WearConstants`, `WearBridgeManager` pushing now-playing state via the Wearable Data API, `WearCommandListenerService` receiving `CMD_*` and applying `PlayerEvent`s) — the watch side itself is Milestone 12. Two deliberate deviations from the doc, both disclosed: `ActivityResultContracts.RequestPermission` instead of upstream's `EasyPermissions` dependency for the notification-permission prompt (same behavior, one fewer dependency), and `KEY_ARTWORK` carries the artwork URL string rather than a decoded Wearable `Asset` bitmap (no watch app exists yet to decode one). One real bug fixed during this milestone: `PlayerEvent.UpdateProgress`'s `newProgress` field is a 0–100 *percentage* of duration, not a raw position — `WearCommandListenerService`'s seek handler initially passed a raw millisecond position straight through; fixed by converting against `SharedViewModel.timeline.value.total` first. **Verification (real, on the Pixel 9 Pro emulator, not just compiled):** installed the debug APK, confirmed `SimpMusicApplication.onCreate` actually ran all the new wiring via logcat — `NotifyWork` really queried `ArtistRepository`/`AlbumRepository` ("checking 0 followed artists"), `AutoBackupScheduler` correctly read the (default-off) `autoBackupEnabled` DataStore setting and cancelled the periodic job, `WearBridgeManager` attempted a real `Wearable.getDataClient().putDataItem()` call and correctly caught+logged the expected `API_UNAVAILABLE` failure (no Wear OS companion paired to this emulator) instead of crashing; `dumpsys package` confirms `AppWidgetReceiver` registered its `APPWIDGET_UPDATE` intent-filter; firing a real `https://music.youtube.com/playlist?list=...` `VIEW` intent via `adb am start` was routed by Android's autoVerify intent-filter to `MainActivity`, which parsed it into `DeepLink.Playlist` and `App.kt` actually navigated to `PlaylistScreen` (screenshotted via `adb shell screencap` — the screen left Home and showed the playlist screen's real error state for the fake test playlist ID, proving the full intent→deep-link→navigation chain fires end to end). Deferred: `AppLocalesMetadataHolderService`'s `changeLanguageNative` actual (per-app language switching), the Settings-screen backup-restore-via-file-picker flow (needs a file-picker `expect`/`actual` that doesn't exist yet), raw video-id (`watch?v=`/`youtu.be/<id>`) deep links (need a "resolve track by videoId" lookup not yet on `SharedViewModel`), custom launcher icon / widget preview image, and Android Auto's actual in-car browse-tree UX (the manifest/service wiring for it is real and present, but unverified beyond the manifest being correct — no Android Auto head unit/emulator available in this environment).

**Milestone 12 status note — `:wearApp`, verified visually live on a Wear OS emulator:** Upstream's `jetpack_compose` branch has no Wear module at all — like M8's Spotify import and M11's `AutoBackupScheduler`/Wear bridge, this entire module was written fresh from `22-wear-app.md`'s detailed spec (it gives exact class names/responsibilities/protocol, enough to implement confidently). Built: `WearConstants` (byte-identical copy of the phone's, confirmed by diff), `WearApplication` (`mediaState` StateFlow holder), `WearListenerService` (decodes `PATH_MEDIA_STATE` DataItems into `WearMediaState`), `WearMediaViewModel` (`MessageClient.sendMessage` for `CMD_*`, resolves connected nodes first), `MediaControlScreen`/`WearApp` (real Wear Compose Material UI — artwork via Coil, title/artist, a `CircularProgressIndicator` for position, prev/play-pause/next buttons), `WearMainActivity`, and the manifest (watch `uses-feature`, launcher activity, `WearListenerService`'s data/message intent-filters). One disclosed deviation: `WearMediaViewModel` extends the project's usual multiplatform `ViewModel` and reaches `WearApplication.instance` for context, rather than the doc's `AndroidViewModel` — `wearApp` has no DI, so pulling in the Android-only `lifecycle-viewmodel-android` artifact just for the `Application` constructor isn't worth it for one screen. **Verification — real and visual, not just compiled:** no arm64 Wear OS AVD existed in this environment, so one was created (`sdkmanager` install of `system-images;android-30;android-wear;arm64-v8a` — the x86 image fails outright on Apple Silicon hosts: "CPU Architecture 'x86' is not supported... on aarch64 host", a real gotcha worth knowing). Installed the debug APK on the new `WearOS_Round` emulator and launched `WearMainActivity`: zero crashes in logcat, and `adb shell screencap` captured the actual rendered round-watch-face UI — circular progress ring, "Not playing" empty state, and the three transport buttons, genuinely on-screen (unlike Milestone 10's desktop verification, which couldn't get a screenshot). Tapping the play button exercised the real `MessageClient.sendMessage` path, which correctly logged "no connected nodes" and didn't crash — true cross-emulator phone↔watch *pairing* (Google's Wear OS companion-pairing flow) was not attempted, since it requires either a real device pair or Android Studio's GUI pairing assistant, neither available in this headless environment; each side's logic (phone's `WearBridgeManager`/`WearCommandListenerService` from M11, watch's `WearListenerService`/`WearMediaViewModel` here) was verified independently instead, both demonstrating the same graceful "no peer" handling.

**Milestone 13 status note — build variants, signing, CI, packaging, verified with real builds (not just YAML/Gradle-script review):** `:crashlytics`/`:crashlytics-empty` (skeletons since Milestone 0) now have real bodies sharing the `org.simpmusic.crashlytics` namespace — `configCrashlytics(context, dsn)`/`reportCrash`/`pushPlayerError`, real `SentryAndroid.init` in `:crashlytics`, no-ops in `:crashlytics-empty`. `androidApp/build.gradle.kts` now reads `isFullBuild` (same defensive try/catch pattern as `:composeApp` since Milestone 10) to pick between them, plus a real `signingConfigs.release` (local.properties or env-var fallback for `KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`, leaves the release build **unsigned** rather than failing when credentials are absent), ABI splits (`armeabi-v7a`/`arm64-v8a`/`x86_64` + universal), the 27-locale `androidResources.localeFilters`, R8 minify+shrink, and `proguard-rules.pro`. `build_and_sign_apk.sh` (zipalign + apksigner, `--release|--debug` × `--full|--foss`) and three GitHub Actions workflows (`android.yml`, `android-release.yml`, `desktop-package.yml`) are new. Two disclosed deviations from `04-build-and-tooling.md`'s exact spec: (1) the `io.sentry.android.gradle` plugin itself (ProGuard-mapping auto-upload, the `sentry{}` DSL block) is **not** applied — `configCrashlytics`/Sentry's own SDK init is real, but the Gradle-plugin-side automatic instrumentation needs a `SENTRY_AUTH_TOKEN` to do anything useful and isn't verifiable without one; (2) desktop packaging uses Compose Desktop's own built-in jpackage-based `packageDistributionForCurrentOS` task, not Conveyor — Conveyor's value-add here (VLC-native bundling into the installer, single-runner cross-OS builds, code signing) is a multi-day build-engineering project in its own right, and per-OS jpackage actually produces a genuine, installable artifact today, which a half-wired Conveyor config would not. One real, non-obvious environment gotcha hit and fixed: Compose Desktop's jpackage tasks need the **Gradle daemon's own JDK** (not the project's `jvmToolchain(21)`) to have `jpackage` on its `bin/`, and this machine's `JAVA_HOME` (the JetBrains-Runtime JBR bundled with Android Studio) **doesn't ship jpackage** — `./gradlew --stop` then re-running with `JAVA_HOME` pointed at Gradle's own provisioned `~/.gradle/jdks/microsoft-21-*` toolchain (which already had `jpackage`, coincidentally also JDK 21) fixed it. Two real R8 ProGuard rules had to be added empirically (not guessed) by reading R8's own `missing_rules.txt`: `-dontwarn java.beans.*` and `-dontwarn javax.script.ScriptEngineFactory`, both from a transitive Rhino (`org.mozilla.javascript`) dependency statically referencing desktop-only JDK APIs that don't exist on Android but are never actually reached at runtime there. **Verification — four real builds, not just "the Gradle script parses":** `./gradlew :androidApp:assembleRelease` (FOSS, default) produced four real unsigned APKs (per-ABI + universal, R8-minified); `-PisFullBuild=true` produced the same with real Sentry on the classpath; `:wearApp:assembleRelease` produced a real release APK; `:desktopApp:packageDistributionForCurrentOS` produced a genuine, ~150 MB installable `SimpMusic-1.4.5.dmg`. `build_and_sign_apk.sh`'s env-var preconditions were verified to fail fast with a clear message when unset (no real keystore exists in this environment to test actual signing). Deferred, all disclosed: the `sentry{}` Gradle-plugin block and ProGuard-mapping auto-upload, Conveyor packaging (msix/AppImage/dmg-with-bundled-VLC, cross-OS-from-one-runner, code signing, auto-updates), the cross-OS `vlcSetupAll` CI native-bundling tasks, AboutLibraries wiring (its only consumer, the Credit screen, was itself deferred at Milestone 9), and `scripts/wrap-mac-dmg.sh`/`scripts/windows/install.bat`. The three CI workflows are real YAML (validated with `ruby -ryaml`) but unverified by an actual GitHub Actions run — they need real repo secrets (`BASE_64_SIGNING_KEY`, `KEY_STORE_PASSWORD`, `ALIAS`, `KEY_PASSWORD`, `SENTRY_DSN`, `SENTRY_AUTH_TOKEN`) that don't exist in this private repo, the same "real but unverified against live infrastructure" category as Milestone 8's Spotify/Discord auth.

**Milestone 9 status note — scoped subset, verified live:** `14-ui-screens.md`'s full screen list and `02-settings-and-preferences.md`'s ~100 settings are NOT all implemented — that's multiple weeks of upstream UI (HomeScreen alone is 1196 LOC upstream, SettingScreen 2637, NowPlayingScreen 2573). What's real and verified live on the emulator: `LibraryScreen` (liked songs/downloaded counts, local playlists list, create-playlist dialog), `LocalPlaylistScreen` (view + play), a `SettingsScreen` covering a representative real-persisted control from every category in `02` (playback/audio, SponsorBlock/privacy, AI translation, Discord, storage), and `LogInScreen`/`SpotifyLoginScreen`/`DiscordLoginScreen`/`SpotifyImportScreen` (YouTube + Spotify via a new `PlatformWebView` expect/actual cookie-capture seam — Android-real, Desktop-stub pending Milestone 10's embedded browser; Discord via direct token paste + `KizzyRPC.getUserInfo` verification). Found and fixed one real bug via live testing: `LocalPlaylistRepositoryImpl.getAllLocalPlaylists()`/`SongRepository.getLikedSongs()`/`getDownloadedSongs()` are one-shot fetches, not reactive Room queries — a newly created playlist never appeared in `LibraryScreen` until `LibraryViewModel` added an explicit `refreshTick` re-query after mutations. Deferred to later milestones: `AnalyticsScreen`, `NotificationScreen`, `MoodScreen`, `PodcastsScreen`, `MoreAlbumsScreen`, `CreditScreen`, `LibraryDynamicPlaylistScreen`, `FullscreenPlayer` (video), multi-account, full `NowPlayingScreen` (lyrics/canvas/queue-reorder/bottom-sheet — M7 built only controls+queue+seek), and the remaining settings controls. Spotify/Discord login flows are real implementations but unverified against live third-party auth (no test credentials in this environment).

**Milestone 6 status note:** `:media3`/`:media3-ui` (`CrossfadeExoPlayerAdapter`, `SimpleMediaService`, `SimpleMediaSessionCallback`, `DownloadUtils`/`MusicDownloadService`, `Media3ServiceModule`) and `:data`'s `MediaServiceHandlerImpl` are ported and compile clean; the DJ-crossfade DSP (`BiquadFilter`/`CrossfadeFilterAudioProcessor`) has real passing unit tests (`media3/src/test/.../BiquadFilterTest.kt`) verifying actual low-pass/high-pass attenuation. Discord Rich Presence calls in `MediaServiceHandlerImpl` are stubbed/no-op pending `:kizzy` (Milestone 8). `:data`'s `mediaHandlerModule` now really binds `MediaPlayerHandler` (`createMediaServiceHandler` expect/actual; android constructs `MediaServiceHandlerImpl`, jvm/ios throw until Milestones 10/never) — `Loader.kt` calls `loadMediaService()` *before* loading it so `MediaPlayerInterface`/`CacheRepository` (bound in `:media3`'s `Media3ServiceModule`) are ready for its `createdAtStart` singleton.

**Milestone 7 status note — verified live, not just compiled:** `:androidApp:assembleDebug` produces a real APK; it was installed on a Pixel 9 Pro emulator (API per `compileSdk 37`) and exercised end-to-end with screenshots at every step: Home feed loads real YouTube Music data, Search returns real live results, tapping a result starts real audio playback through `CrossfadeExoPlayerAdapter`, the `MiniPlayer` overlay appears and survives navigation across tabs, and expanding it shows `NowPlayingScreen` with a live-progressing seek bar, working transport controls, and a populated queue from the real "related songs" radio endpoint. No crashes in logcat across the whole session. One real bug found and fixed this way: `NowPlayingScreen`'s root container had no background, so the screen under it bled through — fixed by adding `Modifier.background(MaterialTheme.colorScheme.background)`. Scope is intentionally narrower than the full `16-viewmodels-and-state.md`/`14-ui-screens.md` spec: only `BaseViewModel`, a scoped-down `SharedViewModel` (no Canvas/lyrics-vote/AI/update-check/download/intents — each deferred to the milestone that builds that subsystem), and `Home`/`Search`/`Album`/`Artist`/`Playlist` VMs + screens exist; `LibraryScreen` is a placeholder; theme is plain `MaterialTheme` (no Material3 Expressive, Haze, kmpalette, liquid-glass, Compottie — all deferred to Milestone 9 polish). `MainActivity`/`SimpMusicApplication` are minimal (no widget/Auto/backup — Milestone 11). Also fixed: AGP/Kotlin in this toolchain treat the Compose Multiplatform `compose.*` dependency accessors and the Gradle `platform()` DSL function as `DEPRECATION_ERROR` inside `composeApp`'s build script specifically (not elsewhere) — worked around with `@file:Suppress("DEPRECATION_ERROR")` rather than guessing at unstable direct artifact coordinates (`org.jetbrains.compose.material3:material3` does not actually resolve at the pinned `composeMultiplatform` version).

**Milestone 8 status note:** `:spotify`/`:aiService`/`:lyricsService`/`:kizzy` ported from upstream `maxrave-dev/core` and compile clean across Android/JVM/iOS. `CommonRepositoryImpl`/`LyricsCanvasRepositoryImpl` (ported from upstream, which has them) and `SpotifyImportRepositoryImpl` (written fresh — upstream's `multiplatform` branch never implemented Spotify playlist import; no `getMyPlaylists`/`getPlaylist`/`getPlaylistTracks`/`getPublicPlaylist` existed on `SpotifyClient`/`Spotify`, no `playlist/` DTOs existed) are now bound in `:data`'s `RepositoryModule`. Added to the Spotify client per `08-service-spotify.md`'s exact spec (URLs/headers/DTOs): `SpotifyApiException`/`requireSuccess()`, `webApiHeaders()`, the `me/playlists`/`playlists/{id}`/`playlists/{id}/tracks` endpoints, and `getPublicPlaylist` (embed-page `__NEXT_DATA__` regex scrape). `DatabaseDao.insertLocalPlaylist` now returns the inserted row `Long` (was `Unit`) — needed so `SpotifyImportRepositoryImpl.createLocalPlaylist` can link imported songs to the new playlist; this is additive and doesn't break any existing caller. Discord Rich Presence in `MediaServiceHandlerImpl` (stubbed in M6) is now fully wired to real `DiscordRPC.updateSong`. Real unit tests: 7 passing `parsePlaylistId` cases (Spotify URI/URL/locale-segment/raw-id/invalid forms) in `data/src/commonTest`. Verified live: the full app (with all M8 `createdAtStart` Koin singletons — `Spotify()`, `AiClient()`, `SimpMusicLyricsClient()`, `CommonRepository`, `LyricsCanvasRepository`, `SpotifyImportRepository` — eagerly constructed at launch) installs and launches cleanly on the Pixel 9 Pro emulator with zero crashes and Home still loading real data. **Not** verified live (no test credentials available in this environment): Spotify login/import, Discord RPC presence, AI translation — these are real implementations per the docs' exact spec but unverified against live third-party auth. The `composeApp` UI for Spotify login/import, Discord login, and the lyrics view are explicitly **deferred to Milestone 9**, which already owns "YouTube/Spotify/Discord login screens" per the roadmap.

Start here: `reconstruction/README.md` → `reconstruction/RECONSTRUCTION-ROADMAP.md`. Work strictly bottom-up; don't jump ahead of the current milestone.

**App identity (post-rebrand, after all 13 milestones):** applicationId/namespace `com.zenithai.rtmusic`, app display name **RTMusic** (short label **RTM** where space is tight — Wear OS launcher, widget/notification small labels). The app-level entry-point classes/packages (`androidApp`, `composeApp`'s own UI/viewModel/DI code, `wearApp`, `desktopApp`) live under `com.zenithai.rtmusic.*`; `RTMusicApplication` is the Android `Application` class. The custom deep-link URI scheme is `rtmusic://` and the phone↔watch Wearable protocol paths are `/rtmusic/...` (`WearConstants`). **Library-internal packages were deliberately left unrenamed** (`com.maxrave.domain`/`com.maxrave.data`/`com.maxrave.media3`/`org.simpmusic.crashlytics`/`org.simpmusic.lyrics`/`com.my.kizzy`/etc.) — those aren't user-facing branding, and `org.simpmusic.*` is also the real upstream SimpMusic project's actual published Maven groupId for some of its services (`nowplayingcenter`, `gemini-kotlin`), not something to rename. The codebase's history (Milestones 0–13) was built and is documented under the original `com.maxrave.simpmusic`/"SimpMusic" identity — that lineage is intentionally preserved in the milestone notes below and isn't rewritten, both because this is a GPL-3.0 reconstruction of the real open-source SimpMusic project (attribution should stay) and because the notes reference reconstruction docs that still use that naming. The *very* original pre-Milestone-0 Android Studio template skeleton (before the SimpMusic reconstruction work began) happened to also use `com.zenithai.rtm` as its placeholder applicationId — the current `com.zenithai.rtmusic` is a deliberate fresh choice by the user, not a revert to that template.

**Module count discrepancy:** the docs say "21 modules" throughout, but the enumerated module map (README + doc 03 + doc 04) only ever lists **19** named modules. Built all 19.

**`core/` is plain local directories, NOT a git submodule.** The original project splits `common`/`domain`/`data`/services/media into a separate `maxrave-dev/core` repo consumed as a submodule; this reconstruction authors that code directly in-repo under `core/` instead (explicit decision — see `reconstruction/03-architecture.md` §3 for the upstream layout this mirrors in path only). Don't add a `.gitmodules` file or run submodule commands here.

**A real upstream source exists and is the most reliable spec for implementation detail.** `maxrave-dev/core`'s `multiplatform` branch is almost certainly what the reconstruction docs were generated from — it matches the documented KMP source-set layout file-for-file in `:common`/`:domain`/`:ktorExt`/`:kotlinYtmusicScraper`/`:data`. When a doc is vague or wrong, pull that branch (`gh api repos/maxrave-dev/core/tarball/multiplatform`, extract, diff) rather than guessing. It is itself a WIP branch with real bugs (see "Recurring upstream bugs" below) — port faithfully, then fix the bugs, don't blindly trust it either.

**Verification standard: real tests, not just compilation.** Every milestone so far has shipped at least one test that actually exercises the acceptance criterion — live network calls against YouTube Music (`LiveYouTubeVerification`, `DiSmokeTest`), not just "it builds." Keep this up; it's caught real bugs every time (org.json missing on JVM, a corrupted regex, wrong Resource field lookups in test assertions).

**Recurring upstream bugs found so far** (the `multiplatform` branch only ever got compiled/validated on Android — expect more of these in `:spotify`/`:aiService`/`:lyricsService`/`:kizzy`):
- `Dispatchers.IO` used directly in `commonMain` (not a true common API) — replace with `Dispatchers.Default`.
- `String.format(...)` / `Throwable.localizedMessage` / `java.security.MessageDigest` / `kotlin.reflect.full.*` used in `commonMain` — all JVM-only; need `expect`/`actual` or a KMP-safe equivalent.
- Room `@Database` missing `@ConstructedBy`/`RoomDatabaseConstructor` — required by Room KMP for non-Android targets; let Room's own KSP compiler generate the `actual`, don't hand-write it.
- A corrupted regex literal in `kotlinYtmusicScraper`'s `StringExt.kt` (literal `$\begin:math:display$` text baked into a raw string) — restored to the obviously-intended pattern.

---

## Process rules (ALWAYS follow these)

**At the end of every session that changes code, releases a version, or modifies architecture:**

1. **Update CLAUDE.md** — add the new feature/fix to the "Post-roadmap work" table, update the version, update any status notes that changed.
2. **Update memory** — run `update memory` or manually update the relevant files under `.claude/projects/.../memory/`. At minimum update `project_rtm_simpmusic.md` (current version, features) and `github_rtm_repo.md` (latest release tag).

These two steps are **not optional** — skipping them means the next session starts with stale context, which causes regressions and repeated debugging of already-solved problems.

---

## Build commands

```bash
# Android
./gradlew :androidApp:assembleDebug                             # FOSS debug
./gradlew :androidApp:assembleRelease                          # FOSS release (unsigned unless signing creds resolve)
./gradlew :androidApp:assembleRelease -PisFullBuild=true       # Full (real Sentry; needs SENTRY_* in local.properties)
KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=... ./build_and_sign_apk.sh --release --foss   # builds + zipalign + apksigner

# Desktop
./gradlew :desktopApp:run --no-configuration-cache
./gradlew :desktopApp:packageDistributionForCurrentOS --no-configuration-cache  # real installer (.dmg/.msi/.deb) via jpackage
# jpackage needs a JDK whose own bin/ has jpackage as the Gradle daemon's JAVA_HOME — the JBR
# bundled with Android Studio does NOT ship it; point JAVA_HOME at a full JDK 21 distribution.
# Conveyor (VLC-bundled cross-OS msix/dmg/AppImage) is deliberately not wired — see Milestone 13 note.

# Wear OS
./gradlew :wearApp:assembleRelease

# Tests
./gradlew test
./gradlew :androidApp:connectedAndroidTest

# Tooling
./gradlew Clean                                                # capital C
./gradlew assembleRelease -PenableComposeCompilerReports=true  # → build/compose_metrics/
```

**Verify with IDE diagnostics first, not full builds.** Use JetBrains MCP `getDiagnostics` / `get_file_problems` while coding; only run Gradle when explicitly required.

---

## Architecture

### The 21-module KMP graph

```
Apps:    :androidApp  :wearApp  :composeApp (KMP shared UI)  :desktopApp
Core:    :common  :domain  :data              (core/ is a git submodule)
Service: :ktorExt  :kotlinYtmusicScraper  :spotify  :aiService  :lyricsService  :kizzy
Media:   :media3  :media3-ui (Android/ExoPlayer)  :media-jvm  :media-jvm-ui (Desktop/VLCJ)
Crash:   :crashlytics (Sentry, Full build)  :crashlytics-empty (no-op, FOSS default)
```

`core/` is a **git submodule** (`github.com/maxrave-dev/core`). After cloning, always run `git submodule update --init --recursive`.

### Strict dependency rule

```
:composeApp → :domain → :data → :service/* → :common
```

Higher layers depend on lower; never the reverse. `:composeApp` reaches `:data` via `implementation(projects.data)` **only for Koin graph resolution** — UI code must only compile against `:domain` interfaces. Concrete classes from `:data` must never be imported in `:composeApp`.

### DI bootstrap (invariant for every platform)

Both Android and Desktop entry points must call:
```kotlin
startKoin { loadAllModules(); loadKoinModules(viewModelModule) }
```
`loadAllModules()` comes from `:data` (`com.maxrave.data.di.loader`). `viewModelModule` comes from `:composeApp/commonMain/.../di/ViewModelModule.kt`. DI is **Koin** (`koin-bom = "4.2.1"`) — not Hilt.

### Shared UI entry point

All shared UI lives in `:composeApp`. The root composable is:
```kotlin
// composeApp/src/commonMain/kotlin/com/zenithai/rtmusic/App.kt
@Composable
fun App(viewModel: SharedViewModel = koinInject()) { ... }
```
Platform entry points (`RTMusicApplication`/`MainActivity` on Android, `runDesktopApp()` on Desktop) boot Koin then compose `App()`.

### Platform abstraction

`expect`/`actual` declarations live under `composeApp/src/commonMain/.../expect/`. File-suffix convention: `Foo.android.kt` / `Foo.jvm.kt` / `Foo.ios.kt`. The media engine is swapped per-platform via `expect fun loadMediaService()` in `:data`.

---

## Key versions (single source of truth: `gradle/libs.versions.toml`)

| Dependency | Version |
|---|---|
| Kotlin | 2.3.21 |
| AGP | 9.1.1 |
| Compose Multiplatform | 1.11.0 |
| Koin BOM | 4.2.1 |
| Room | 2.8.4 |
| Ktor | 3.5.0 |
| Media3 (ExoPlayer) | 1.10.1 |
| VLCJ | 4.12.1 |
| BuildKonfig | 0.21.2 |
| Gradle wrapper | 9.3.1 |

---

## Build variants

- **FOSS (default):** No Sentry, `:crashlytics-empty`, empty `BuildKonfig.sentryDsn`. Required for F-Droid and the privacy promise.
- **Full:** `-PisFullBuild=true`; uses `:crashlytics` (real Sentry); reads `SENTRY_DSN`/`SENTRY_AUTH_TOKEN` from `local.properties`.

`isFullBuild` is read defensively (`try { extra["isFullBuild"] == "true" } catch { false }`), so absence means FOSS.

---

## Critical invariants ("do not forget")

1. **`core/` is plain local directories in this repo, NOT a git submodule** (deliberate deviation from the docs — see "What this repo is" above). No `.gitmodules`, no submodule init step.
2. **`enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`** must stay in `settings.gradle.kts` — all modules use `projects.xxx` accessors.
3. **nanojson force** in root `build.gradle.kts` `subprojects {}` — pins `com.github.TeamNewPipe:nanojson:c7a6c1c0...`. Removing it causes `NoSuchMethodError` at runtime (PipePipe vs Brave extractor fork conflict).
4. **protobuf-java exclude** in `:kotlinYtmusicScraper` — `configurations.all { exclude(group="com.google.protobuf", module="protobuf-java") }`. Removing it causes DEX duplicate-class failures.
5. **`vlc.setup` plugin belongs in `:composeApp`, NOT `:desktopApp`** — Conveyor's lazy `writeConveyorConfig` races with vlc-setup's eager task iteration.
6. **Plugin order in `:desktopApp`** — must be: `compose.multiplatform` → `conveyor` → `compose.compiler` → `kotlin.multiplatform`. Reordering breaks Conveyor.
7. **Config cache opt-out** — pass `--no-configuration-cache` for Conveyor tasks, `vlcSetup`/`vlcSetupAll`, and jpackage tasks.
8. **Four Kotlin experimental flags** are load-bearing in `:composeApp`: `-Xwhen-guards`, `-Xcontext-parameters`, `-Xmulti-dollar-interpolation`, `-Xexpect-actual-classes`.
9. **`CompileArtProfileTask { enabled = false }`** must appear in every KMP module (conflicts with AGP KMP library plugin).
10. **Room KSP** must be registered per-target in `:data`: `kspAndroid`, `kspJvm`, `kspIosArm64`, `kspIosSimulatorArm64`.
11. **Version is single-sourced** in `gradle/libs.versions.toml` (`version-name` / `version-code`). Android, Wear, Desktop, and `BuildKonfig` all read it — change in one place.
12. **`CleanSentryMetaTask`** in `:androidApp` deletes stray `sentry-debug-meta.properties` from FOSS builds — required for F-Droid compliance.
13. **Wear + phone share WearConstants** — `"/simpmusic/media/state"` path/key strings must be byte-identical between `wearApp` and `androidApp` or the DataLayer bridge silently no-ops.
14. **iOS targets are commented out** in `:composeApp` — the shared layer (`:common`/`:domain`/`:data`/services) ships iOS frameworks, but the app itself doesn't yet.
15. **`kotlin.jvm.target.validation.mode=IGNORE`** in `gradle.properties` — required because modules intentionally mix `JVM_17` and `JVM_21`.

---

## Milestone progress (RECONSTRUCTION-ROADMAP.md)

| # | Milestone | Status |
|---|---|---|
| 0 | Project skeleton + build wiring | ✅ done |
| 1 | `:common` | ✅ done |
| 2 | `:domain` (16 repo interfaces, entities, player/handler contracts, DataStoreManager) | ✅ done |
| 3 | `:ktorExt` + HTTP foundation | ✅ done |
| 4 | `:kotlinYtmusicScraper` | ✅ done |
| 5 | `:data` (Room + 12/16 repository impls + DI) | ✅ done — `CommonRepository`/`LyricsCanvasRepository`/`SpotifyImportRepository` deferred to M8 (need `:spotify`/`:aiService`/`:lyricsService`), `CacheRepository` deferred to M6/M10 (needs a real media-engine cache) |
| 6 | `:media3`/`:media3-ui` (Android playback) | ✅ done — DiscordRPC stub pending M8's `:kizzy`; full notification/Auto/crossfade-DJ-mode manual verification still pending real device test |
| 7 | Shared UI shell + first screens (`:composeApp`) | ✅ done — verified live on emulator (search → play → mini-player → now-playing + queue); scope narrowed to Home/Search/Album/Artist/Playlist, plain Material3 theme, Library placeholder (rest is M9) |
| 8 | Lyrics, Spotify, AI, Discord services | ✅ done — backend/data layer only; Spotify import/Discord login/lyrics UI screens deferred to M9; Spotify/Discord/AI live auth flows unverified (no test credentials) |
| 9 | Library, settings, accounts, full screens | ✅ done — scoped subset (see status note); most of `14-ui-screens.md`/`02-settings-and-preferences.md` deferred |
| 10 | Desktop app (`:media-jvm`, `:desktopApp`) | ✅ done — VLC loading verified via `lsof`, not a screenshot (blocked in this env); tray/mini-window/Conveyor/desktop-WebView deferred |
| 11 | Android platform extras (widget, Auto, backup) | ✅ done — verified live on emulator (deep link → navigation, widget receiver registered, WorkManager jobs ran); Auto in-car UX, file-picker backup-restore, per-app language, video-id deep links deferred |
| 12 | Wear OS companion | ✅ done — built fresh (no upstream module existed); verified visually live on a Wear OS arm64 emulator (real screenshot of the rendered UI); true phone↔watch device pairing not attempted (needs Android Studio's GUI pairing assistant) |
| 13 | Build variants, signing, CI, packaging | ✅ done — verified with 4 real builds (FOSS/Full APKs, Wear APK, desktop .dmg); Conveyor packaging, Sentry Gradle plugin upload, AboutLibraries deferred |

**Post-roadmap work:**

| Task | Version | Status |
|---|---|---|
| App rebrand: RTMusic / `com.zenithai.rtmusic` | — | ✅ done — app branding renamed throughout; deep-link scheme `rtmusic://`; Wear paths `/rtmusic/...`; library internals (`com.maxrave.*`, `org.simpmusic.*`) intentionally left unrenamed |
| Signed GitHub Release | v1.4.5 | ✅ done — 4 signed APKs at github.com/RTekaya/RTM/releases/tag/v1.4.5; keystore `rtmusic.jks` gitignored; secrets in `RELEASE_SECRETS.local.md` (gitignored, user runs `gh secret set`) |
| Firebase Analytics + Crashlytics | v1.4.5 | ✅ done — Firebase project `rtmusic-app`; 127 event constants; `AnalyticsTracker` expect/actual; all ViewModels + navigation + App.kt + RTMusicApplication + MainActivity instrumented; Firebase BOM in composeApp via `add("androidMainImplementation", platform(...))` at project level |
| Modern UI redesign | v1.5.0 | ✅ done — new RTMusic brand palette (#E8356D primary), custom typography, animated bottom nav, filled play button, MiniPlayer with progress bar, immersive NowPlayingScreen with blurred background, hero headers on Album/Artist/Playlist, grouped Settings cards, all 12 screens redesigned |
| Playlist editing + library auto-refresh | v1.5.1 | ✅ done — `LocalPlaylistScreen` now has edit mode (✏/✓ toggle): ▲/▼ reorder (persists via `changePositionOfSongInPlaylist` with full re-index), 🗑 delete (`removeTrackFromLocalPlaylist` + re-index), and a "+" Add song dialog (search via `SearchRepository`, add via `addTrackToLocalPlaylist`). `LocalPlaylistViewModel` now takes `SearchRepository` as a second constructor arg — update `ViewModelModule` accordingly. `LibraryScreen` uses `LifecycleEventEffect(ON_RESUME)` to refresh the list on every back-navigation, so Spotify imports show up immediately without a manual tab switch. `Resource` (from `com.maxrave.domain.utils`) has only `Success`/`Error` — no `Loading` subclass (unlike `LocalResource`) — do not add an `is Resource.Loading` branch or it won't compile. |
| Spotify-like redesign | v1.5.2 | ✅ done — complete UI overhaul inspired by Spotify's design language: `Color.kt` updated to `#121212` background + `#282828` card surface (Spotify-exact); `HomeScreen` now shows "Good morning/evening" greeting + 2-column quick-picks grid from first homeItem section; `SearchScreen` shows colored genre tiles grid (10 genres, 2-col) when query empty; `LibraryScreen` adds FilterChip row (Playlists/Albums/Artists/Downloaded), "Your library" header, unified `LibraryRow` slot; `MiniPlayer` is now a floating rounded card (`RoundedCornerShape(12dp)`) with `surfaceContainerHigh` bg; `NowPlayingScreen` uses solid dark background (no artwork blur), "PLAYING FROM LIBRARY" header, bold title, white slider thumb; `AppBottomNavigationBar` simplified (no pill indicator, white when active, `#B3B3B3` when inactive, label updated to "Your library"); new `expect fun currentHour(): Int` with `Calendar.getInstance()` actual on Android+JVM (avoids kotlinx-datetime classpath issues in commonMain). |
| App icon + navigation back | v1.5.3 | ✅ done — custom RTMusic launcher icon (music note + equalizer bars on dark background, adaptive icon for API 26+ + PNG fallbacks for all densities via Python-generated assets); back navigation fixed on all screens: `PlatformBackHandler` expect/actual (`BackHandler` on Android, no-op on Desktop) added to `App.kt` so system back dismisses the NowPlayingScreen overlay; visual back arrow (`Icons.Filled.ArrowBack`) added to AlbumScreen/ArtistScreen/PlaylistScreen/LocalPlaylistScreen/SettingsScreen via new `onNavigateBack` callback wired to `navController.popBackStack()` in `AppNavigationGraph`. |
| Delete playlist from Library | v1.5.4 | ✅ done — `LibraryViewModel.deletePlaylist(id)` already existed (wired to `LocalPlaylistRepository.deleteLocalPlaylist` + `refresh()`) but had no UI entry point. Added a ⋮ `MoreVert` icon button to each `PlaylistRow` in `LibraryScreen` opening a `DropdownMenu` with a "Delete playlist" item (red), which triggers an `AlertDialog` confirmation before calling `deletePlaylist`. Confirmation state is a single `playlistToDelete: Long?` hoisted to `LibraryScreen` (not per-row), so only one confirmation dialog can be open at a time. |
| NowPlayingScreen layout fix — controls always visible | v1.5.5 | ✅ done — the previous `NowPlayingScreen` stacked a full-width square artwork (`fillMaxWidth().aspectRatio(1f)`) plus an inline `Up next` `LazyColumn` inside a **non-scrolling** `Column`, so on normal phone heights the slider + transport buttons (shuffle/prev/play/next/repeat) were pushed below the fold and looked "missing". Rebuilt the layout: top bar → **flexible middle area (`Modifier.weight(1f)`)** → **fixed controls block** (title+like, slider, times, `PlayerControlLayout`) that is always on screen. Artwork is sized in a `BoxWithConstraints` as a centered square = `minOf(maxWidth, maxHeight)`, so it shrinks to fit and can never push the controls off-screen. The inline queue list was replaced by a **queue toggle** (top-right `Icons.Filled.LibraryMusic`, tinted primary when active) that swaps the middle area between artwork and the `Up next` list. Added `windowInsetsPadding(WindowInsets.systemBars)` so controls clear the gesture nav bar. Design confirmed against the Claude Design System (mobile mockup) before implementing; verified with `:composeApp:compileCommonMainKotlinMetadata` (clean). |
| NowPlayingScreen — real root cause: invisible icons | v1.5.6 | ✅ done — the v1.5.5 layout fix did **not** solve it: user reported buttons still totally invisible. **Actual root cause:** `NowPlayingScreen` is rendered as a full-screen overlay that is a **sibling of the `Scaffold`, OUTSIDE any `Surface`** (see `App.kt`'s root `Box`). In Material3, with no `Surface` ancestor, `LocalContentColor` defaults to **black** — and the shared `PlayerControlLayout` tinted prev/next/shuffle/repeat with `LocalContentColor`, so they rendered black-on-`#121212` (invisible); only the pink play circle and the explicitly-colored title showed. Fix: rebuilt the screen from scratch wrapping everything in a `Surface(color = background, contentColor = onSurface)` and **forcing an explicit `tint`/`color` on every icon and text** (never relying on ambient `LocalContentColor`). Also inlined the transport controls (dropped the `PlayerControlLayout` dependency here) with larger targets: 68dp play circle, 38dp prev/next, 24dp shuffle/repeat, accent when active / `onSurfaceVariant` when off. Lesson: for any composable shown outside a `Surface`, set `contentColor` explicitly or icons go black in dark themes. Verified with `:composeApp:compileCommonMainKotlinMetadata` (clean). |
| Empty queue / dead "next" on mobile networks — HTTP timeout + retry | v1.5.7 | ✅ done — user reported the Up-next queue stayed empty and the next button did nothing on 4G (both single-song and album/playlist, not logged in). Reproduced live on the emulator: the whole chain (getRelated → `youTube.next()` → 50-track radio → queue → next) works perfectly on a normal connection (verified with a real Havana→Señorita advance + full Up-next list screenshot), and `youTube.next()` passes a live jvmTest. **Root cause found by throttling the emulator network** (`adb emu network speed edge` / `delay umts`): the InnerTube API calls that build the queue (`next`/`browse`/`search`) fail with "Socket timeout has expired" because **no `HttpTimeout` plugin was installed** on the Ktor client (`Ytmusic.createClient()`), so the engine's default (~10s OkHttp read timeout) was used — enough for the audio stream (progressive from googlevideo CDN) but too short for the larger `next` response on a congested mobile link. With no retry anywhere, a single failure left the queue empty forever. **Fix (two parts):** (1) `install(HttpTimeout){ request/connect/socket = 30_000 }` in `Ytmusic.createClient()` — confirmed active (error text changed to `request_timeout=30000 ms`); (2) retry-with-backoff (3 attempts, `delay(1000*attempt)`) in `SongRepositoryImpl.getRelatedData()`. Regression-tested: queue still populates normally on a full-speed connection. Also added a `nextReturnsRadioQueue` live test to `LiveYouTubeVerification`. |

---

## Reconstruction reference docs

All subsystem specs live in `reconstruction/`. Key files:

| File | What it covers |
|---|---|
| `RECONSTRUCTION-ROADMAP.md` | Phased build plan (milestones + acceptance criteria) |
| `BOOTSTRAP-PROMPT.md` | Paste into a fresh Claude session to begin the rebuild |
| `00-overview.md` | Vision, four app surfaces, boot sequences |
| `03-architecture.md` | Full 21-module graph, KMP targets, expect/actual layout |
| `04-build-and-tooling.md` | Version catalog, all build.gradle.kts details, CI, Conveyor, VLC bundling |
| `05-domain-layer.md` | 16 repository interfaces, domain models, player contracts |
| `06-data-layer.md` | Room DB + DAO, repository impls, DataStore, paging |
| `07-service-ytmusic.md` | YouTube Music InnerTube scraper + stream extraction |
| `16-viewmodels-and-state.md` | SharedViewModel, all feature VMs, StateFlow conventions |
| `17-navigation.md` | Type-safe navigation destinations + deep links |
| `18-di-koin.md` | Full Koin module graph + startup wiring |
