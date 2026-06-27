# 16 — ViewModels & State Management

Location: `composeApp/src/commonMain/.../viewModel/**` (shared Android+Desktop). 20 ViewModels + `base/BaseViewModel`. Registered in `di/ViewModelModule.kt` (`16`/`18`).

State convention (MVVM):
- **`StateFlow<UiState>`** for screen state (collected with `collectAsStateWithLifecycle()`).
- **`SharedFlow`** for one-off events (toasts, "like" pulses, navigation signals).
- Per-screen VMs are Koin `viewModel { }` (new per screen); **`SharedViewModel` is a Koin `single { }`** — one instance for the whole app.

---

## 1. `BaseViewModel` (133 LOC) — shared infra
```kotlin
abstract class BaseViewModel : ViewModel(), KoinComponent {
    protected val mediaPlayerHandler: MediaPlayerHandler by inject()
    val nowPlayingVideoId: StateFlow<String>                       // current videoId
    protected val tag = this::class.simpleName ?: "BaseViewModel"
    protected fun log(msg, level)                                  // unified logging
    fun makeToast(message: String?)                               // emits a toast
    protected fun getString(resId: StringResource): String        // composeResources strings off-Compose
    val showLoadingDialog: StateFlow<Pair<Boolean,String>>         // global loading dialog
    fun showLoadingDialog(message?) / hideLoadingDialog()
    fun setQueueData(QueueData.Data)                               // reset + set queue on the handler
    fun <T> loadMediaItem(anyTrack: T, type: String, index: Int?)  // play any track type
    fun shufflePlaylist(firstPlayIndex: Int = 0)
    override fun onCleared() { viewModelScope.cancel() }
}
```
Every feature VM extends this, so they all share: the player handler, the now-playing id, toasts, loading dialog, string access, and `loadMediaItem` (the universal "play this thing" entry that converts a `Track`/`SongEntity`/etc. via the handler).

---

## 2. `SharedViewModel` (~2001 LOC) — the app-wide playback/state hub
A **single** Koin instance injected into every screen via `koinInject()`. It is the bridge between the UI and the `MediaPlayerHandler` (`05`/`12`/`13`), and the owner of all "now playing" derived state. Constructed with the repositories + `DataStoreManager` + `mediaPlayerHandler`.

### 2.1 The StateFlows it exposes (UI observes these)
| Flow | Type | Meaning |
|---|---|---|
| `nowPlayingState` | `NowPlayingTrackState?` | current track (title/artist/art/ids/liked/duration) |
| `nowPlayingScreenData` | `NowPlayingScreenData` | aggregated data the NowPlaying screen renders |
| `controllerState` | `ControlState` | play/pause/shuffle/repeat/like flags |
| `timeline` | `TimeLine` | position/duration/buffered + loading |
| `format` | `NewFormatEntity?` | stream format/quality of the current item |
| `canvas` | `CanvasResult?` | Spotify Canvas for the current track |
| `liked` / `likeStatus` | Boolean | like state (SharedFlow pulse + StateFlow) |
| `sleepTimerState` | `SleepTimerState` | running? minutes left |
| `blurBg` | Boolean | blur background setting (derived from DataStore) |
| `getVideo` | Boolean | video-mode vs audio-only |
| `downloadState` / `downloadFileProgress` | download UI state |
| `updateResponse` / `isCheckingUpdate` | app self-update (`UpdateRepository`) |
| `intent` | `GenericIntent?` | deep-link / share intent to handle |
| `showNotificationPermissionDialog` | Boolean | runtime-permission prompt |
| `recreateActivity` / `reloadDestination` | recompose/navigation signals (e.g. after language/theme change) |
| `translatedVoteState` / `shareSavedLyrics` | community-lyrics vote/share state |
| `openAppTime` | Int | launch count (review-prompt gating) |

### 2.2 Key methods / flows
- `onUIEvent(UIEvent)` — the single entry for player controls. `sealed class UIEvent { PlayPause, Backward, Forward, Next, Previous, SkipToPrevious, Stop, Shuffle, Repeat, ToggleLike, … }` → translated into `mediaPlayerHandler.onPlayerEvent(...)`.
- `loadMediaItemFromTrack(...)` — start playback from a `Track`.
- `getFormat(mediaId)` / `getCanvas(...)` / `getLyricsFromFormat(...)` / `setLyricsProvider()` — fetch the per-track extras (stream format, Spotify canvas, lyrics from the chosen provider) and push to the flows.
- `setSleepTimer(minutes)` — start the sleep timer.
- Update check, download progress, share-saved-lyrics, vote-translated-lyrics, notification-permission, and activity-recreate orchestration all live here.

> Design note: feature VMs handle *their screen’s* data (a playlist, an album, search results). **All playback + now-playing state is centralized in `SharedViewModel`** so the mini-player and now-playing screen stay consistent regardless of which screen is on top. The `MediaPlayerHandler` StateFlows are the source of truth; `SharedViewModel` mirrors/derives them for the UI.

