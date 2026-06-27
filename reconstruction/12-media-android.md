# 12 — Media: Android (ExoPlayer, DJ Crossfade, MediaSession, Download)

Modules: `:media3` (`core/media/media3`, `com.maxrave.media3`) + `:media3-ui` (`core/media/media3-ui`).
These are **Android-only** (`com.android.library`, `src/main/java`). They provide the Android `actual` implementation of the platform-agnostic player contracts declared in `:domain` (`13-media-desktop.md` is the VLCJ counterpart).

> Dependency seam: `composeApp`/`:data` only ever touch the **domain interfaces** `MediaPlayerInterface` + `MediaPlayerHandler`. `:media3` supplies the Android implementations via Koin.

---

## 1. The domain contracts (what `:media3` implements)

### `MediaPlayerInterface` (`:domain`) — the player abstraction
Full surface (reproduce exactly):
- **Transport**: `play() pause() stop() seekTo(ms) seekTo(index, ms) seekBack() seekForward() seekToNext() seekToPrevious() seekToPreviousMediaItem() prepare() release()`.
  - `seekToPreviousMediaItem()` **always** goes to the previous item (skips the 3-second "restart current track first" threshold of `seekToPrevious()`) — used by the artwork-pager swipe.
- **Queue**: `setMediaItem / addMediaItem(item) / addMediaItem(index,item) / removeMediaItem(index) / moveMediaItem(from,to) / clearMediaItems() / replaceMediaItem(index,item) / getMediaItemAt(index) / getCurrentMediaTimeLine(): List<GenericMediaItem> / getUnshuffledIndex(shuffledIndex)`.
- **State props**: `isPlaying, currentPosition, duration, bufferedPosition, bufferedPercentage, currentMediaItem, currentMediaItemIndex, mediaItemCount, contentPosition, playbackState`.
- **Nav**: `hasNextMediaItem() / hasPreviousMediaItem()`.
- **Modes**: `var shuffleModeEnabled, var repeatMode: Int, var playWhenReady, var playbackParameters: GenericPlaybackParameters`.
- **Audio**: `audioSessionId, var volume, var skipSilenceEnabled`.
- **Listeners**: `addListener/removeListener(MediaPlayerListener)`.
- Works on `GenericMediaItem` / `GenericPlaybackParameters` (domain types — no Media3/ExoPlayer leak into `:domain`).

### `MediaPlayerHandler` (`:domain`) — the queue/state orchestrator
Exposes **StateFlows** the UI/`SharedViewModel` observe: `simpleMediaState`, `nowPlaying: GenericMediaItem?`, `queueData: QueueData?`, `controlState: ControlState`, `nowPlayingState: NowPlayingTrackState`, `sleepTimerState`, `skipSegments: List<SponsorSkipSegments>?` (SponsorBlock), `format: NewFormatEntity?`, `currentSongIndex`.
Mutable callbacks: `onUpdateNotification`, `pushPlayerError`, `showToast`.
Methods: `suspend onPlayerEvent(PlayerEvent)`, `toggleRadio()`, `toggleLike()/like(Boolean)`, `resetSongAndQueue()`, `sleepStart(min)/sleepStop()`, queue mutation (`addMediaItem`, `addMediaItemList`, `removeMediaItem`, `clearMediaItems`, `playMediaItemInMediaSource(index)`, `swap(from,to)`), `currentSongIndex()/currentOrderIndex()`, plus `release()`, `shouldReleaseOnTaskRemoved()`, `mayBeSaveRecentSong()`.
The **Android actual** is `MediaServiceHandlerImpl` (`:data` androidMain) — it also calls `DiscordRPC.updateSong` and persists recent songs.

---

## 2. `CrossfadeExoPlayerAdapter` — the centerpiece (~2516 LOC)

Implements `MediaPlayerInterface` on top of **two ExoPlayer instances** for gapless DJ-style crossfade (Apple-Music-like). Wrapped by a `DelegatingForwardingPlayer` so the `MediaSession` always sees one stable `Player`.

### 2.1 Architecture
- `mainPlayer` + `secondaryPlayer`, each fronted by a `CrossfadeFilterAudioProcessor` (`initialPlayerWithFilter`). One is "active" (audible), the other pre-buffers the next track.
- `val forwardingPlayer: DelegatingForwardingPlayer` — the `Player` handed to `MediaSession`/notification. It delegates to whichever underlying ExoPlayer is currently active and is swapped at the crossfade boundary.
- `crossfadeDurationMs` (default **5000**) is collected live from `dataStoreManager.crossfadeDuration`. Special value `DataStoreManager.CROSSFADE_DURATION_AUTO` → BPM-aware auto mode.
- Streams are requested at **256 kbps** (premium) and crossfade DSP runs only when bitrate is sufficient (DJ EQ on 16-bit PCM). Crossfade is **disabled** for: video items, `repeatMode == ONE`, and the last track in the queue.

