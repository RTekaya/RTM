# 13 — Media: Desktop (VLCJ adapter, crossfade, native bundling, macOS Now Playing)

Modules: `:media-jvm` (`core/media/media-jvm`, `com.simpmusic.media_jvm`) + `:media-jvm-ui` (`core/media/media-jvm-ui`, `com.maxrave.media_jvm_ui`).
These are the **Desktop (JVM)** `actual` implementations of the same `:domain` player contracts that `:media3` implements on Android (`12-media-android.md`). Backed by **VLCJ 4.12.1** (libVLC 3.0.23) via JNA.

Deps (`:media-jvm`): `:common`, `:domain`, `koin-jvm`, `kotlinx-serialization-json`, `kotlinx-coroutines-swing`, `vlcj`.

---

## 1. Why VLC (not ExoPlayer)
ExoPlayer is Android-only. On Desktop SimpMusic uses **libVLC** through `vlcj`. The same `MediaPlayerInterface` / `MediaPlayerHandler` domain contracts (see `05-domain-layer.md`, summarized in `12-media-android.md` §1) are implemented here, so `composeApp` is unaware of which engine runs.

---

## 2. `VlcPlayerAdapter` (~2252 LOC) — `MediaPlayerInterface` over VLCJ

```kotlin
class VlcPlayerAdapter(
    coroutineScope: CoroutineScope,      // the single-thread VLC scope (named SERVICE_SCOPE)
    dataStoreManager: DataStoreManager,
    streamRepository: StreamRepository,
) : MediaPlayerInterface
```

### 2.1 Threading model (critical)
**libVLC native calls are NOT thread-safe.** All player operations are serialized onto **one** dedicated thread:
```kotlin
// VlcModule
single<CoroutineScope>(named(SERVICE_SCOPE)) {
    val vlcDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "VLC-Player-Thread").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    CoroutineScope(vlcDispatcher + SupervisorJob())
}
```
UI listener notifications are re-dispatched to `Dispatchers.Main` separately. Violating this serialization causes `libvlc` segfaults.

### 2.2 Dual-player crossfade (volume-based)
- Two `EmbeddedMediaPlayer`s built from a shared `MediaPlayerFactory(discovery, *factoryArgs)`.
- Settings collected live from DataStore: `crossfadeEnabled` (`== TRUE`) and `crossfadeDurationMs` (default **5000**, configurable **1–15 s**, default 5 s per CLAUDE.md).
- Unlike Android (which uses a biquad EQ `AudioProcessor`), the JVM path crossfades by **volume ramping** between the two players (libVLC exposes per-player volume, not a PCM tap). `triggerCrossfadeTransition` starts a `crossfadeJob` that ramps out-player volume down and in-player volume up over `crossfadeDurationMs`, advancing `localCurrentMediaItemIndex` to the incoming track at trigger time.
- **Crossfade detection** uses position events plus a fallback polling job (`Position update job (fallback polling for crossfade detection)`), because VLC position callbacks are coarse.
- `cancelCrossfadeAndCleanup(revertIndex: Boolean)` carefully unwinds an in-flight crossfade when the user pauses/seeks/skips:
  - `pause` → cancel + `revertIndex = true`.
  - `seekTo` → cancel + `revertIndex = false`.
  - `seekToNext` during a crossfade A→A+1 → cancel + seek to the track being faded **in** (A+1, index already advanced).
  - `seekToPrevious` → cancel + `revertIndex = true`.
- `seekBack/seekForward` step ±5000 ms (cached position/duration).
- **Retry system** mirrors the Android `CrossfadeExoPlayerAdapter` retry logic (stream URL re-resolution on transient failure) — keep parity so behavior matches across platforms.

### 2.3 Stream resolution
Takes URLs from `streamRepository` (the YTMusic scraper, `07-service-ytmusic.md`) and feeds them to libVLC media. Caches position/duration locally because native getters are expensive/threaded.

---

## 3. Native VLC discovery & bundling

VLCJ must locate libVLC + plugins at runtime. SimpMusic **bundles** them under `vlc-natives/{linux,macos,windows}/` (fetched by the `vlc-setup` Gradle plugin, alias `libs.plugins.vlc.setup`, task `:composeApp:vlcSetup` — run with `--no-configuration-cache`).

- `DefaultVlcDiscoverer : NativeDiscoveryStrategy` — Windows + Linux. `supported()` = not macOS. Finds bundled libs via `compose.application.resources.dir` / the `vlc.bundled.path` system property, and **manually calls `setenv(VLC_PLUGIN_PATH)`** in `onSetPluginPath` (because it implements the bare `NativeDiscoveryStrategy` interface, not `BaseNativeDiscoveryStrategy` — verified against decompiled vlcj 4.12.1; without this `libvlc_new()` returns NULL). Adapted from mahozad/cutcon.
- `MacOsVlcDiscoverer` — macOS variant (different lib layout / `.dylib`).
- `desktopApp/build.gradle.kts` sets `systemProperty("vlc.bundled.path", rootDir/vlc-natives/<osSubDir>)` on `run`, `appResourcesRootDir = vlc-natives/` for packaging, and `dependsOn(":composeApp:vlcSetup")`.

---

## 4. macOS "Now Playing" integration (`:data` jvmMain)

