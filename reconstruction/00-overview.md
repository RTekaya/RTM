# 00 — Project Overview & Vision

> **Reconstruction-grade documentation.** This is the entry-point conceptual document for rebuilding SimpMusic. It describes *what the app is*, *which platforms it targets*, *how the 21 Gradle modules fit together*, *the strict clean-architecture dependency rule*, and *how each app entry point boots the shared `:composeApp` UI*. Per-feature detail (player, scraper, lyrics, DI internals, DB schema, etc.) lives in the sibling docs `01-*` onward — this file deliberately stays at the "altitude" of the whole system.

---

## 1. What SimpMusic Is

**SimpMusic** is a **FOSS (Free & Open-Source Software) YouTube Music client** built with **Compose Multiplatform**. It streams music and video from **YouTube Music / YouTube** by parsing their *publicly available* hidden web APIs (the same data a logged-in browser sees), rendering them in a custom Material 3 (expressive) UI, with no ads and background playback.

- **Package / application id**: `com.maxrave.simpmusic`
- **Language**: Kotlin (KMP), `kotlin = "2.3.21"`
- **UI**: Jetpack Compose / Compose Multiplatform (`composeMultiplatform = "1.11.0"`), Material3 expressive (`material3-expressive = "1.5.0-alpha20"`, multiplatform M3 `1.10.0-alpha05`)
- **Architecture**: Clean Architecture + MVVM
- **DI**: **Koin** (`koin-bom = "4.2.1"`) — *not* Hilt
- **Build**: Gradle Kotlin DSL, version catalog at `gradle/libs.versions.toml`
- **Version**: `version-name = "1.4.5"`, `version-code = "57"` (single source of truth in the catalog; both apps and `BuildKonfig` read these)
- **License**: **GPL-3.0-or-later** (root `LICENSE`)
- **Maintainer**: maxrave-dev; legal/CoC contact `ndtminh2608@gmail.com`

### Value proposition (the "vision")
A single Kotlin codebase that gives a free, ad-free, privacy-respecting, *power-user* YouTube Music experience across **Android, Desktop (Windows/macOS/Linux), Wear OS**, with an **iOS target wired but currently disabled**. It layers many third-party data sources on top of YouTube to surpass the official client: Spotify Canvas + lyrics, SponsorBlock, ReturnYouTubeDislike, LRCLIB/SimpMusic/BetterLyrics synced lyrics with AI translation, AI song suggestions, Discord Rich Presence, local Last.fm-style scrobbling, charts, Android Auto, crossfade, sleep timer, and offline caching.

### Major capabilities (high level — detail in `01-features`)
- Stream YouTube Music / YouTube audio (up to 256 kbps for Premium accounts) and 1080p video with subtitles, free + background + no ads.
- Browse Home, Charts, Podcasts, Moods & Genres from YouTube Music data.
- Universal search across YouTube.
- Library: liked songs, downloaded songs, local + YouTube-synced playlists, followed artists, recently played.
- **Multi-YouTube-account** login + cookie management; optional "Send back to Google" (history/scrobble) for better recommendations.
- **Spotify** integration: Canvas (looping video art) and lyrics (requires Spotify login).
- **Lyrics**: SimpMusic Lyrics (primary), LRCLIB, BetterLyrics, YouTube Transcript; AI translation via user-supplied OpenAI/Gemini key.
- **AI song suggestions** (user OpenAI/Gemini key).
- **SponsorBlock** (skip sponsor segments) + **ReturnYouTubeDislike** (vote counts).
- **Crossfade**: DJ-style (Android, ExoPlayer crossfade adapter) / dual-player VLCJ (Desktop).
- Notifications from followed artists; sleep timer; local scrobble; Discord Rich Presence; Android Auto; home-screen Glance widget; Wear OS remote control.
- Caching + offline playback; auto-backup of the local DB.
- In-app update check (GitHub releases), deep links, share-intent handling.

### Legal posture (must be preserved in any rebuild)
The README's **Legal Disclaimer & Terms of Use** frames the app as: 100% free, open-source, strictly non-commercial; a "specialized third-party browser" that parses public YouTube/YT-Music content (analogous to a browser + ad-blocker); does **not host any media** (all media stays on Google/YouTube servers); encourages YouTube Premium to support creators. Because no media is hosted, the project cannot process DMCA takedowns for audio/video. Privacy: **no trackers / no third-party data collection in the FOSS build**. The optional "Send back to Google" feature uses YouTube's own Tracking API to send listening history *to Google* (not to SimpMusic). The **Full** build adds **Sentry** crash reporting; the **FOSS** build has none.

