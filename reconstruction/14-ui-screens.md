# 14 — UI: All Screens & Player

All screens live in `composeApp/src/commonMain/.../ui/screen/**` and are **shared** across Android + Desktop (KMP `commonMain`). Each is a top-level `@Composable` taking a `NavController`-ish navigator + a Koin ViewModel (`koinViewModel()` for per-screen VMs, `koinInject()` for the app-wide `SharedViewModel`). Routes are the typed destinations in `ui/navigation/destination/**` (see `17-navigation.md`).

Convention every screen follows:
- `koinViewModel<XxxViewModel>()` for its own VM; `koinInject<SharedViewModel>()` for global playback/state.
- Collects `UiState`/StateFlows with `collectAsStateWithLifecycle()`.
- Emits user intents to the VM; navigation via the typed destinations.

| Screen file | LOC | Route destination | ViewModel(s) |
|---|---|---|---|
| `home/HomeScreen` | 1196 | `HomeDestination` | `HomeViewModel` (+Shared) |
| `home/MoodScreen` | 85 | `MoodDestination(params)` | `MoodViewModel` |
| `home/NotificationScreen` | 278 | `NotificationDestination` | `NotificationViewModel` |
| `home/RecentlySongsScreen` | 243 | `RecentlySongsDestination` | `RecentlySongsViewModel` (+Shared) |
| `home/SettingScreen` | 2637 | `SettingsDestination` | `SettingsViewModel` (+Shared) |
| `home/analytics/AnalyticsScreen` | 948 | `AnalyticsDestination` | `AnalyticsViewModel` (+Shared) |
| `library/LibraryScreen` | 589 | `LibraryDestination` | `LibraryViewModel` |
| `library/LocalPlaylistScreen` | 1081 | `LocalPlaylistDestination(id)` | `LocalPlaylistViewModel` (+Shared) |
| `library/LibraryDynamicPlaylistScreen` | 585 | `LibraryDynamicPlaylistDestination(...)` | `LibraryDynamicPlaylistViewModel`, `AnalyticsViewModel` |
| `login/LogInScreen` | 204 | `LoginDestination` | `LogInViewModel`, `SettingsViewModel` |
| `login/SpotifyLoginScreen` | 235 | `SpotifyLoginDestination` | `LogInViewModel`, `SettingsViewModel` |
| `login/SpotifyImportScreen` | 215 | `SpotifyImportDestination` | `SpotifyImportViewModel` |
| `login/DiscordLoginScreen` | 141 | `DiscordLoginDestination` | `LogInViewModel` |
| `other/AlbumScreen` | 1015 | `AlbumDestination(browseId)` | `AlbumViewModel` (+Shared) |
| `other/ArtistScreen` | 763 | `ArtistDestination(channelId)` | `ArtistViewModel` (+Shared) |
| `other/PlaylistScreen` | 1362 | `PlaylistDestination(id)` | `PlaylistViewModel` (+Shared) |
| `other/PodcastsScreen` | 501 | `PodcastDestination(id)` | `PodcastViewModel` |
| `other/MoreAlbumsScreen` | 181 | `MoreAlbumsDestination(...)` | `MoreAlbumsViewModel` |
| `other/SearchScreen` | 991 | `SearchDestination` | `SearchViewModel` (+Shared) |
| `other/CreditScreen` | 260 | `CreditDestination` | — (static/about) |
| `MiniPlayer` | 923 | (overlay, not routed) | `SharedViewModel` |
| `player/NowPlayingScreen` | 2573 | (sheet/overlay over scaffold) | `SharedViewModel`, `NowPlayingBottomSheetViewModel` |
| `player/FullscreenPlayer` | 767 | `FullscreenDestination` | `SharedViewModel` |
| `player/ArtworkPagerLogic` | 59 | (helper) | — |

---

## 1. Home & discovery

### `HomeScreen` (1196)
The landing screen. Sections: `HomeTopAppBar` (account avatar via `AccountLayout`, search entry, notifications), `QuickPicks` (personalized quick picks carousel), `MoodMomentAndGenre` (mood/genre chips → `MoodScreen`), `ChartTitle` + chart entries (SimpMusic Chart), and the YouTube-Music Home feed (rows of albums/playlists/videos). Pull-to-refresh; account switching (multi-YouTube-account). Tapping items routes to Album/Artist/Playlist/NowPlaying. Reads `HomeViewModel` (home feed, account, params).

