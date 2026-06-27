# 01 — Exhaustive Feature Catalog

> Reconstruction-grade catalog of **every user-facing feature** in SimpMusic 1.4.5 (versionCode 57).
> SimpMusic is a FOSS YouTube Music client for **Android + Desktop** (+ iOS targets, + a Wear OS companion),
> built with Compose Multiplatform. Package `com.maxrave.simpmusic`. Clean Architecture + MVVM, DI via **Koin**.
>
> This document is the master index of *what the app does*. Other reconstruction docs describe *how each
> subsystem is built*; here we enumerate the features, where they surface in the UI, which module/service
> implements them, and what configuration/preference keys back them. Cross-reference the per-subsystem docs
> for deep dives (scraper, media playback, lyrics, Spotify, DI, persistence, navigation).

---

## 0. How features are wired (the spine)

Three sources define the complete feature set and should be read together when rebuilding:

1. **`SettingScreen.kt`** (`composeApp/.../ui/screen/home/SettingScreen.kt`, ~2637 lines) — every *toggleable/configurable*
   feature is a `SettingItem` here, grouped into labeled sections. This is the single most authoritative inventory.
2. **`DataStoreManager.kt`** (`core/domain/.../manager/DataStoreManager.kt`) — the **preference contract**: every persisted
   feature flag/value is a `Flow<…>` getter + a `suspend fun set…()`. Implemented by `DataStoreManagerImpl`
   (`core/data/.../dataStore/`) using Multiplatform Settings / DataStore.
3. **`strings.xml`** (`composeApp/src/commonMain/composeResources/values/strings.xml`, 586 strings) — every user-facing
   string. Many strings imply a whole feature (e.g. `sleep_timer`, `sponsorBlock`, `crossfade_dj_mode`, `mix_for_you`).

`SettingItem` is a reusable component (`ui/component/SettingItem.kt`) with `title`, optional `subtitle`,
optional trailing `Switch` (`smallTitle`/checkbox style), and an `onClick` that usually opens an
`AlertDialog`/`BasicAlertDialog` built via a small DSL (`title`, `message`, `confirm = label to { state -> }`,
`dismiss`). Dropdown-style choices are rendered as radio dialogs (`pairs of selected to label`), text inputs use
a `TextField` with a validator lambda returning `valid to errorString`.

### Pattern: a feature = (UI surface) + (ViewModel/UseCase) + (Repository) + (DataStore key and/or remote service)

```
composeApp (Screen + ViewModel)
   -> domain (UseCase / Repository interface, DataStoreManager interface)
      -> data (Repository impl, Room DAO, DataStoreManagerImpl)
         -> service/* (kotlinYtmusicScraper, spotify, lyricsService, aiService, kizzy)
            -> common (utils, constants)
```

---

## 1. Playback

### 1.1 Core audio/video playback
- **What**: Stream music from YouTube Music / YouTube, ad-free, in background. Audio-only by default; video for video tracks.
- **UI**: `MiniPlayer.kt` (collapsed bar, 47k lines incl. queue), `player/NowPlayingScreen.kt` + `NowPlayingScreenContent`,
  `player/FullscreenPlayer.kt` (landscape/video), `player/ArtworkPagerLogic.kt` (swipe-between-tracks artwork pager).
- **Modules**:
  - Android: **`:media3`** — `SimpleMediaService` (`MediaLibraryService`), `CrossfadeExoPlayerAdapter`, ExoPlayer.
  - Desktop: **`:media-jvm`** — `VlcPlayerAdapter` (VLCJ), `JvmMediaPlayerHandlerImpl`.
  - Shared handler abstraction: `domain/mediaservice/handler/*` (`SimpleMediaPlayerHandler`, `SleepTimerState`, `NowPlayingTrackState`).
  - State owner: **`SharedViewModel.kt`** (commonMain) — holds `nowPlayingState`, `nowPlayingScreenData`, `controllerState`,
    `sleepTimerState`, drives lyrics/canvas fetch, sponsorblock skip, scrobble, etc.
- **Controls**: play/pause, next/previous, seek, shuffle, repeat (off/one/all), add-to-queue, play-next, like.

### 1.2 Stream quality
- **Audio quality** (`quality` key): chosen in Settings → *Quality*. Premium users get up to **256kbps**;
  there is also a **"Prefer 320kbps stream"** option (`prefer_320kbps_stream` / `prefer_320kbps_stream_description`)
  that auto-searches a 320kbps audio stream and falls back to default. Backed by SimpMusic Charts uptime checker;
  user can override with **"Your 320kbps URL"** (`your_320kbps_url`, leave empty to auto-pick).