---

## 3. Feature ViewModels (each `: BaseViewModel`)
| VM | Drives | Calls (repositories) |
|---|---|---|
| `HomeViewModel` (367) | Home feed, account, quick picks, charts, moods | `HomeRepository`, `AccountRepository` |
| `SearchViewModel` | search results + suggestions (paged) | `SearchRepository` |
| `AlbumViewModel` | album detail | `AlbumRepository` |
| `ArtistViewModel` | artist page + follow/notify | `ArtistRepository` |
| `PlaylistViewModel` | remote playlist (paged) | `PlaylistRepository` |
| `PodcastViewModel` | podcast/episodes | `PodcastRepository` |
| `MoodViewModel` | mood/genre moment | `HomeRepository` |
| `MoreAlbumsViewModel` | artist "see all" | `ArtistRepository` |
| `LibraryViewModel` | library hub + Spotify import region | `LocalPlaylistRepository`, `SongRepository`, `SpotifyImportRepository` |
| `LocalPlaylistViewModel` | one local playlist (edit/sync/download) | `LocalPlaylistRepository` |
| `LibraryDynamicPlaylistViewModel` | computed playlists | `AnalyticsRepository` |
| `AnalyticsViewModel` | listening analytics dashboard | `AnalyticsRepository` |
| `NotificationViewModel` | followed-artist notifications | `ArtistRepository`/notification source |
| `RecentlySongsViewModel` | recent history (paged) | `SongRepository` |
| `NowPlayingBottomSheetViewModel` | the "more" sheet actions | several repos |
| `SettingsViewModel` (+`.android.kt`) | all settings | `DataStoreManager`, `CommonRepository`, `CacheRepository`, `AccountRepository` |
| `LogInViewModel` | YouTube/Spotify/Discord login + cookie capture | `AccountRepository`, Spotify, DataStore |
| `SpotifyImportViewModel` | Spotify playlist import | `SpotifyImportRepository` |

Each exposes a `UiState` StateFlow (some have a dedicated `…UiState.kt` file, e.g. `SpotifyImportUiState.kt`) plus event SharedFlows. They emit toasts/loading through `BaseViewModel`.

---

## 4. DI — `ViewModelModule`
```kotlin
val viewModelModule = module {
    single { SharedViewModel(...) }          // app-wide singleton
    single { /* a shared CoroutineScope or NowPlayingBottomSheet dep */ }
    viewModel { HomeViewModel(...) }
    viewModel { SearchViewModel(...) }
    viewModel { AlbumViewModel(get()) /* +SavedStateHandle for args */ }
    // … one viewModel { } per feature VM …
}
```
- `SharedViewModel` is `single` (not `viewModel`) — that’s what makes one playback state shared everywhere.
- Per-screen VMs that take route args (album browseId, playlist id) get them via `SavedStateHandle`/parameters.
- `SettingsViewModel` has an `.android.kt` actual for Android-only settings (e.g. equalizer intent, battery optimization). (See `19-platform-abstraction.md`.)

---

## 5. Gotchas
- **Never duplicate playback state** in a feature VM — always read `SharedViewModel`. Two sources of truth desync the mini-player vs now-playing.
- `SharedViewModel` must be `single`; registering it as `viewModel` would create per-screen copies and break the persistent player.
- `getString` in a VM reads `composeResources` off-Compose — needed for toasts; don’t hardcode strings.
- Collect with `collectAsStateWithLifecycle()` to pause work when screens are backgrounded.
- `onCleared` cancels `viewModelScope`; long-lived work (playback) lives in the handler/service, not the VM.

---

## 6. Reconstruction checklist
1. Implement `BaseViewModel` (handler inject, `nowPlayingVideoId`, `makeToast`, `getString`, loading dialog, `loadMediaItem`, `shufflePlaylist`, `setQueueData`).
2. Implement `SharedViewModel` as the hub: mirror the `MediaPlayerHandler` StateFlows, add `onUIEvent(UIEvent)`, per-track extras (`getFormat`/`getCanvas`/lyrics), sleep timer, download, update check, intents, permission/recreate signals.
3. Implement each feature VM `: BaseViewModel` with a `UiState` StateFlow + event SharedFlow, calling the matching domain repository.
4. Wire `ViewModelModule`: `single { SharedViewModel(...) }` + `viewModel { … }` for the rest; add the `SettingsViewModel.android.kt` actual.
5. **Verify** via diagnostics; manually confirm one shared player across screens, toasts/loading dialog work, and each screen’s data loads.

### Cross-references
- `14-ui-screens.md` — which screen uses which VM.
- `05-domain-layer.md` — the repository interfaces VMs call + `QueueData`/`ControlState`/`NowPlayingTrackState` models.
- `12`/`13` — `MediaPlayerHandler` whose flows `SharedViewModel` mirrors.
- `18-di-koin.md` — full Koin graph incl. `viewModelModule`.
- `08`/`09`/`10` — Spotify import / lyrics / AI surfaced through VMs.