### `MoodScreen` (85)
Thin screen for a mood/genre "moment" — shows the playlists/songs of a `MoodDestination(params)`. `MoodViewModel`.

### `NotificationScreen` (278)
List of new releases / activity from **followed artists** (`NotificationItem`, `ItemAlbumNotification`). Tapping opens the album/artist. `NotificationViewModel`.

### `RecentlySongsScreen` (243)
Recently played history (local). Tap to play (through `SharedViewModel`). `RecentlySongsViewModel`.

### `AnalyticsScreen` (948)
Listening analytics / local "scrobble" dashboard: top songs/artists, play counts, charts over time. Pulls from the analytics Room tables via `AnalyticsViewModel`. (See `06-data-layer.md` analytics.)

### `SettingScreen` (2637)
The full settings tree — see the dedicated `02-settings-and-preferences.md` for every control. `SettingsViewModel` (+ `SharedViewModel` for things like restart/clear cache). Sections include accounts/login, playback/crossfade, audio quality, lyrics + AI translation, Spotify, Discord, storage/cache, backup, appearance, SponsorBlock, about/credits.

---

## 2. Library & playlists

### `LibraryScreen` (589)
The user’s library hub: liked songs, followed artists, saved/downloaded playlists & albums, local playlists, recently added. Entry to create a local playlist, import from Spotify/YouTube, and the dynamic playlists. `LibraryViewModel` (also hosts the Spotify import region — see `08-service-spotify.md`).

### `LocalPlaylistScreen` (1081)
A single local playlist: tracks list with reorder/remove, play/shuffle, sync-with-YouTube-Music toggle, download-all, add-to-queue, edit title/thumbnail. Heavy interaction surface. `LocalPlaylistViewModel` (+Shared).

### `LibraryDynamicPlaylistScreen` (585)
A computed/dynamic playlist (e.g. "most played", "recently added") backed by analytics queries. Uses both `LibraryDynamicPlaylistViewModel` and `AnalyticsViewModel`.

---

## 3. Browse "other" (album/artist/playlist/podcast/search)

### `AlbumScreen` (1015)
Album detail: header (art, title, artist, year, like/download/share), track list, play/shuffle, "more from artist". `AlbumViewModel(browseId)`.

### `ArtistScreen` (763)
Artist page: header + follow/notify toggle, top songs, albums, singles, videos, related artists, "radio". `ArtistViewModel(channelId)`.

### `PlaylistScreen` (1362)
Remote (YouTube Music) playlist detail — largest browse screen: header, track list with paging, play/shuffle/radio, save-to-library, download, add-to-local-playlist. `PlaylistViewModel(id)`.

### `PodcastsScreen` (501)
Podcast/episode listing for a `PodcastDestination(id)` — episodes with play, descriptions. `PodcastViewModel`.

### `MoreAlbumsScreen` (181)
A "see all albums/singles" list reached from an artist. `MoreAlbumsViewModel`.

### `SearchScreen` (991)
Universal search: query box with suggestions (`SuggestItemRow`), tabbed results (songs, videos, albums, artists, playlists, featured/podcasts), voice/history. Tapping plays or navigates. `SearchViewModel` (+Shared).

### `CreditScreen` (260)
Static credits/about / open-source acknowledgements (AboutLibraries).

---

## 4. Login / accounts

- `LogInScreen` (204) — **YouTube** login via WebView (captures cookies for the scraper); supports multiple YouTube accounts. `LogInViewModel` + `SettingsViewModel`.
- `SpotifyLoginScreen` (235) — Spotify WebView login, captures `sp_dc` cookie for Spotify lyrics/canvas. (See `08-service-spotify.md`.)
- `SpotifyImportScreen` (215) — import public Spotify playlists into local playlists. `SpotifyImportViewModel`.
- `DiscordLoginScreen` (141) — Discord token capture for Rich Presence. `LogInViewModel`. (See `11-service-discord-and-ktor.md`.)

All login screens use the platform WebView (`expect`/`actual`; `androidx.webkit` on Android, a desktop WebView/cookie-capture on JVM — see `19-platform-abstraction.md`).

---

## 5. The player UI (core of the app)

### `MiniPlayer` (923)
The persistent bottom mini-player above the bottom nav. Shows artwork, title/artist, play/pause/next, a thin progress bar, swipe-to-dismiss, and tap-to-expand into `NowPlayingScreen`. Bound entirely to `SharedViewModel` StateFlows (`nowPlaying`, `controlState`, `nowPlayingState`). Animated reveal via `expect ToggleMiniPlayer` on desktop.