- **Download quality** (`downloadQuality` key) and **Video download quality** (`videoDownloadQuality` key).
- **Video quality** (`videoQuality` key) for video playback.

### 1.3 Play video instead of audio
- **Key**: `watchVideoInsteadOfPlayingAudio`. Setting: *"Play video for video track instead of audio only"*
  ("Such as Music Video, Lyrics Video, Podcasts, and more"). Toggling clears player cache (`play_video_instead_of_audio_warning`).
- 1080p video option with subtitles (README). Subtitle translation language via `youtubeSubtitleLanguage` key.

### 1.4 Playback tuning
- **Normalize Volume** (`normalizeVolume`) — balance media loudness.
- **Skip Silent** (`skipSilent`) — skip no-music parts.
- **Playback speed & pitch** (`playbackSpeed: Float`, `pitch: Int`) — *disabled when crossfade is enabled*
  (string `playback_speed_pitch_disabled`).
- **System equalizer** — Android only: *"Open system equalizer"* (launches device EQ; `no_equalizer` if absent).
- **Player volume** persisted (`playerVolume: Float`).

### 1.5 Queue & playback state persistence
- **Save Playback State** (`saveStateOfPlayback`) — persists shuffle (`shuffleKey`) + repeat (`repeatKey`)
  via `recoverShuffleAndRepeatKey(shuffle, repeat)`.
- **Save Last Played** (`saveRecentSongAndQueue`) — persists last track + position
  (`recentMediaId`, `recentPosition`, `saveRecentSong(mediaId, position)`) and queue.
- **Endless queue** (`endlessQueue`) — auto-extends queue (radio continuation) when it nears the end.
- **Repeat constants**: `REPEAT_MODE_OFF`, `REPEAT_ONE`, `REPEAT_ALL` (in DataStoreManager companion).

### 1.6 Service lifecycle (Android, desktop)
- **Kill service on exit** (`killServiceOnExit`) — Android: stop background player when leaving app.
- **Keep service alive** (`keepServiceAlive`) — keep service to avoid system kill.
- Desktop equivalents handled by `JvmMediaPlayerHandlerImpl`; `quit_app`, `desktop_player` strings.

---

## 2. Crossfade (BETA)

- **What**: Smoothly fade out current track while fading in next. *Apple-Music-Automix-style* "DJ" transitions.
- **UI**: Settings → *Playback* → **Crossfade (BETA)** toggle (`crossfadeEnabled`), then:
  - **Crossfade Duration** dialog (`crossfadeDuration: Int`, stored in ms). Choices: **Auto (0 = `CROSSFADE_DURATION_AUTO`)**,
    1s, 2s, 3s, 5s (default), 8s, 10s. (Desktop VLC supports 1–15s.)
  - **DJ-Style Transition** toggle (`crossfadeDjMode`) — applies **low-pass/high-pass filter sweeps** during the crossfade.
- **Auto mode**: *"Automatically calculate duration based on BPM (requires 320kbps stream with BPM data)"* —
  uses BPM/key/scale metadata (strings `bpm`, `key`, `scale`) from SimpMusic Charts.
- **Implementation**:
  - Android: `:media3` → `CrossfadeExoPlayerAdapter.kt` (dual-player crossfade) + `audio/CrossfadeFilterAudioProcessor.kt`
    (the DJ filter sweep). Requires 320kbps; disabled for video / repeat-one / last-track.
  - Desktop: `:media-jvm` → `VlcPlayerAdapter` dual-player crossfade.
- **Gotcha**: crossfade disables playback speed/pitch; the "Crossfading" indicator string (`crossfading`) is shown during a transition.

---

## 3. Browsing / Discovery

### 3.1 Home
- **UI**: `home/HomeScreen.kt`. Sections: account greeting (`AccountLayout`, time-aware greetings
  good_morning/afternoon/evening/night), **Quick Picks** (`QuickPicks`, "LET'S START WITH A RADIO"),
  **Mix for you** (`mix_for_you`/`no_mixes_found`), generic **HomeItem** rows (playlists/albums/songs),
  **Moods & Moment / Genre** (`MoodMomentAndGenre`, "LET'S PICK A PLAYLIST FOR YOU"), **Charts** (`ChartTitle`/`ChartData`).
- **VM**: `HomeViewModel` — `getHomeItemList(params)`, `getContinueHomeItem(...)`, `exploreChart(region)`, `exploreMoodItem`.
- **Config**: `homeLimit: Int` ("Fetch home data limit"). Region/country from `location` (Content Country).
- **Offline**: when offline shows `home_offline_title`/`home_offline_subtitle` + "Listen to downloaded music" CTA.
- **Login nudge**: warning dialog (`log_in_warning`) with "Do not show again" (`shouldShowLogInRequiredAlert`).