---

## 2. The Four (Five) App Surfaces

SimpMusic ships **four runnable apps** plus a **wired-but-disabled iOS target**. All UI logic for the three "full" clients (Android phone/tablet/Auto, Desktop, iOS) lives in the shared `:composeApp` KMP module; the per-platform app modules are thin launchers.

| Surface | Gradle module | Source set used | Entry point | Status |
|---|---|---|---|---|
| **Android** (phone, tablet, Android Auto, Glance widget) | `:androidApp` | `composeApp/androidMain` | `SimpMusicApplication` + `MainActivity` | Primary, shipping (F-Droid, IzzyOnDroid, GitHub) |
| **Desktop** (Windows `.msix`, macOS `.dmg`, Linux `.AppImage`) | `:desktopApp` | `composeApp/jvmMain` | `desktopApp/.../Main.kt` → `runDesktopApp()` | Shipping |
| **Wear OS** companion | `:wearApp` | *own* sources (NOT composeApp) | `WearApplication` + `WearMainActivity` | Shipping companion |
| **iOS** | (none yet) | `composeApp/iosMain` | `MainViewController()` | Code present, targets **commented out** in `composeApp/build.gradle.kts` |

### 2.1 Shared `:composeApp` — the heart
`:composeApp` is a **Kotlin Multiplatform library** (`com.android.kotlin.multiplatform.library` + `org.jetbrains.kotlin.multiplatform` + `org.jetbrains.compose`). It owns all shared UI, ViewModels, navigation, DI wiring for ViewModels, and `expect`/`actual` platform abstractions. Its single shared composable root is `App()`:

```kotlin
// composeApp/src/commonMain/kotlin/com/maxrave/simpmusic/App.kt
@Composable
fun App(viewModel: SharedViewModel = koinInject()) { ... }
```

`App()` builds the whole UI: an `AppTheme { Scaffold { ... } }` with an adaptive layout (phone bottom nav vs tablet navigation rail, decided by `currentWindowAdaptiveInfo().windowSizeClass`), a `MiniPlayer`, the `AppNavigationGraph` (typed Navigation-Compose graph), the `NowPlayingScreen`, and global dialogs (sleep-timer-done, update-available, notification-permission). It also consumes the **deep-link intent** flow from `SharedViewModel` (`viewModel.intent`) and routes `simpmusic://`, `https://simpmusic.org/app/...`, and `youtube.com` / `youtu.be` URLs to watch/playlist/album/channel destinations.

`getPlatform()` is the runtime platform switch (`expect fun getPlatform(): Platform`), with actuals:
- `androidMain` → `Platform.Android`
- `jvmMain` → `Platform.Desktop`
- `iosMain` → `Platform.iOS`

```kotlin
sealed class Platform {
    object Android; object iOS; object Desktop
    fun osName(): String = when (this) {
        Android -> "android"; iOS -> "iOS"
        Desktop -> System.getProperty("os.name") ?: "jvm"
    }
}
```

`App.kt` uses it for small per-platform tweaks (e.g. tablet mini-player sizing differs Android vs Desktop). Larger platform differences use `expect`/`actual` in `composeApp/src/commonMain/.../expect/` (Orientation, CopyToClipboard, OpenUrl, FolderPath, ToggleMiniPlayer, and `expect/ui/`: MediaPlayerView, LiquidGlass, Scrollbar, Bitmap, PhotoPicker, Cookies, FilePicker, OpenEq).