### `NowPlayingScreen` (2573) — the biggest UI file
The full now-playing experience, split into `NowPlayingScreen` + `NowPlayingScreenContent`. Contains:
- **Artwork pager** (`ArtworkPagerLogic.kt` helper) — horizontal pager over the queue; swiping calls `seekToPreviousMediaItem()`/next (no 3-second restart). Dynamic color extracted from artwork via kmpalette themes the screen.
- **Controls** — play/pause/next/prev, seek bar, shuffle, repeat, like, radio, sleep-timer, queue button, share, add-to-playlist, download.
- **Lyrics** — synced LRC view (auto-scroll, tap-to-seek) with source switching + **AI translation** toggle (`09-service-lyrics.md` / `10-service-ai.md`).
- **Queue** — reorderable up-next list (`swap(from,to)`), remove, jump.
- **Bottom sheets** — `NowPlayingBottomSheetViewModel` drives the "more" sheet (add to playlist, go to album/artist, sleep timer, quality, share, start radio).
- **Spotify Canvas** / video — when available, plays the looping Canvas or the music video behind the artwork.
- **SponsorBlock** indicators on the seek bar.

### `FullscreenPlayer` (767)
The fullscreen **1080p video** player (`FullscreenDestination`): the `expect` `MediaPlayerView` surface (ExoPlayer `PlayerView` on Android / VLC Swing panel on Desktop — `12`/`13`), gesture controls, subtitle track selection, orientation handling (`expect` orientation lock). `SharedViewModel`.

### `ArtworkPagerLogic` (59)
Helper that maps pager swipes ↔ queue index and drives the artwork pager state without fighting the player’s own index updates.

---

## 6. Patterns & gotchas
- **One global player state**: every screen that plays gets `SharedViewModel` via `koinInject()`; per-screen data VMs via `koinViewModel()`. Don’t duplicate playback state in feature VMs.
- **Paging**: PlaylistScreen/SearchScreen/Artist use `paging-compose` (`pagination/` helper) — see `15-ui-components-and-theme.md`.
- **Dynamic theming**: NowPlaying/Mini extract palette from artwork (kmpalette) → animated color. Keep it off the main thread.
- **Lifecycle**: collect StateFlows with `collectAsStateWithLifecycle()` to avoid background work.
- **Artwork-pager vs seekToPrevious**: the pager must call `seekToPreviousMediaItem()` (always-previous), not `seekToPrevious()` (restart-then-previous). This is a documented contract in `MediaPlayerInterface`.

---

## 7. Reconstruction checklist
1. Build the scaffold: bottom nav + `MiniPlayer` overlay + `NavHost` (root `AppNavigationGraph`, `17-navigation.md`).
2. Implement each screen as a `commonMain` composable with the VM wiring in the table above; collect StateFlows with lifecycle.
3. Start with `HomeScreen` (proves the scraper→repo→VM→UI loop), then `SearchScreen`, `AlbumScreen`/`ArtistScreen`/`PlaylistScreen` (browse), then `LibraryScreen`/`LocalPlaylistScreen`.
4. Build `MiniPlayer` then `NowPlayingScreen` (artwork pager, controls, lyrics, queue, bottom sheet) — this is the largest effort; reuse components from `15-ui-components-and-theme.md`.
5. Add `FullscreenPlayer` with the `expect MediaPlayerView` (video).
6. Add login screens (YouTube/Spotify/Discord) using the platform WebView.
7. Add `SettingScreen` last (it touches everything) — map every control to `02-settings-and-preferences.md`.
8. **Verify** via diagnostics (no build); manually drive: Home loads, search plays a song, mini→now-playing expands, lyrics + queue work, fullscreen video plays.

### Cross-references
- `15-ui-components-and-theme.md` — reusable rows/sheets/dialogs + theming/palette used by every screen.
- `16-viewmodels-and-state.md` — the VMs + `SharedViewModel`/UiState shapes behind these screens.
- `17-navigation.md` — destinations + graph wiring (route arguments).
- `02-settings-and-preferences.md` — full `SettingScreen` control catalog.
- `09`/`10`/`08`/`11` — lyrics/AI/Spotify-canvas/Discord features surfaced in the player.
- `19-platform-abstraction.md` — WebView, `MediaPlayerView`, orientation, `ToggleMiniPlayer` expect/actuals.