### 3.2 Charts
- **What**: YouTube Music charts (top tracks/artists/videos, trending, new singles/albums) + **SimpMusic Charts**
  (3rd-party data at chart.simpmusic.org, also powers 320kbps URLs & BPM).
- **UI**: Home chart section; region selector (`regionCodeChart`). Strings: `chart`, `top_tracks`, `top_artists`,
  `top_videos`, `trending`, `new_singles`, `new_albums`, `global`. `chartKey` persists selected chart region.
- **Library access**: Library chip `LibraryChipType.CHART` → `simpmusic_charts`.

### 3.3 Moods & Genres
- **UI**: `home/MoodScreen.kt` (`MoodViewModel`). Navigated via `MoodDestination(params, title)`.
- **Predefined mood strings**: relax, sleep, energize, sad, romance, feel_good, workout, party, commute, focus.

### 3.4 Podcasts
- **UI**: `other/PodcastsScreen.kt` (`PodcastViewModel`). Library chip `FAVORITE_PODCAST` → `favorite_podcasts`
  (`no_favorite_podcasts`). Played via "play video instead of audio".

### 3.5 Albums / Artists / Playlists detail
- **AlbumScreen.kt** (`AlbumViewModel`) — album tracks, "%1$s tracks  %2$s", more albums (`MoreAlbumsScreen`/`MoreAlbumsViewModel`).
- **ArtistScreen.kt** (`ArtistViewModel`) — Songs/Albums/Singles/Videos, "Fans might also like", "Featured on",
  Related Artists, subscribers count, **Follow/Followed** (`followArtist`).
- **PlaylistScreen.kt** (`PlaylistViewModel`) — YouTube/online playlist, save-to-local, sync, radio start, download.
- **CreditScreen.kt** — song credits/metadata.

---

## 4. Search

- **UI**: `other/SearchScreen.kt` (`SearchViewModel`). Tabbed/filtered by type: **All, Songs, Artists, Albums,
  Playlists, Videos, Podcasts** (`enum SearchUIType`, result types `SongsResult`/`ArtistsResult`/…).
- **Features**: search suggestions (`SearchHistory`), **clear search history** (`clear_search_history`), voice not present,
  empty/error/no-results states (`no_results_found`, `error_occurred`, retry).
- **Direct URL handling**: pasting a YouTube/Spotify link routes to the proper screen (`this_link_is_not_supported`,
  Spotify import path). `search_for "<query>"` quick prompt.

---

## 5. Library & Playlists

### 5.1 Library tabs/chips
- **UI**: `library/LibraryScreen.kt` (`LibraryViewModel`). Filter chips: **`enum LibraryChipType`**:
  `YOUR_LIBRARY`, `YOUTUBE_MUSIC_PLAYLIST` (Your YouTube Playlists), `YOUTUBE_MIX_FOR_YOU` (Mix for you),
  `LOCAL_PLAYLIST` (Your Local Playlists), `FAVORITE_PLAYLIST`, `DOWNLOADED_PLAYLIST`, `FAVORITE_PODCAST`, `CHART`.
- Sub-collections: Favorite, Followed (artists), Most Played, Downloaded, Recently Added, **Liked / YouTube Liked Music**.

### 5.2 Local playlists
- **UI**: `library/LocalPlaylistScreen.kt` (`LocalPlaylistViewModel`), creation dialog in LibraryScreen (`playlist_name`/`create`).
- **Features**: create/edit title/edit thumbnail/delete, add/remove songs, reorder (drag), **add to queue / play next**,
  **download** whole playlist, **sync to YouTube Music** (creates a real YT playlist, `sync_playlist_warning`),
  unsync, update-from-YouTube. Sort/filter (`localPlaylistFilter` key): older_first / newer_first / title / custom_order
  (`LOCAL_PLAYLIST_FILTER_*` constants).
- **Dynamic playlists**: `library/LibraryDynamicPlaylistScreen.kt` (`LibraryDynamicPlaylistViewModel`) — auto playlists
  like Most Played / Recently Added / Downloaded.

### 5.3 YouTube playlist integration
- Save online playlist to local, sync local↔YouTube, add/remove to YouTube playlist, add/remove **YouTube Liked**
  (`added_to_youtube_liked`/`removed_from_youtube_liked`).
- **Keep YouTube playlist offline** (`keepYouTubePlaylistOffline`) — save YT playlists locally to show when offline.
- **Combine local & YouTube liked** (`combineLocalAndYouTubeLiked`) — "Replace Favorite by YouTube Liked when logged in".