### 2.2 Android (`:androidApp`)
- **`SimpMusicApplication : Application(), KoinComponent, SingletonImageLoader.Factory`** — boots everything in `onCreate()`:
  1. `AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_YES)` (app is dark-themed).
  2. `configCrashlytics(this, BuildKonfig.sentryDsn)` — Sentry in Full build, no-op in FOSS (empty DSN).
  3. **Koin startup**: `startKoin { androidLogger(); androidContext(this); loadAllModules(); loadKoinModules(viewModelModule) }`. `loadAllModules()` comes from `:data` (`com.maxrave.data.di.loader.loadAllModules`) and wires database + repository + media-handler + media-service modules. `viewModelModule` comes from `:composeApp`.
  4. `WearBridgeManager(this).start()` — phone↔watch sync over Play Services Wearable DataLayer.
  5. `WorkManager.initialize(...)` (manual init; the default `WorkManagerInitializer` startup provider is removed in the manifest).
  6. `AutoBackupScheduler(this, dataStoreManager).observeAndSchedule()` — periodic DB backup via WorkManager.
  7. `CaocConfig` (CustomActivityOnCrash) → restart into `MainActivity` on crash.
  8. Reflection hack: bump `CursorWindow.sCursorWindowSize` to **100 MB** (large SQLite rows for playlists).
  9. `AppContext.set(applicationContext)` for cmptoast.
  - `newImageLoader()` builds a Coil3 `ImageLoader` with OkHttp fetcher + 512 MB disk cache in the temp dir + crossfade.
- **`MainActivity`** — single `ComponentActivity` hosting `App()`; `launchMode="singleTask"`, supports picture-in-picture, handles all deep-link / share intents (forwarded to `SharedViewModel.setIntent`).
- Android-only extras live in `androidApp/src/main/java/...`: Glance home widget (`ui/widget/MainAppWidget`, `AppWidgetReceiver`), auto-backup worker, artist-notification worker, and the Wear bridge (`wear/WearBridgeManager`, `WearCommandListenerService`, `WearConstants`).
- **Media services** (declared in manifest, implemented in `:media3`): `com.maxrave.media3.service.SimpleMediaService` (foreground `mediaPlayback`, also the Android Auto `MediaLibraryService` / `MediaBrowserService`) and `MusicDownloadService` (foreground `dataSync`).
- `:androidApp` depends on `projects.composeApp` + `projects.data` (it is the *only* app allowed to touch `:data` directly, for the media service wiring) and on `:crashlytics` (Full) or `:crashlytics-empty` (FOSS).

### 2.3 Desktop (`:desktopApp`)
- `desktopApp/src/jvmMain/.../Main.kt` is a **thin stub**: `fun main(args) = runDesktopApp(args)`.
- The real launcher `runDesktopApp(args: Array<String>)` lives in **`composeApp/src/jvmMain/.../DesktopApp.kt`** (exposed publicly so the shared module can still be run standalone in dev). It:
  1. Installs `CrashDialog` (Swing dialog for uncaught exceptions).
  2. Sets Compose Swing interop system properties.
  3. Wires **deep links**: macOS via `java.awt.Desktop.setOpenURIHandler` (Apple Events); Windows/Linux via the first CLI arg (`simpmusic://` / `http(s)://`). Routes through `DesktopDeepLinkHandler` → `SharedViewModel.setIntent`.
  4. **Koin startup**: `startKoin { loadAllModules(); loadKoinModules(viewModelModule) }`.
  5. Loads language from `DataStoreManager` and calls `changeLanguageNative(...)`.
  6. `VersionManager.initialize()`; conditional `Sentry.init` (only if `BuildKonfig.sentryDsn` non-empty → Full build).
  7. Wires `MediaPlayerHandler.showToast` / `pushPlayerError` to cmptoast + Sentry.
  8. `WindowsProtocolRegistrar.register()` — registers `simpmusic://` in HKCU (no admin).
  9. Update check via `SharedViewModel.checkForUpdate()`.
  10. `application { ... }` Compose window: single-instance guard (`SingleInstanceManager`), system **Tray** (open / mini-player toggle / quit), a custom undecorated+transparent rounded window with `CustomTitleBar`, a per-window Coil `ImageLoader`, then `App()` + `ToastHost()`. A **VM-detection** probe (`Get-CimInstance` / `wmic` for Parallels/VirtualBox/VMware/etc.) falls back to a normal decorated window because transparent Compose windows don't render on VM GPU drivers.
  11. Optional separate **`MiniPlayerWindow`** when `MiniPlayerManager.isOpen`.
- Packaging is **Conveyor** (`conveyor.conf` + `desktopApp/build.gradle.kts`): macOS `.dmg`, Windows `.msix`+`.appinstaller`+`.exe`, Linux `.AppImage`. Auto-update is **off** (`updates = none`). OSS Conveyor tier is unlocked by `app.vcs-url` pointing at the public repo (requires a "Packaged with Conveyor" badge — supplied by the generated download site).
- **VLC natives**: Desktop playback uses VLCJ (`:media-jvm`). Native libs are fetched/extracted by the `vlc-setup` plugin into `vlc-natives/{linux-x64,macos-arm64,macos-x64,windows-x64,windows-arm64}/`. `vlcSetup` (host-OS) and the custom `vlcSetupAll` (cross-OS CI) tasks live in `composeApp/build.gradle.kts` and require `--no-configuration-cache`.