`core/data/src/jvmMain/.../mediaservice/mac/`:
- `MacOSMediaIntegration` — bridges to macOS `MPNowPlayingInfoCenter` + `MPRemoteCommandCenter` via **JNA + raw Objective-C runtime** so the song shows in the macOS Control Center / media keys. Defines `MPNowPlayingPlaybackState` (Unknown/Playing/Paused/Stopped/Interrupted) and `MPRemoteCommandHandlerStatus` constants; sets title/artist/artwork/elapsed and registers play/pause/next/prev command handlers.
- `ObjCRuntime` — JNA `Library` binding to `objc_msgSend`, `sel_registerName`, `objc_getClass`, etc. (calls AppKit/MediaPlayer frameworks directly from the JVM).
- Catalog also exposes `org.simpmusic:nowplayingcenter` (`libs.nowplaying`) and `org.simpmusic:jmtc` (`libs.jmtc`) for Windows SMTC (System Media Transport Controls) — the Windows equivalent.

---

## 5. `JvmMediaPlayerHandlerImpl` (`:data` jvmMain) — the `MediaPlayerHandler` actual

The Desktop counterpart of Android’s `MediaServiceHandlerImpl`: owns the queue + all the StateFlows (`nowPlaying`, `queueData`, `controlState`, `sleepTimerState`, `skipSegments`, `format`, …), drives `DiscordRPC.updateSong`, persists recent songs, and pushes Now-Playing state to the OS integration (macOS MPNowPlaying / Windows SMTC). `ExpectMediaHandler.jvm.kt` is the platform `actual` factory.

---

## 6. `:media-jvm-ui` — Desktop video surface

`MediaPlayerView.kt` (~326 LOC): the Desktop `actual` of the `expect` `MediaPlayerView` composable. Embeds VLC’s video output via a Swing `SwingPanel` wrapping `VlcVideoSurfacePanel` (from `:media-jvm`), with a Compose `Crossfade` over it, `AsyncImage` (Coil) artwork fallback, and lyrics/`TimeLine` overlay. Used for the 1080p video player on Desktop.

---

## 7. DI — `VlcModule` (loaded by `desktopApp`)
```kotlin
single<CoroutineScope>(named SERVICE_SCOPE) { /* single VLC thread */ }
single<VlcPlayerAdapter> { VlcPlayerAdapter(get(named SERVICE_SCOPE), get(), get()) }
single<MediaPlayerInterface> { get<VlcPlayerAdapter>() }
single<CacheRepository> { /* no-op: size 0, clear noop, no keys — desktop has no media3 cache */ }
single<DownloadHandler> { DownloadUtils(get(), get(), get()) }   // jvm DownloadUtils
fun loadVlcModule() = loadKoinModules(vlcModule)
```
Desktop `DownloadUtils` (~105 LOC) implements `DownloadHandler` with a file-based download (no ExoPlayer cache). `CacheRepository` is a no-op on Desktop.

---

## 8. Gotchas
- **Serialize every libVLC call** on the single VLC thread; never touch the player from `Dispatchers.Main` or arbitrary coroutines.
- Crossfade is **volume-based** here (no DJ EQ); keep cancel/revert-index parity with the Android adapter or skip/seek during a fade desyncs the queue.
- Native discovery must `setenv VLC_PLUGIN_PATH` manually (see §3) — the #1 "player won’t start" bug on Desktop.
- Run `:composeApp:vlcSetup` with `--no-configuration-cache` after a clean to repopulate `vlc-natives/`.
- macOS ObjC bridging is fragile across OS versions — guard with `Platform.isMac()` and fall back gracefully.
- Linux stability is an upstream JetBrains/VLC issue (documented limitation).

---

## 9. Reconstruction checklist
1. Create `:media-jvm` (`com.simpmusic.media_jvm`) depending on `:common`, `:domain`, `koin-jvm`, `coroutines-swing`, `vlcj`.
2. Add the `vlc-setup` plugin; create `vlcSetup` to bundle libVLC into `vlc-natives/{linux,macos,windows}/`; set `vlc.bundled.path` system property in `desktopApp` run/package.
3. Implement `DefaultVlcDiscoverer` (Win/Linux, manual `setenv VLC_PLUGIN_PATH`) + `MacOsVlcDiscoverer`.
4. Implement `VlcPlayerAdapter` as `MediaPlayerInterface`: shared `MediaPlayerFactory`, dual `EmbeddedMediaPlayer`s, volume-ramp crossfade (`crossfadeEnabled`/`crossfadeDurationMs` from DataStore), position fallback polling, `cancelCrossfadeAndCleanup(revertIndex)`, ±5 s seek steps, retry parity with Android.
5. Implement `JvmMediaPlayerHandlerImpl` (`:data` jvmMain) as `MediaPlayerHandler` (queue + StateFlows + Discord push + recent-song persistence + OS now-playing).
6. Implement macOS `MacOSMediaIntegration` + `ObjCRuntime` (JNA → MPNowPlayingInfoCenter/MPRemoteCommandCenter); wire Windows SMTC via `jmtc`/`nowplayingcenter`.
7. `:media-jvm-ui` `MediaPlayerView` (SwingPanel + `VlcVideoSurfacePanel` + Coil artwork + lyrics overlay).
8. `VlcModule` Koin wiring (§7); `loadVlcModule()` at desktop startup.
9. **Verify** via diagnostics (no build). Manual: `./gradlew :desktopApp:run --no-configuration-cache` → playback, volume crossfade between tracks, media keys / Control Center reflect the song, 1080p video renders.

### Cross-references
- `12-media-android.md` — the ExoPlayer counterpart (shared `MediaPlayerInterface`/`MediaPlayerHandler` contracts).
- `05-domain-layer.md` — the player/handler/download interfaces + `GenericMediaItem`.
- `07-service-ytmusic.md` — `StreamRepository` stream URLs fed to libVLC.
- `21-desktop-app.md` — desktop entry, Conveyor packaging, VLC native bundling at package time.
- `11-service-discord-and-ktor.md` — `DiscordRPC.updateSong` push from the JVM handler.