### 5.4 Recently played / Now-playing queue
- **RecentlySongsScreen.kt** (`RecentlySongsViewModel`) — recently played list.
- Queue editing in MiniPlayer: move up/down, delete from queue, shuffle, add-to-playlist.

### 5.5 Backup / Restore (manual)
- **Backup Your Data** (`backup`) → JSON of all playlists/library. **Restore Your Data** (restore from file).
- **Backup downloaded data** toggle (`backupDownloaded`) — also backs up downloaded songs' metadata.
- Strings: `backup_in_progress`, `restore_in_progress`, `backup_create_success/failed`, `restore_success/failed`.

---

## 6. Auto-Backup

- **What**: Periodically export data to `Downloads/SimpMusic`.
- **UI**: Settings → *Backup* → **Auto backup** toggle (`autoBackupEnabled`), then:
  - **Backup frequency** (`autoBackupFrequency`): `daily` / `weekly` / `monthly` (`AUTO_BACKUP_FREQUENCY_*`).
  - **Keep backups** (`autoBackupMaxFiles: Int`) — "Keep last N backups".
  - **Last backup** (`autoBackupLastTime: Long`, shows `never` if unset).
- Strings: `auto_backup_success`/`auto_backup_failed`. Scheduling: WorkManager (Android).

---

## 7. Lyrics (4 providers + AI translation)

### 7.1 Sources / provider selection
- **Main Lyrics Provider** (`lyricsProvider` key) — radio choice between:
  - **SimpMusic Lyrics** (`SIMPMUSIC = "simpmusic"`) — primary, crowd-sourced DB at lyrics.simpmusic.org.
  - **YouTube Transcript** (`YOUTUBE = "youtube"`).
  - **LRCLIB** (`LRCLIB = "lrclib"`) — lrclib.net.
  - **BetterLyrics** (`BETTER_LYRICS = "better_lyrics"`).
- **Module**: **`:lyricsService`** — `SimpMusicLyrics.kt` exposes:
  ```kotlin
  suspend fun findLyricsByVideoId(videoId: String)
  suspend fun findTranslatedLyrics(videoId, language)
  suspend fun insertLyrics(...)               // contribute lyrics
  suspend fun insertTranslatedLyrics(...)
  suspend fun voteLyrics(...)                 // upvote/downvote
  suspend fun voteTranslatedLyrics(...)
  suspend fun searchLrclibLyrics(...)         // LRCLIB
  suspend fun searchBetterLyrics(...)         // BetterLyrics
  ```
  Plus Spotify lyrics from **`:spotify`** (see §8). DTOs: `LyricsResponse`, `BetterLyricsResponse`, `LrclibObject`,
  `TranslatedLyricsResponse`; parser `LrcTextParser.kt`.