### 2.2 The DJ crossfade DSP (companion constants)
A real Pioneer-DJM-style EQ sweep, not a linear fade:
```
DJ_FILTER_SIGMOID_K = 6f            // sigmoid steepness for the gain/filter curves
LPF_START_HZ = 20000f → LPF_END_HZ = 200f   // outgoing track: low-pass closes (keeps bass thump)
HPF_START_HZ = 2000f  → HPF_END_HZ = 20f    // incoming track: high-pass opens (fills in fast)
```
- Outgoing track gets a **low-pass** that sweeps 20 kHz → 200 Hz; incoming gets a **high-pass** that sweeps 2 kHz → 20 Hz. Both gains follow a sigmoid (`k=6`).
- DSP lives in `CrossfadeFilterAudioProcessor` (a Media3 `BaseAudioProcessor`): runtime-tunable `enabled`, `cutoffFrequencyHz`, `filterType` (LOW_PASS/HIGH_PASS); coefficient recompute is lazy (`coefficientsDirty`); PCM 16-bit mono/stereo; **pass-through with zero overhead when disabled**. Uses `BiquadFilter` (`updateCoefficients(cutoffHz, sampleRate, type)`, `processSampleMono`, `processStereo`).

### 2.3 Auto (BPM-matched) mode
```
AUTO_FALLBACK_DURATION_MS = 30000   // when no BPM data
AUTO_MIN/MAX_DURATION_MS = 20000 / 45000
DEFAULT_BEAT_COUNT = 32
BPM_RATIO_MIN/MAX = 0.75 / 1.25     // tempo-match within ±25%
SPEED_PITCH_STEP = 0.02f            // tempo ramp granularity
BPM_RAMP_PORTION = 0.2f             // fraction of crossfade used to ramp tempo
```
- When 320 kbps + audio analysis (BPM/key, populated externally per `videoId` — comment references Tidal analysis) is available, the adapter computes a beat-aligned crossfade duration (default 32 beats, clamped 20–45 s) and ramps the outgoing track’s tempo toward the incoming BPM (±25 %) over the first 20 % of the crossfade.
- Pre-cache aware: if the next track is pre-cached, the crossfade triggers at exactly `crossfadeDurationMs`; otherwise the trigger compensates for URL-resolution/buffering latency.

### 2.4 Supporting pieces
- `ExoPlayerAdapter` (~590 LOC) — a simpler non-crossfade `MediaPlayerInterface` impl (fallback / when crossfade off).
- `DelegatingForwardingPlayer` (~389) — wraps the active ExoPlayer, forwards `Player` API, enables hot-swapping players under one session.
- `MergingMediaSourceFactory` — merges audio+subtitle (for 1080p video w/ captions).
- `BetterShuffleOrder` — keeps the current track first when shuffling.
- `CoilBitmapLoader` — Media3 `BitmapLoader` backed by Coil (artwork in notification/Auto).
- `Media3Ext.kt` — `GenericMediaItem ↔ MediaItem`, `GenericCommandButton.toCommandButton(context)`.

---

## 3. `SimpleMediaService` — the foreground `MediaLibraryService`

`internal class SimpleMediaService : MediaLibraryService(), KoinComponent` — the Android playback service + Android Auto browse root.

- Koin-injects: `CoroutineScope(named SERVICE_SCOPE)`, `MediaPlayerInterface` (the `CrossfadeExoPlayerAdapter`), `MediaLibrarySession.Callback` (`SimpleMediaSessionCallback`), `MediaPlayerHandler`, `DataStoreManager`, `CoilBitmapLoader`.
- `player = (adapter as CrossfadeExoPlayerAdapter).forwardingPlayer`.
- `onCreate`: sets `DefaultMediaNotificationProvider` (channel `MEDIA_NOTIFICATION`, small icon `R.drawable.mono`); builds `MediaLibrarySession` (`.setBitmapLoader(coilBitmapLoader)`); wires `handler.onUpdateNotification` → `mediaSession.setMediaButtonPreferences(...)` (custom buttons: like, radio, etc.); builds a `MediaController`. If `keepServiceAlive` pref is TRUE, also runs a `PlayerNotificationManager` on a low-importance channel and a loop that re-calls `startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)` every 30 s to dodge OEM kills.
- `MusicBinder` lets the app set the session’s `PendingIntent` activity.
- `onGetSession` returns the library session (Android Auto / Wear / system).
- **Lifecycle**: `release()` pauses + releases the `MediaSession` but **never** calls `player.release()` (the adapter owns player lifecycle); releasing the handler releases the adapter. `onTaskRemoved`/`onDestroy` honor `handler.shouldReleaseOnTaskRemoved()` (and `exitProcess(0)` on task removal). `onTrimMemory` → `handler.mayBeSaveRecentSong()`.

### `SimpleMediaSessionCallback` (~880 LOC)
The `MediaLibrarySession.Callback`: handles `onConnect` (custom session commands), `onAddMediaItems`/`onSetMediaItems` (resolve playable URIs), `onPlaybackResumption`, and the **Android Auto browse tree** (`onGetLibraryRoot`/`onGetChildren`/`onGetItem` → Home/Library/playlists with online content) and custom command buttons (like/dislike/radio).