### 2.4 Wear OS (`:wearApp`)
A **standalone** Android (Wear) app — it does **not** use `:composeApp`. Built with `androidx.wear.compose` (material/foundation/navigation), `play-services-wearable`, Coil for artwork. `minSdk = 30`, same `applicationId`/version as phone.
- `WearApplication`, `WearMainActivity` (hosts `WearApp(viewModel)`), `WearMediaViewModel`, `WearListenerService`, `ui/MediaControlScreen`.
- Talks to the phone over the **Wearable DataLayer**. Constants in `wear/WearConstants.kt`: a state path `"/simpmusic/media/state"` (with keys `title`, `artist`, `artwork`, `is_playing`, `position`, `duration`, `shuffle`, `repeat`, `ts`) and command paths `"/simpmusic/cmd/{toggle,play,pause,next,prev,seek}"`. The phone side mirrors these in `androidApp/.../wear/WearConstants.kt` and serves them via `WearBridgeManager` + `WearCommandListenerService`.

### 2.5 iOS (target intent)
`composeApp/src/iosMain` already contains `MainViewController() = ComposeUIViewController { App() }`, `Platform.ios.kt` (`getPlatform() = Platform.iOS`), and an `expect/ToggleMiniPlayer.ios.kt`. The `iosArm64()` / `iosSimulatorArm64()` targets are **commented out** in `composeApp/build.gradle.kts` (lines ~51–59). The `:data` module *does* ship iOS source sets (`iosMain`, `iosArm64Main`, `iosSimulatorArm64Main`, `iosX64Main` with per-target `Loader.ios*.kt`), and `ktor-client-darwin` is in the catalog — so the data layer is iOS-ready but the UI target is parked. **Intent**: a future native iOS app reusing the entire shared stack.

---

## 3. Module Map (21 Gradle modules)

`settings.gradle.kts` includes 21 projects. `core/` is a **git submodule** (`github.com/maxrave-dev/core`, see `.gitmodules`); `settings.gradle.kts` re-points the include names to physical paths under `core/`, `core/service/`, `core/media/` (and tolerates a sibling-checkout layout `../core`).

```
Apps
  :androidApp   androidApp/          Android launcher (Application + Activity, widget, wear bridge, media services wired)
  :wearApp      wearApp/             Wear OS companion (standalone, own UI)
  :composeApp   composeApp/          SHARED KMP UI: App(), ViewModels, navigation, DI(viewModel), expect/actual
  :desktopApp   desktopApp/          Desktop JVM launcher stub + Conveyor packaging config

Core  (core/ = git submodule)
  :common       core/common          Utilities, extensions, constants, Logger
  :domain       core/domain          Use cases, domain models, repository INTERFACES, managers (DataStoreManager), mediaservice handler interfaces
  :data         core/data            Repository IMPLs, Room DB, data sources, Koin loader (loadAllModules)

Service  (core/service)
  :ktorExt                 ktorExt/                Shared Ktor client utilities
  :kotlinYtmusicScraper    kotlinYtmusicScraper/   YouTube Music hidden-API scraper (the data engine)
  :spotify                 spotify/                Spotify Canvas + lyrics
  :aiService               aiService/              OpenAI / Gemini integration (suggestions, lyrics translation)
  :lyricsService           lyricsService/          LRCLIB, SimpMusic Lyrics, BetterLyrics
  :kizzy                   kizzy/                  Discord Rich Presence

Media  (core/media)
  :media3       media3/         ExoPlayer adapter + Android media services (SimpleMediaService, MusicDownloadService, CrossfadeExoPlayerAdapter)
  :media3-ui    media3-ui/      Media3 Compose UI primitives (Android)
  :media-jvm    media-jvm/      VLCJ player adapter (Desktop, dual-player crossfade)
  :media-jvm-ui media-jvm-ui/   Desktop media UI primitives

Crash
  :crashlytics        crashlytics/        Sentry wrapper — used in FULL build only
  :crashlytics-empty  crashlytics-empty/  No-op stub — used in FOSS build (default)
```

`enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")` is on, so build files reference modules as `projects.composeApp`, `projects.media3Ui`, `projects.mediaJvmUi`, etc.

---

## 4. Clean Architecture & the Dependency Rule

**Strict, one-directional dependency flow:**

```
:composeApp  →  :domain  →  :data  →  :service/*  →  :common
   (UI)        (interfaces) (impls)   (sources)     (utils)
```

- **Higher layers depend on lower layers; never the reverse.**
- **`:composeApp` does NOT import `:data` directly for business logic.** It talks to the data layer *only through `:domain` interfaces* (repository interfaces + `DataStoreManager` + mediaservice handler interfaces). In `composeApp/build.gradle.kts`: `api(projects.common)`, `api(projects.domain)`, but only `implementation(projects.data)` — and that `:data` dependency exists for **DI graph completeness** (so Koin can resolve impls registered by `:data`'s modules at app start), not for UI code to call concrete classes.
- **`:domain`** holds the contracts the UI programs against:
  - Repository interfaces (`core/domain/.../repository/`): `AccountRepository`, `AlbumRepository`, `AnalyticsRepository`, `ArtistRepository`, `CacheRepository`, `CommonRepository`, `HomeRepository`, `LocalPlaylistRepository`, `LyricsCanvasRepository`, `PlaylistRepository`, `PodcastRepository`, `SearchRepository`, `SongRepository`, `SpotifyImportRepository`, `StreamRepository`, `UpdateRepository`.
  - Managers: `DataStoreManager` (preferences/settings; exposes typed constants like `Values.TRUE`/`FALSE`).
  - Mediaservice handler interfaces under `domain/.../mediaservice/` (e.g. `MediaPlayerHandler`, `ToastType`) — implemented per-platform in `:media3` / `:media-jvm` and bound via Koin.
  - Domain data models under `domain/.../data/` (e.g. `player.GenericMediaItem`).
- **`:data`** provides the implementations and the **Koin loader**:
  ```kotlin
  // core/data/.../di/loader/Loader.kt
  fun loadAllModules() {
      loadKoinModules(listOf(databaseModule, repositoryModule))
      loadKoinModules(mediaHandlerModule)
      loadMediaService()            // expect/actual per platform
  }
  expect fun loadMediaService()
  ```
  `loadMediaService()` has `actual`s in `data/androidMain` (binds `:media3` ExoPlayer service handler) and `data/jvmMain` (binds `:media-jvm` VLCJ handler), plus iOS actuals.
- **`:service/*`** are the concrete data sources (`kotlinYtmusicScraper` is the YouTube engine; `spotify`, `lyricsService`, `aiService`, `kizzy` add features; `ktorExt` is shared Ktor plumbing). They depend only on `:common`.
- **`:common`** is the leaf: pure utilities, extension functions, constants, and `com.maxrave.logger.Logger`.

**DI is the seam.** Concrete implementations never leak upward as types; they are *bound to interfaces* inside Koin modules contributed by `:data` (`databaseModule`, `repositoryModule`, `mediaHandlerModule`, media-service module) and the ViewModel layer from `:composeApp` (`viewModelModule`). The UI resolves everything via `koinInject()` / Koin `viewModel { }`.

### ViewModel layer (in `:composeApp`)
`composeApp/.../viewModel/` holds one ViewModel per feature: `SharedViewModel` (app-wide singleton: now-playing state, sleep timer, intents, update check, toasts), `HomeViewModel`, `SearchViewModel`, `LibraryViewModel`, `LocalPlaylistViewModel`, `LibraryDynamicPlaylistViewModel`, `AlbumViewModel`, `ArtistViewModel`, `PlaylistViewModel`, `PodcastViewModel`, `MoodViewModel`, `MoreAlbumsViewModel`, `NotificationViewModel`, `NowPlayingBottomSheetViewModel`, `RecentlySongsViewModel`, `AnalyticsViewModel`, `LogInViewModel`, `SpotifyImportViewModel` (+ `SpotifyImportUiState`), `SettingsViewModel`. They are registered in `di/ViewModelModule.kt` (`SharedViewModel` and `SearchViewModel` are `single` — long-lived; the rest are Koin `viewModel { }`). Platform overrides use `.jvm.kt`/`.android.kt` suffixes (e.g. `SettingsViewModel.jvm.kt`).

### UI layer (in `:composeApp/commonMain/.../ui/`)
- `navigation/` — typed `destination/` routes + per-area `graph/` builders (`AppNavigationGraph`, `HomeScreenGraph`, `LibraryScreenGraph`, `ListScreenGraph`, `LoginScreenGraph`) using Navigation-Compose (`org.jetbrains.androidx.navigation`).
- `screen/` — `home/` (HomeScreen, MoodScreen, NotificationScreen, RecentlySongsScreen, SettingScreen, analytics/), `library/` (LibraryScreen, LocalPlaylistScreen, LibraryDynamicPlaylistScreen), `other/` (Album, Artist, Playlist, Podcasts, Search, MoreAlbums, Credit), `player/` (NowPlayingScreen, FullscreenPlayer, ArtworkPagerLogic), and `MiniPlayer.kt`.
- `component/`, `theme/` (`AppTheme`, `typo()`, `fontFamily()`), plus `pagination/` (Paging 3), `extension/`, `utils/` (`VersionManager`), and `expect/`.

---

## 5. Build Variants, Flags & Wiring (system-wide)

- **FOSS (default)** vs **Full**: toggled by Gradle property `-PisFullBuild=true`. Both `androidApp/build.gradle.kts` and `composeApp/build.gradle.kts` read `extra["isFullBuild"] == "true"`.
  - FOSS → `:crashlytics-empty` (no-op), empty `BuildKonfig.sentryDsn`, no Sentry symbol upload. Android: `:androidApp` flavor logic ignores Sentry; a `CleanSentryMetaTask` deletes any stray `sentry-debug-meta.properties`.
  - Full → `:crashlytics` (Sentry), `SENTRY_DSN` + `SENTRY_AUTH_TOKEN` read from `local.properties`, ProGuard mapping uploaded.
- **`BuildKonfig`** (`com.codingfeline.buildkonfig`, generated as `com.maxrave.simpmusic.BuildKonfig`): fields `versionName` (STRING), `versionCode` (INT), `sentryDsn` (STRING). Read at runtime by `SimpMusicApplication` (Android) and `runDesktopApp()` (Desktop). `generateBuildKonfig` is wired as an input to AGP `prepare*ArtProfile` tasks (Gradle 9 strict-dependency requirement).
- **Android** (`:androidApp`): `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`, Java 21, core-library desugaring on, ABI splits (`armeabi-v7a`, `arm64-v8a`, `x86_64`) + universal APK, view binding + Compose + buildConfig, ~28-locale `localeFilters`, release signing from `simpmusic.jks` (passwords via `local.properties` or env). `assembleDebug` = FOSS debug (id suffix `.dev`).
- **Wear** (`:wearApp`): `compileSdk = 37`, `minSdk = 30`, Java 21, Compose on.
- **Kotlin compiler flags** (composeApp): `-Xwhen-guards`, `-Xcontext-parameters`, `-Xmulti-dollar-interpolation`, `-Xexpect-actual-classes`. Android KMP target uses `JvmTarget.JVM_17`.
- **Gradle properties**: `org.gradle.unsafe.configuration-cache=true` (most tasks; **Conveyor + `vlcSetup` need `--no-configuration-cache`**), `ksp.useKSP2=true`, `android.enableJetifier=true`, `android.nonTransitiveRClass=true`, JVM `-Xmx5120m -XX:+UseParallelGC`.
- **Repositories** (`settings.gradle.kts`): google, mavenCentral, gradlePluginPortal, jitpack, Sonatype snapshots, jogamp (JNA/native), and a `bravepipeproject` maven for the Brave/PipePipe extractors. `RepositoriesMode.FAIL_ON_PROJECT_REPOS`.
- **Root build.gradle.kts gotcha**: a global `resolutionStrategy.force("com.github.TeamNewPipe:nanojson:c7a6c1c0...")` resolves a NoSuchMethodError between PipePipe's and Brave's NewPipe forks (both depend on `nanojson` at different commits). Keep this — removing it breaks streaming fallback at runtime.
- **`aboutlibraries`** plugin generates `composeApp/src/commonMain/composeResources/files/aboutlibraries.json` (license attributions surfaced in the Credit screen).
- **Plugins available at root** (`build.gradle.kts`, all `apply false`): android application/library/lint, kotlin multiplatform/jvm/serialization/parcelize, KSP, Room, compose compiler/multiplatform, aboutlibraries (+multiplatform), sentry-gradle, buildkonfig, osdetector, conveyor. The Android KMP library plugin (`com.android.kotlin.multiplatform.library`) is what makes `:composeApp` produce an AAR for `:androidApp`.

---

## 6. Boot Sequences (side-by-side)

**Android**: `SimpMusicApplication.onCreate()` → night mode → `configCrashlytics` → `startKoin { loadAllModules(); loadKoinModules(viewModelModule) }` → Wear bridge → WorkManager → auto-backup → CAOC → CursorWindow hack → Coil loader. Then `MainActivity` `setContent { App() }`, forwards intents to `SharedViewModel`.

**Desktop**: `Main.main()` → `runDesktopApp()` → CrashDialog → Compose Swing props → deep-link handlers → `startKoin { loadAllModules(); loadKoinModules(viewModelModule) }` → language → `VersionManager.initialize()` → conditional Sentry → media handler toasts → Windows protocol register → update check → `application { Tray + Window { CustomTitleBar; App(); ToastHost() } + optional MiniPlayerWindow }`.

**Wear**: `WearApplication` → `WearMainActivity.setContent { WearApp(WearMediaViewModel) }`; syncs over DataLayer (no Koin/composeApp).

**iOS** (parked): `MainViewController() = ComposeUIViewController { App() }`; would need its own Koin start before showing `App()`.

The two "full" entry points (Android, Desktop) **both** call `loadAllModules()` (from `:data`) + `loadKoinModules(viewModelModule)` (from `:composeApp`) — this is the single canonical DI bootstrap and the one invariant a rebuild must reproduce on every new platform.

---

## 7. Gotchas & "Do Not Forget"

- `core/` is a **git submodule** — clone with `--recursive` (or `git submodule update --init`). `settings.gradle.kts` also supports a sibling `../core` checkout layout.
- **`:composeApp` must not call `:data` concretes** — only `:domain` interfaces. The `implementation(projects.data)` exists for Koin graph resolution, not for UI imports. Preserve this to keep clean-architecture intact.
- The **canonical DI bootstrap** is `loadAllModules()` + `loadKoinModules(viewModelModule)`. Any new platform launcher must run it before composing `App()`.
- **`nanojson` force** in root `build.gradle.kts` is load-bearing (NewPipe extractor fork conflict). Don't drop it.
- **VLC natives** (`vlcSetup` / `vlcSetupAll`) and **Conveyor** tasks require `--no-configuration-cache`. `vlcSetup` is intentionally kept in `:composeApp` (moving to `:desktopApp` collides with Conveyor's lazy task realization). Plugin set must be the *full* VLC set (curated music preset lacks HTTP/HTTPS + MP4/WebM demuxers needed for YT streaming).
- **Version is single-sourced** in `gradle/libs.versions.toml` (`version-name`/`version-code`). Android, Wear, Desktop, and `BuildKonfig` all read it — change it in one place.
- **FOSS vs Full** divergence is everywhere Sentry touches: crashlytics module selection, `BuildKonfig.sentryDsn`, sentry-gradle config, and the Android `CleanSentryMetaTask`. Default builds must stay tracker-free (privacy promise + F-Droid policy).
- Android `SimpMusicApplication` **removes** the default `WorkManagerInitializer` (manifest `tools:node="remove"`) and initializes WorkManager manually — both must stay in sync.
- The Android **CursorWindow 100 MB** reflection hack is required for large playlists (default 2 MB row limit). It's a deliberate, known-`@SuppressLint` workaround.
- Material3 versions are split: **expressive** M3 (`material3-expressive`) on Android-side and **JetBrains multiplatform** M3 (`material3-multiplatform`) in common — both are alpha; upgrades are risk-prone (`aboutlibraries` is pinned with a "Can not upgrade" note).
- Wear and phone share `wear/WearConstants.kt` contents by convention (two copies) — keep the path/key strings byte-identical or the DataLayer bridge silently no-ops.

---

## 8. Reconstruction Checklist (ordered)

1. **Repo skeleton**: create root Gradle (Kotlin DSL) project `SimpMusic`; add `gradle/libs.versions.toml` with the versions in §1/§5; add root `build.gradle.kts` (plugins `apply false`, the `Clean` task, and the **nanojson `resolutionStrategy.force`**); add `gradle.properties` (config-cache on, KSP2, jetifier, 5 GB heap).
2. **settings.gradle.kts**: declare all 21 includes; add the `core/` submodule (`.gitmodules` → `github.com/maxrave-dev/core`) and re-point `:common/:data/:domain/:ktorExt/:aiService/:lyricsService/:kotlinYtmusicScraper/:spotify/:kizzy/:media-*` to their `core/...` paths; enable `TYPESAFE_PROJECT_ACCESSORS`; register all repositories (incl. jitpack, jogamp, bravepipe maven).
3. **Leaf-up build order** (respect the dependency rule): build `:common`, then `:domain` (repository interfaces + `DataStoreManager` + mediaservice handler interfaces + domain models), then the `:service/*` data sources, then the `:media/*` adapters, then `:data` (Room DB + repository impls + Koin `databaseModule`/`repositoryModule`/`mediaHandlerModule` + `loadAllModules()` with `expect/actual loadMediaService()`).
4. **`:composeApp` KMP library**: configure `android { }` (compileSdk 37, minSdk 26, JVM_17) + `jvm()` targets (iOS targets commented out); add the 4 experimental compiler flags; add `commonMain`/`androidMain`/`jvmMain`/`iosMain` source sets with the dependencies in `composeApp/build.gradle.kts`; depend on `api(:common)`, `api(:domain)`, `implementation(:data)`; configure **BuildKonfig** (`versionName`/`versionCode`/`sentryDsn`) and **aboutlibraries** export.
5. **Shared UI core**: implement `Platform` + `getPlatform()` actuals (android/jvm/ios); the `expect`/`actual` set under `expect/` and `expect/ui/`; `App()` (adaptive Scaffold, bottom-nav/rail, MiniPlayer, `AppNavigationGraph`, NowPlaying, dialogs, **deep-link routing**); `theme/`; ViewModels; and `di/ViewModelModule.kt` (`SharedViewModel`/`SearchViewModel` as `single`, rest as `viewModel { }`).
6. **`:androidApp`**: `SimpMusicApplication` (the 9-step `onCreate`), `MainActivity` (`App()` + intent forwarding), `AndroidManifest.xml` (permissions in §, deep-link intent-filters for youtube/youtu.be/simpmusic + media services + widget receiver + wear listener), Glance widget, auto-backup worker, wear bridge; depend on `:composeApp` + `:data` + (`:crashlytics`|`:crashlytics-empty`); add Sentry-gradle + `CleanSentryMetaTask`; release signing config.
7. **`:desktopApp`**: `Main.kt` stub → `runDesktopApp()` (in `composeApp/jvmMain/DesktopApp.kt`) with single-instance guard, deep-link handlers, Tray, VM-detection window fallback, `CustomTitleBar`, optional `MiniPlayerWindow`; Conveyor (`conveyor.conf`, `desktopApp/build.gradle.kts`, `writeConveyorConfig`); VLC `vlcSetup`/`vlcSetupAll` tasks in `composeApp/build.gradle.kts`.
8. **`:wearApp`**: standalone Wear Compose app (`WearApplication`, `WearMainActivity` → `WearApp`, `WearMediaViewModel`, listener service, `WearConstants` matching the phone side); DataLayer dependencies.
9. **iOS (optional)**: uncomment `iosArm64()`/`iosSimulatorArm64()` in `composeApp`; reuse `MainViewController()`; add an iOS Koin bootstrap; `:data` iOS source sets already exist.
10. **Variant wiring**: verify FOSS default (no Sentry, empty DSN, `:crashlytics-empty`) and `-PisFullBuild=true` Full path (DSN/token from `local.properties`, `:crashlytics`, mapping upload).
11. **Verification**: prefer JetBrains MCP diagnostics over full builds (per `CLAUDE.md`); when building: `./gradlew :androidApp:assembleDebug`, `./gradlew :desktopApp:run --no-configuration-cache`, `./gradlew test`.
12. **Legal/meta**: keep GPL-3.0 `LICENSE`, the README Legal Disclaimer, `CODE_OF_CONDUCT.md`, and the privacy/no-tracker FOSS posture intact.

---

### Cross-references
- `01-features` — full capability detail (player, lyrics, scraper, Spotify, AI, SponsorBlock, Discord, scrobble, charts).
- Service/scraper, media (crossfade), data/DB, DI, and per-app docs expand §2–§4 here.