- **Lyrics types** displayed: Word-by-word (`rich_synced`), Line Synced (`line_synced`), Unsynced (`unsynced`).
- **Fetch flow**: `SharedViewModel.getLyricsFromFormat(isVideo, song, durationSec)` — uses duration + string matcher to
  pick best lyrics (FAQ #1 explains mismatch handling).

### 7.2 AI lyric translation (BETA)
- **Use AI Lyric Translation** toggle (`useAITranslation`). **Enable Translate Lyric** (`enableTranslateLyric`).
- **Translation Language** (`translationLanguage`) — 2-letter code; empty = follow app language.
- **YouTube Subtitle Translation Language** (`youtubeSubtitleLanguage`) — for video subtitles.
- **Module**: **`:aiService`** — `AiClient.kt`/`AiService.kt`. Provider config in §9.

### 7.3 Contributing & voting
- **Help build SimpMusic lyrics DB** (`helpBuildLyricsDatabase`) — auto-send saved lyrics to SimpMusic DB.
- **Contributor name/email** (`contributorName`/`contributorEmail`, `setContributorLyricsDatabase(Pair)`) — or Anonymous.
- **Vote / rate lyrics & translation** in player (`rate_lyrics`, `rate_translated_lyrics`, `upvote`/`downvote`,
  `vote_submitted`/`vote_error`).

### 7.4 Lyrics display options
- **Blur fullscreen lyrics** (`blurFullscreenLyrics`), **Blur player background** (`blurPlayerBackground`).

---

## 8. Spotify integration

- **Module**: **`:spotify`** — `Spotify.kt`/`SpotifyClient.kt`, auth in `auth/SpotifyAuth.kt` + `SpotifyTotp.kt`
  (expect/actual per platform: android/jvm/ios) for TOTP-based token generation.
- **Login**: `login/SpotifyLoginScreen.kt` (`LogInViewModel`) — captures **`sp_dc` cookie** (`spdc` key,
  string `your_sp_dc_param_of_spotify_cookie`). Settings → *Spotify* → **Log in to Spotify**.
- **Tokens persisted**: `spotifyClientToken`/`spotifyClientTokenExpires`, `spotifyPersonalToken`/`spotifyPersonalTokenExpires`.
- **Spotify Lyrics** toggle (`spotifyLyrics`) — "More lyrics without translation".
- **Spotify Canvas** toggle (`spotifyCanvas`) — looping video backgrounds in Now Playing. Cache cleared separately
  (`spotify_canvas_cache`/`clear_canvas_cache`). Fetched by `SharedViewModel.getCanvas(mediaId, durationSec)` →
  `CanvasResponse` DTO. README: "Spotify Canvas supported".
- **Spotify Import** (playlist import):
  - **UI**: `login/SpotifyImportScreen.kt` + `component/SpotifyImportBottomSheet.kt`
    (`SpotifyImportViewModel`/`SpotifyImportUiState`), entry from Library create-sheet ("Import from Spotify").
  - **Flow** (strings tell the story): paste public playlist link **or** pick from your Spotify playlists
    (`spotify_select_playlists`, `spotify_loading_playlists`) → *Reading the playlist* → *Fetching tracks from Spotify*
    → *Matching on YouTube Music* → creates local playlist. Reports `Imported %1$d of %2$d tracks`,
    `%1$d playlists • %2$d tracks added`. Handles rate-limit (`spotify_rate_limited`), private (`spotify_import_private`),
    network errors. DTOs: `SpotifyPlaylistResponse`, `SpotifyEmbedResponse`, `SpotifySearchResponse`.

---

## 9. AI suggestions & AI provider

### 9.1 AI provider config
- **AI provider** (`aiProvider`): `AI_PROVIDER_OPENAI = "openai"`, `AI_PROVIDER_GEMINI = "gemini"`,
  `AI_PROVIDER_CUSTOM_OPENAI = "custom_openai"` (OpenAI-compatible).
- **API key** (`aiApiKey`). **Custom model ID** (`customModelId`, default "gemini-2.0-flash"/"gpt-4o").
- **Custom OpenAI** extras: `customOpenAIBaseUrl`, `customOpenAIHeaders` (JSON headers).
- **Module**: **`:aiService`**. Used for lyric translation (§7.2) and song suggestions.

### 9.2 AI song suggestions
- **What**: "Show suggested songs by AI based on your playlist" (`guide_suggest_content`). README: "AI song suggestions".
- **UI**: surfaced in `LocalPlaylistViewModel` (suggest endpoint) and `SearchViewModel`; "Suggestion" (`suggest`)/`reload`.
- **Backed by**: `SearchRepositoryImpl`/`LocalPlaylistRepositoryImpl` + scraper "radio/suggest" + AI service.

---

## 10. Accounts & multi-YouTube-account

- **UI**: Settings → *Content* → **YouTube Account** ("Manage your YouTube Accounts") → account sheet:
  list signed-in accounts (`signed_in`), **Add an account** (`add_an_account`), Guest, Log out (`log_out_warning`
  "Log out from all account?"). Also `login/LogInScreen.kt` (Android WebView capture) + `login/DiscordLoginScreen.kt`.
- **Keys/data**: `cookie`, `pageId` (per-account page), `loggedIn`, `visitorData`, `dataSyncId`.
  `setCookie(cookie, pageId)`, `retrieveYouTubeData` (visitor data + dataSyncId, strings `visitor_data_retrieved`/`data_sync_id_retrieved`).
- **Module**: **`:kotlinYtmusicScraper`** (the hidden-API YouTube Music scraper). README links to `Ytmusic.kt`.
- **Desktop login**: no WebView — manual cookie paste, guided by blog post (`desktop_webview_description`, `open_blog_post`).
- **Send back listening data to Google** (`sendBackToGoogle`) — upload listening history to YT Music for better recs
  (only when logged in; YT Music Tracking API).

---

## 11. Analytics & local "scrobble"

### 11.1 Analytics
- **UI**: `home/analytics/AnalyticsScreen.kt` (`AnalyticsViewModel`). Date ranges: This year / Last 90/30/7 days.
- **Metrics**: Top song, Songs played, Total listened time (seconds), Your recently played, Your top artists/albums/tracks.
  Empty state `no_data_analytics` ("Please play some music to see analytics").

### 11.2 Local tracking ("scrobble")
- **Local tracking listening history** toggle (`localTrackingEnabled`) — "Log your listening history to local database".
- **Backed by**: Room DB (`MusicDatabase`, `DatabaseDao`, `SongInfoEntity`) in `:data`. Feeds Analytics.
- Distinct from §10's "Send back to Google" (server-side tracking).

---

## 12. Notifications (followed artists)

- **UI**: `home/NotificationScreen.kt` (`NotificationViewModel`). Entry from Home top bar. Shows new releases from
  followed artists with relative time (`%1$d day(s)/hour(s)/month(s) ago`), `no_notification`.
- **Strings**: `new_release`, `notification`, `followed`. Backed by scraper checking followed artists' uploads.
- **Android**: requires notification permission (`this_app_needs_to_access_your_notification`).

---

## 13. Caching / offline / download

### 13.1 Download
- **What**: Download song/video file to device (`download_this_song_video_file_to_your_device`).
- **States**: Preparing → Downloading (`downloading_audio`/`downloading_video`, `download_speed`) →
  Merging audio+video (`merging_audio_and_video`) → Downloaded. Remove download (`removed_download`).
- Per-track, per-playlist. Download quality keys (§1.2). Saved to Download folder.

### 13.2 Caches (Storage section in Settings)
- **Player Cache** (audio stream cache) — clearable; **Limit player cache** size (`maxSongCacheSize: Int`, "Unlimited" = 0).
- **Downloaded Cache** — clearable.
- **Thumbnail Cache** — clearable (Coil image cache).
- **Spotify Canvas Cache** — clearable.
- Storage screen also shows: Other app, App database, Free space sizes.

### 13.3 Offline mode
- Plays downloaded music when offline (`offline_mode`, `listen_to_downloaded`). Optionally show YT playlists offline (§5.3).

---

## 14. SponsorBlock

- **What**: Skip annoying YouTube video segments (crowd-sourced sponsor.ajay.app).
- **UI**: Settings → *SponsorBlock* → **Enable SponsorBlock** (`sponsorBlockEnabled`) + **Select skip-segment behavior**
  (multi-select categories): Sponsor, Self Promotion, Interaction, Intro, Outro, Preview, Music Off-topic, POI Highlight, Filler.
- **Keys**: `getSponsorBlockCategories()` / `setSponsorBlockCategories(ArrayList<String>)`.
- **Module**: **`:kotlinYtmusicScraper`** — `models/sponsorblock/SkipSegments.kt`, `YouTube.getSkipSegments(...)`.
  Applied at playback by `SharedViewModel` (skip toast `sponsorblock_skip_segment`). Online-only.

---

## 15. Return YouTube Dislike

- **What**: Show dislike counts (YouTube removed public dislikes).
- **Module**: **`:kotlinYtmusicScraper`** — `models/ReturnYouTubeDislikeResponse.kt`; merged into `SongInfoEntity`.
- **UI**: Now Playing / song info shows `%1$d like(s), %2$d dislike(s)` (`like_and_dislike`), play/view count (`plays`).

---

## 16. Sleep Timer

- **UI**: MiniPlayer/NowPlaying menu. Set minutes (`sleep_minutes`) or **End of song** (`sleep_timer_end_of_song`);
  off (`sleep_timer_off`). Remove confirmation (`sleep_timer_warning`).
- **State**: `SleepTimerState(running, …)` in `domain/mediaservice/handler/`. VM API:
  `SharedViewModel.setSleepTimer(minutes)`, `stopSleepTimer()`. Player handler counts down and pauses.

---

## 17. Android Auto

- **What**: Online + offline browsable content in car head units.
- **Module**: **`:media3`** — `SimpleMediaService` is a `MediaLibraryService`; `SimpleMediaSessionCallback`
  provides browsable/playable media tree (Home, Library, playlists). Manifest `automotive`/`media_browser` config in `:androidApp`.

---

## 18. Discord Rich Presence

- **Module**: **`:kizzy`** — `DiscordRPC.kt`, `rpc/KizzyRPC.kt`, `gateway/DiscordWebSocket.kt` (Discord gateway WS),
  presence entities (`Activity`, `Assets`, `Timestamps`, `Presence`), `ArtworkCache`, `ExternalAssets`.
- **UI**: Settings → *Discord integration* → **Log in to Discord** (`discordToken` key; `login/DiscordLoginScreen.kt`)
  + **Enable rich presence** (`richPresenceEnabled`) — "Show media session info on your Discord profile".
- Login guide linked from README/blog.

---

## 19. App Widget (Android)

- **Module**: `:androidApp` — `ui/widget/MainAppWidget.kt` (**Glance** `GlanceAppWidget`, `provideGlance`/`updateWidget`)
  + `AppWidgetReceiver.kt`. Description string `app_widget_description` ("Player widget").
- Shows current track + play/pause/next/prev controls on the home screen.

---

## 20. Wear OS companion

- **Module**: **`:wearApp`** — `WearMainActivity.kt`, `WearApplication.kt`, `WearListenerService.kt` (Wearable Data Layer),
  `WearMediaViewModel.kt`, `ui/MediaControlScreen.kt`, `WearConstants.kt`.
- Remote media controls (play/pause/skip) synced from the phone over the Data Layer API.

---

## 21. UI / Interface customization

- **Translucent bottom navigation bar** (`translucentBottomBar`) — "see content below the bottom bar".
- **Blur fullscreen lyrics** (`blurFullscreenLyrics`), **Blur player background** (`blurPlayerBackground`).
- **Enable liquid glass (BETA)** (`enableLiquidGlass`) — iOS-style liquid-glass effect, **Android 13+** only
  (expect/actual `LiquidGlass` in androidMain). Setting hidden on platforms that don't support it.
- **Language** (`language`) — app UI language; changing closes the app (`change_language_warning`). Follow-system option.
- **Content Country** (`location`) — region for YT Music content (also used by proxy bypass).

---

## 22. Proxy / network

- **Proxy** (`usingProxy`) — "Using Proxy to bypass country content blocking".
  - **Proxy type** (`proxyType`: `PROXY_TYPE_HTTP="http"` / `PROXY_TYPE_SOCKS="socks"`).
  - `proxyHost`, `proxyPort`, `proxyUsername`, `proxyPassword` (last two optional).
  - `getJVMProxy(): ProxyConfiguration?` for desktop. Validators for host/port in Settings.
- Network plumbing in **`:ktorExt`** (shared Ktor client config); used by all services.

---

## 23. Explicit content

- **Play explicit content** toggle (`explicitContentEnabled`) — when off, explicit tracks are skipped
  (`explicit_content_blocked` "Explicit content is skipped").

---

## 24. Updates

- **Auto check for updates** (`autoCheckForUpdates`) — check on app open.
- **Update channel** (`updateChannel`): `fdroid` / `github_foss_nightly` (`GITHUB_FOSS_NIGHTLY`) / `github_release` (`GITHUB`).
- **Check for update** (manual) — `update_available`, `update_message`, `no_update`, `last_checked_at`.
- `appVersion` key + `VersionManager.getVersionName()` (shown as `v%1$s`).

---

## 25. Crash reporting (Sentry) — Full build only

- **Modules**: **`:crashlytics`** (Sentry, Full build, `-PisFullBuild=true`) vs **`:crashlytics-empty`** (no-op, FOSS default).
- FOSS build collects **no** telemetry. Full build sends crash data only. Custom crash activity strings
  (`customactivityoncrash_*`, `crash_log`, `crash`/`send`/`mail_subject`) for the FOSS in-app crash report → email.

---

## 26. App-open housekeeping / misc

- **Open-app counter** (`openAppTime`, `openApp()`, `resetOpenAppTime()`, `doneOpenAppTime()`) — drives rate-app prompt
  (`enjoying_simpmusic` → GitHub star / Buy-me-a-coffee) and blog promo (`blog_promo_*`).
- **Developer blog / Buy me a coffee / PayPal / Website / Issue Tracker / Third-party libraries** links in *About us*.
- **Share URL** for songs/playlists/albums (`share_url`).
- **Playlist-from-saved** seed (`playlistFromSaved`).

---

## 27. Settings screen — full section map (rebuild order)

The Settings screen renders these sections top-to-bottom (each label is a `Text(labelMedium)` header):

1. **Interface** — translucent bottom bar, blur fullscreen lyrics, blur player background, liquid glass (Android 13+).
2. **Content** — YouTube Account, Language, Content Country, Quality, Download quality, Play-video-instead-of-audio,
   Video Quality, Video download quality, Send back to Google, Play explicit content, Keep YT playlist offline,
   Local tracking, Combine local & YouTube liked, Proxy (+ type/host/port/user/pass).
3. **Audio** *(platform-gated)* — Normalize Volume, Skip Silent, Open system equalizer.
4. **Playback** — Save Playback State, Save Last Played, Kill service on exit, Keep service alive,
   **Crossfade** (+ duration + DJ mode).
5. **Lyrics** — Main Lyrics Provider, Translation Language, YouTube Subtitle Language, Help build lyrics DB,
   Contributor name/email.
6. **AI** — AI provider, AI API key, Custom model ID, (Custom OpenAI base URL/headers when custom), Use AI translation.
7. **Spotify** — Log in to Spotify, Enable Spotify Lyrics, Enable Canvas.
8. **Discord integration** — Log in to Discord, Enable rich presence.
9. **SponsorBlock** — Enable, Select skip-segment behavior, intro text.
10. **Storage** — Player/Downloaded/Thumbnail/Spotify-Canvas caches (clear), Limit player cache, sizes (db/free space).
11. **Backup** — Backup downloaded data, Auto backup (+ frequency/keep/last), Backup, Restore.
12. **About us** — Version, Auto check update, Update channel, Check for update, Author, Developer blog,
    Buy me a coffee, Third-party libraries.

---

## 28. Reconstruction checklist (features layer)

1. **Define the preference contract** — recreate `DataStoreManager` interface with **every** key listed above
   (each as `Flow<…>` + `suspend fun set…`), plus the companion constants (`SIMPMUSIC/YOUTUBE/LRCLIB/BETTER_LYRICS`,
   `REPEAT_*`, `TRUE/FALSE`, `CROSSFADE_DURATION_AUTO`, `PROXY_TYPE_*`, `AI_PROVIDER_*`, `LOCAL_PLAYLIST_FILTER_*`,
   `AUTO_BACKUP_FREQUENCY_*`, update channels) and `enum ProxyType`. Implement in `:data` (`DataStoreManagerImpl`).
2. **Populate `strings.xml`** — all 586 strings; they are the contract for the whole UI.
3. **Build the `SettingItem` component + dialog DSL** (radio/text/switch variants) — every configurable feature depends on it.
4. **Assemble `SettingScreen`** following the section map in §27. Each `SettingItem` reads a `Flow` from
   `SettingsViewModel` and calls the matching `set…`.
5. **Wire each feature's backend** in dependency order:
   - Playback/queue/crossfade/sleep-timer/sponsorblock skip → media handler (`:media3` / `:media-jvm`) + `SharedViewModel`.
   - Browsing/search/charts/library/notifications/AI-suggest → `:kotlinYtmusicScraper` via repositories in `:data`.
   - Lyrics (4 providers + translation + vote/contribute) → `:lyricsService` + `:aiService`.
   - Spotify (login/canvas/lyrics/import) → `:spotify`.
   - Discord RPC → `:kizzy`. Analytics/scrobble → Room (`:data`).
6. **Add the screens** (Home, Search, Library + Local/Dynamic playlist, Album/Artist/Playlist/Podcasts/Credit,
   NowPlaying/Fullscreen/MiniPlayer, Analytics, Notification, RecentlySongs, Login×3, SpotifyImport, Settings).
7. **Platform surfaces** — App Widget (Glance, `:androidApp`), Android Auto (`MediaLibraryService` in `:media3`),
   Wear companion (`:wearApp`), liquid-glass (androidMain expect/actual), desktop login (no WebView).
8. **Build variants** — gate Sentry behind `:crashlytics` vs `:crashlytics-empty` (`-PisFullBuild=true`); FOSS = no telemetry.
9. **Verify** with JetBrains MCP `get_file_problems`/`getDiagnostics` (per CLAUDE.md) rather than full Gradle builds.

---

### Key file index

| Concern | File |
|---|---|
| Settings UI (master inventory) | `composeApp/.../ui/screen/home/SettingScreen.kt` |
| Preference contract | `core/domain/.../manager/DataStoreManager.kt` |
| Preference impl | `core/data/.../dataStore/DataStoreManagerImpl.kt` |
| All strings | `composeApp/src/commonMain/composeResources/values/strings.xml` |
| Player state owner | `composeApp/.../viewModel/SharedViewModel.kt` |
| Home / Charts / Moods | `composeApp/.../ui/screen/home/{HomeScreen,MoodScreen}.kt` |
| Library / playlists | `composeApp/.../ui/screen/library/*` |
| Now Playing / MiniPlayer | `composeApp/.../ui/screen/player/*`, `.../MiniPlayer.kt` |
| Lyrics service | `core/service/lyricsService/.../SimpMusicLyrics.kt` |
| Spotify service | `core/service/spotify/.../Spotify.kt`, `SpotifyClient.kt`, `auth/*` |
| AI service | `core/service/aiService/.../AiService.kt`, `AiClient.kt` |
| Discord RPC | `core/service/kizzy/.../DiscordRPC.kt`, `rpc/*`, `gateway/*` |
| Crossfade | `core/media/media3/.../exoplayer/CrossfadeExoPlayerAdapter.kt`, `audio/CrossfadeFilterAudioProcessor.kt` |
| SponsorBlock / RYD | `core/service/kotlinYtmusicScraper/.../models/{sponsorblock,ReturnYouTubeDislikeResponse}` |
| App Widget | `androidApp/.../ui/widget/MainAppWidget.kt` |
| Android Auto | `core/media/media3/.../service/SimpleMediaService.kt`, `callback/SimpleMediaSessionCallback.kt` |
| Wear companion | `wearApp/src/main/java/com/maxrave/simpmusic/wear/*` |