---

## 4. Download & cache

- `DownloadUtils` (~369) — owns the ExoPlayer `Cache` (player cache + download cache via `androidx.media3.datasource`), the `DownloadManager`, and resolves/locks streams for offline playback. Backs the domain `DownloadHandler`.
- `MusicDownloadService` — Media3 `DownloadService` (foreground notifications for downloads, WorkManager scheduler via `media3-exoplayer-workmanager`).
- `CacheRepositoryImpl` (Android actual of domain `CacheRepository`) — exposes cache size / clear, and which songs are cached.
- OkHttp datasource (`media3-datasource-okhttp`) → all media HTTP goes through the shared OkHttp stack (cookies/headers from the scraper).

---

## 5. `:media3-ui`

- `MediaPlayerView.kt` — the Android `actual` for the `expect` video surface (`PlayerView`/`SurfaceView`) used by the fullscreen 1080p video player (subtitles via the merging source). Consumed through the `expect/ui` MediaPlayerView in composeApp (`19-platform-abstraction.md`).
- `MediaUIExt.kt` — UI helpers.

---

## 6. DI — `Media3ServiceModule` (~550 LOC)
Provides (Android Koin module, loaded by `androidApp`):
- `single<MediaPlayerInterface> { CrossfadeExoPlayerAdapter(...) }` (+ `ExoPlayerAdapter` fallback),
- `single<MediaLibrarySession.Callback> { SimpleMediaSessionCallback(...) }`,
- `single<MediaPlayerHandler> { MediaServiceHandlerImpl(...) }` (data androidMain),
- `single { DownloadUtils(...) }`, `single { CoilBitmapLoader(...) }`, the named `SERVICE_SCOPE` `CoroutineScope`, `CacheRepositoryImpl`, etc.
(See `18-di-koin.md`.)

---

## 7. Gotchas
- Crossfade requires high bitrate + PCM access; it self-disables for video, repeat-one, and last track. Don’t crossfade a single-item queue.
- Never release the ExoPlayer through the `MediaSession`/service — the adapter owns dual players; double-release crashes.
- `keepServiceAlive` foreground re-arm loop (30 s) is an OEM-kill workaround; it must run on the service scope, not the player.
- The DSP processor must return `isActive()==true` always but pass-through when `enabled==false` (Media3 won’t re-add a processor mid-stream).
- AndroidManifest needs `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, the `MediaLibraryService` + `MusicDownloadService` `<service>` entries with the `MediaLibraryService`/Android-Auto intent-filters, and `<meta-data android:name="com.google.android.gms.car.application">` for Auto. (See `20-android-app.md`.)

---

## 8. Reconstruction checklist
1. Create `:media3` (`com.android.library`, `com.maxrave.media3`) depending on `:domain`, `:data`, media3 (`exoplayer`, `session`, `ui`, `datasource-okhttp`, `exoplayer-hls/dash/rtsp/smoothstreaming`, `workmanager`), Coil, Koin-android.
2. Implement `BiquadFilter` + `CrossfadeFilterAudioProcessor` (runtime-tunable, pass-through when disabled).
3. Implement `ExoPlayerAdapter` (plain `MediaPlayerInterface`) then `CrossfadeExoPlayerAdapter` (dual players + `DelegatingForwardingPlayer` + the §2.2/§2.3 DJ + BPM logic). Collect `crossfadeDuration` from DataStore.
4. Implement `MergingMediaSourceFactory`, `BetterShuffleOrder`, `CoilBitmapLoader`, `Media3Ext`.
5. Implement `SimpleMediaService` (foreground `MediaLibraryService` + notification + keep-alive) and `SimpleMediaSessionCallback` (custom commands + Android Auto browse tree).
6. Implement `DownloadUtils` + `MusicDownloadService` + `CacheRepositoryImpl`; wire `DownloadHandler`.
7. Implement `MediaServiceHandlerImpl` (`:data` androidMain) as the `MediaPlayerHandler` actual (queue/state flows, SponsorBlock skip, sleep timer, Discord RPC push, recent-song persistence).
8. `:media3-ui`: `MediaPlayerView` actual for the video surface.
9. `Media3ServiceModule` Koin wiring (§6); add the manifest services/permissions/Auto meta-data.
10. **Verify** via diagnostics (no build). Manual: gapless DJ crossfade between two 256 kbps songs; auto mode beat-matches; notification + Android Auto + lockscreen controls work; download + offline playback.

### Cross-references
- `05-domain-layer.md` — `MediaPlayerInterface`/`MediaPlayerHandler`/`DownloadHandler` contracts + `GenericMediaItem`.
- `13-media-desktop.md` — the VLCJ counterpart (same contracts).
- `11-service-discord-and-ktor.md` — `DiscordRPC.updateSong` push from the handler.
- `02-settings-and-preferences.md` — `crossfadeDuration` (+ AUTO), `keepServiceAlive`, audio settings.
- `16-viewmodels-and-state.md` — `SharedViewModel` consumes the handler StateFlows.
- `20-android-app.md` — manifest service/permission/Auto wiring.
