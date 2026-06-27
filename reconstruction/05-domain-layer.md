# 05 — Domain Layer (`:domain` / `core/domain`)

> Reconstruction-grade documentation for the **Domain Layer** of SimpMusic.
> Module Gradle name: `:domain`. Path: `core/domain/`. Kotlin package root: `com.maxrave.domain`.
> This is the **contract layer**: it defines *what* the app can do (repository interfaces, the player abstraction, domain models/entities, the settings store contract, conversion utilities) without defining *how*. The `:data` layer and the platform media modules implement these interfaces; `:composeApp` (ViewModels/UI) consumes them via Koin.

---

## 1. Purpose & place in Clean Architecture

```
composeApp  ─►  domain  ─►  data  ─►  service/*  ─►  common
              (this doc)
```

- `:domain` sits between the UI/ViewModel layer and the `:data` implementations.
- **`composeApp` never imports `:data` directly.** It depends only on `:domain` interfaces + models; Koin injects `:data` implementations at runtime. This is the dependency-inversion seam of the whole app.
- The domain layer is a **Kotlin Multiplatform library** with `commonMain` only (no `androidMain`/`jvmMain`/`iosMain` code today — all source lives in `commonMain`, so the contracts are 100% platform-agnostic). Platform specifics live in the *implementations*, not here.
- The layer carries no business *behaviour* of its own beyond pure helper functions (extension converters, `Resource` wrappers, date helpers). Everything stateful (DB, network, players, DataStore) is behind an interface declared here.

### What lives here (scope)

| Sub-package | Contents |
|---|---|
| `repository/` | **16 repository interfaces** — the primary public API |
| `data/entities/**` | Room `@Entity` data classes (DB schema) + analytics entities & query projections |
| `data/model/**` | Plain domain models / DTOs grouped by feature (browse, home, search, spotify, streams, metadata, mood, canvas, account, cookie, update, network, intent, mediaService, download, ui) |
| `data/player/**` | `Generic*` player abstractions + `PlayerConstants` (zero Media3/VLCJ deps) |
| `data/type/**` | Marker interfaces for polymorphic UI lists (`HomeContentType`, `LibraryType`, `PlaylistType`, `RecentlyType`, `SearchResultType`) + `ChartItem` |
| `manager/DataStoreManager.kt` | The settings/preferences store **interface** (huge — every persisted setting) |
| `mediaservice/handler/**` | `MediaPlayerHandler`, `DownloadHandler` — high-level playback/queue + download orchestration contracts |
| `mediaservice/player/**` | `MediaPlayerInterface`, `MediaPlayerListener` — the low-level platform-abstracted player seam |
| `extension/AllExt.kt` | Date helpers + `GenericMediaItem`/`SongEntity`/`Track` converters + cookie/HTML utilities |
| `utils/` | `Resource`/`LocalResource`/`NoResponseResource`, `FilterState`, `ModelToEntity` (model↔entity converters) |

---

## 2. Build wiring (`core/domain/build.gradle.kts`)

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.ksp)                  // for Room schema processing of @Entity
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization) // for @Serializable models
}

kotlin {
    jvmToolchain(21)
    android { namespace = "com.maxrave.domain"; compileSdk = 37; minSdk = 26 }
    iosArm64 { binaries.framework { baseName = "domainKit" } }
    iosSimulatorArm64 { binaries.framework { baseName = "domainKit" } }
    jvm { }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlin.stdlib)
            implementation(libs.room.runtime)               // @Entity / @PrimaryKey / @ColumnInfo / @ForeignKey
            implementation(libs.kotlinx.serialization.json)  // @Serializable models
            implementation(projects.common)                  // :common (constants, e.g. MERGING_DATA_TYPE)
            api(libs.androidx.paging.common)                 // PagingData<...> exposed in LocalPlaylistRepository — note: api(), leaks to consumers
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
        // androidMain / iosMain / jvmMain are declared but EMPTY today
    }
}

tasks.withType<CompileArtProfileTask> { enabled = false }
```

**Reconstruction notes / gotchas:**
- Targets: `android`, `jvm` (desktop), `iosArm64`, `iosSimulatorArm64`. iOS frameworks are named `domainKit`.
- `androidx.paging.common` is exposed via **`api()`** (not `implementation`) because `LocalPlaylistRepository.getTracksPaging(...)` returns `Flow<PagingData<...>>`. Keep it `api` or consumers won't compile.
- Room is on the **commonMain** classpath. Entities are annotated here even though the actual Room DB/DAOs live in `:data`. KSP is applied so Room annotations resolve, but **no DAO/Database is generated in this module** — only the entity classes. The DB is assembled in `:data`.
- `kotlinx-datetime`'s `LocalDateTime` is used pervasively for timestamps (it comes transitively; the `now()` helper in `extension/AllExt.kt` produces it).
- `com.eygraber.uri.Uri` (KMP URI lib) is used by `GenericIntent` — transitively available.
- Only dependency on a sibling module is `:common`. The domain layer must **not** depend on `:data` or any `service/*` (strict rule).

---

## 3. Repository interfaces (the primary public API)

All 16 live in `com.maxrave.domain.repository`. Conventions:
- Read/observe operations return `Flow<...>`. Many one-shot DB writes are `suspend`.
- Network-backed reads are wrapped in `Resource<T>` (3-state: Success/Error, see §8). Local-only operations that need a Loading state use `LocalResource<T>`.
- IDs: `videoId` (song/track), `browseId` (album), `channelId` (artist), playlist `id` (String for YT, `Long` for local).

### 3.1 `SongRepository`
Song persistence + YouTube watch/related/download. Key signatures:
```kotlin
fun getAllSongs(limit: Int): Flow<List<SongEntity>>
suspend fun setInLibrary(videoId: String, inLibrary: LocalDateTime)
fun getSongsByListVideoId(listVideoId: List<String>): Flow<List<SongEntity>>
fun getDownloadedSongs(): Flow<List<SongEntity>?>
fun getDownloadingSongs(): Flow<List<SongEntity>?>
fun getPreparingSongs(): Flow<List<SongEntity>>
fun getDownloadedVideoIdListFromListVideoIdAsFlow(listVideoId: List<String>): Flow<List<String>>
fun getLikedSongs(): Flow<List<SongEntity>>
fun getCanvasSong(max: Int): Flow<List<SongEntity>>
fun getSongById(id: String): Flow<SongEntity?>
fun getSongAsFlow(id: String): Flow<SongEntity?>
fun insertSong(songEntity: SongEntity): Flow<Long>
fun updateThumbnailsSongEntity(thumbnail: String, videoId: String): Flow<Int>
suspend fun updateListenCount(videoId: String)
suspend fun resetTotalPlayTime(videoId: String)
suspend fun updateLikeStatus(videoId: String, likeStatus: Int)
fun updateSongInLibrary(inLibrary: LocalDateTime, videoId: String): Flow<Int>
suspend fun updateDurationSeconds(durationSeconds: Int, videoId: String)
fun getMostPlayedSongs(): Flow<List<SongEntity>>
suspend fun updateDownloadState(videoId: String, downloadState: Int)
suspend fun getRecentSong(limit: Int, offset: Int): List<SongEntity>
suspend fun insertSongInfo(songInfo: SongInfoEntity)
suspend fun getSongInfoEntity(videoId: String): Flow<SongInfoEntity?>
suspend fun recoverQueue(temp: List<Track>)
suspend fun removeQueue()
suspend fun getSavedQueue(): Flow<List<QueueEntity>?>
fun getContinueTrack(playlistId: String, continuation: String, fromPlaylist: Boolean = false): Flow<Pair<ArrayList<Track>?, String?>>
fun getSongInfo(videoId: String): Flow<SongInfoEntity?>
suspend fun getLikeStatus(videoId: String): Flow<Boolean>
suspend fun addToYouTubeLiked(mediaId: String?): Flow<Int>
suspend fun removeFromYouTubeLiked(mediaId: String?): Flow<Int>
fun downloadToFile(track: Track, path: String, videoId: String, isVideo: Boolean): Flow<DownloadProgress>
fun getRelatedData(videoId: String): Flow<Resource<Pair<List<Track>, String?>>>          // pair = tracks, continuation
fun getRadioFromEndpoint(endpoint: YouTubeWatchEndpoint): Flow<Resource<Pair<List<Track>, String?>>>
```
Note the convention `Pair<List<Track>, String?>` = (tracks, continuation token).

### 3.2 `HomeRepository`
Home feed, charts, moods & genres. Network-backed → `Resource`.
```kotlin
fun getHomeData(params: String? = null, viewString: String, songString: String): Flow<Resource<Pair<String?, List<HomeItem>>>>  // pair = continueParam, items
fun getHomeDataContinue(continueParam: String, viewString: String, songString: String): Flow<Resource<Pair<String?, List<HomeItem>>>>
fun getNewRelease(newReleaseString: String, musicVideoString: String): Flow<Resource<List<HomeItem>>>
fun getChartData(countryCode: String = "KR"): Flow<Resource<Chart>>
fun getMoodAndMomentsData(): Flow<Resource<Mood>>
fun getGenreData(params: String): Flow<Resource<GenreObject>>
fun getMoodData(params: String): Flow<Resource<MoodsMomentObject>>
```
`viewString`/`songString`/`newReleaseString`/`musicVideoString` are localized label strings passed *down from the UI* (so the data layer can label sections without owning string resources).

### 3.3 `StreamRepository`
Stream URL resolution + YouTube playback tracking + SponsorBlock + format cache.
```kotlin
suspend fun insertNewFormat(newFormat: NewFormatEntity)
fun getNewFormat(videoId: String): Flow<NewFormatEntity?>
suspend fun getFormatFlow(videoId: String): Flow<NewFormatEntity?>
suspend fun updateFormat(videoId: String)
fun getStream(dataStoreManager: DataStoreManager, videoId: String, isDownloading: Boolean, isVideo: Boolean, muxed: Boolean = false): Flow<String?>  // returns playable URL
fun initPlayback(playback: String, atr: String, watchTime: String, cpn: String, playlistId: String?): Flow<Pair<Int, Float>>
fun updateWatchTimeFull(watchTime: String, cpn: String, playlistId: String?): Flow<Int>
fun updateWatchTime(playbackTrackingVideostatsWatchtimeUrl: String, watchTimeList: ArrayList<Float>, cpn: String, playlistId: String?): Flow<Int>
fun getSkipSegments(videoId: String): Flow<Resource<List<SponsorSkipSegments>>>
fun getFullMetadata(videoId: String): Flow<Resource<Track>>
fun is403Url(url: String): Flow<Boolean>     // detect expired/forbidden stream URLs → triggers re-fetch
suspend fun invalidateFormat(videoId: String)
```
`DataStoreManager` is **passed in** to `getStream` (so the data layer reads quality/proxy settings without a hard dependency on a concrete DataStore). `cpn`/`atr`/`watchTime` are YouTube playback-tracking parameters; `muxed` selects m3u8/mp4 combined A/V.

### 3.4 `LocalPlaylistRepository`
The largest interface — local playlists + bidirectional YouTube playlist sync + paging. Notable signatures:
```kotlin
fun getLocalPlaylist(id: Long): Flow<LocalResource<LocalPlaylistEntity?>>
fun getAllLocalPlaylists(): Flow<List<LocalPlaylistEntity>>
suspend fun updateLocalPlaylistTracks(tracks: List<String>, id: Long)
suspend fun updateLocalPlaylistDownloadState(downloadState: Int, id: Long)
suspend fun updateLocalPlaylistYouTubePlaylistSyncState(id: Long, syncState: Int)
suspend fun insertPairSongLocalPlaylist(pairSongLocalPlaylist: PairSongLocalPlaylist)
fun getPlaylistPairSongByListPosition(playlistId: Long, listPosition: List<Int>): Flow<List<PairSongLocalPlaylist>?>
fun getPlaylistPairSongByOffset(playlistId: Long, offset: Int, filterState: FilterState): Flow<List<PairSongLocalPlaylist>?>
fun getPlaylistPairSongByTime(playlistId: Long, filterState: FilterState, localDateTime: LocalDateTime): Flow<List<PairSongLocalPlaylist>?>
fun getPlaylistPairOfSong(playlistId: Long, videoId: String): Flow<PairSongLocalPlaylist?>
fun changePositionOfSongInPlaylist(playlistId: Long, videoId: String, newPosition: Int): Flow<String>
fun moveItemInSyncedPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int): Flow<LocalResource<String>>  // moves on YT + local DB
fun downloadStateFlow(id: Long): Flow<Int>
fun getAllDownloadingLocalPlaylists(): Flow<List<LocalPlaylistEntity>>
fun listTrackFlow(id: Long): Flow<List<String>>
fun getTracksPaging(id: Long, filter: FilterState): Flow<PagingData<Pair<SongEntity, PairSongLocalPlaylist>>>  // Paging3
suspend fun getFullPlaylistTracks(id: Long): List<SongEntity>
suspend fun getListTrackVideoId(id: Long): List<String>
fun insertLocalPlaylist(localPlaylist: LocalPlaylistEntity, successMessage: String): Flow<LocalResource<String>>
fun deleteLocalPlaylist(id: Long, successMessage: String): Flow<LocalResource<String>>
fun updateTitleLocalPlaylist(id: Long, newTitle: String, updatedMessage: String, updatedYtMessage: String, errorMessage: String): Flow<LocalResource<String>>
fun updateThumbnailLocalPlaylist(id: Long, newThumbnail: String, successMessage: String): Flow<LocalResource<String>>
fun updateDownloadState(id: Long, downloadState: Int, successMessage: String): Flow<LocalResource<String>>
fun syncYouTubePlaylistToLocalPlaylist(playlist: PlaylistState, tracks: List<Track>, successMessage: String, errorMessage: String): Flow<LocalResource<String>>
fun syncLocalPlaylistToYouTubePlaylist(playlistId: Long, successMessage: String, errorMessage: String): Flow<LocalResource<String>>
fun unsyncLocalPlaylist(id: Long, successMessage: String): Flow<LocalResource<String>>
fun updateSyncState(id: Long, syncState: Int, successMessage: String): Flow<LocalResource<String>>
fun updateYouTubePlaylistId(id: Long, youtubePlaylistId: String, successMessage: String): Flow<LocalResource<String>>
fun updateListTrackSynced(id: Long): Flow<Boolean>
fun addTrackToLocalPlaylist(id: Long, song: SongEntity, successMessage: String, updatedYtMessage: String, errorMessage: String): Flow<LocalResource<String>>
fun removeTrackFromLocalPlaylist(id: Long, song: SongEntity, successMessage: String, updatedYtMessage: String, errorMessage: String): Flow<LocalResource<String>>
fun getSuggestionsTrackForPlaylist(id: Long): Flow<LocalResource<Pair<String?, List<Track>>>>
fun reloadSuggestionPlaylist(reloadParams: String): Flow<LocalResource<Pair<String?, List<Track>>>>
fun getYouTubeSetVideoId(youtubePlaylistId: String): Flow<List<SetVideoIdEntity>>
fun addYouTubePlaylistItem(youtubePlaylistId: String, videoId: String): Flow<LocalResource<String>>
```
**Pattern:** mutation methods accept *pre-localized* `successMessage`/`errorMessage`/`updatedYtMessage` strings and echo them back inside `LocalResource.Success`/`Error` — the UI shows them as toasts. `FilterState` drives ordering. Sorting/positioning uses the `PairSongLocalPlaylist` join entity (`position` column = custom order).

### 3.5 `PlaylistRepository`
YouTube playlists, radios, charts, "Your YouTube playlists", "Mixed for you".
```kotlin
fun getAllPlaylists(limit: Int): Flow<List<PlaylistEntity>>
fun getPlaylist(id: String): Flow<PlaylistEntity?>
fun getLikedPlaylists(): Flow<List<PlaylistEntity>>
suspend fun insertPlaylist(playlistEntity: PlaylistEntity)
suspend fun insertAndReplacePlaylist(playlistEntity: PlaylistEntity)
suspend fun insertRadioPlaylist(playlistEntity: PlaylistEntity)
suspend fun updatePlaylistLiked(playlistId: String, likeStatus: Int)
suspend fun updatePlaylistInLibrary(inLibrary: LocalDateTime, playlistId: String)
suspend fun updatePlaylistDownloadState(playlistId: String, downloadState: Int)
fun getAllDownloadedPlaylist(): Flow<List<PlaylistType>>
fun getAllDownloadingPlaylist(): Flow<List<PlaylistType>>
fun getRadio(radioId: String, defaultDescription: String, radioString: String, viewString: String, originalTrack: SongEntity? = null, artist: ArtistEntity? = null): Flow<Resource<Pair<PlaylistBrowse, String?>>>
fun getRDATRadioData(radioId: String, viewString: String): Flow<Resource<Pair<PlaylistBrowse, String?>>>
fun getFullPlaylistData(playlistId: String, viewString: String): Flow<Resource<PlaylistBrowse>>
fun getPlaylistData(playlistId: String, viewString: String): Flow<Resource<Pair<PlaylistBrowse, String?>>>
fun getLibraryPlaylist(): Flow<List<PlaylistsResult>?>
fun getMixedForYou(): Flow<List<PlaylistsResult>?>
fun updateYourYouTubePlaylistTitle(playlistId: String, newTitle: String): Flow<Resource<String>>
suspend fun insertYourYouTubePlaylist(yourYouTubePlaylist: YourYouTubePlaylistList)
fun getYourYouTubePlaylistList(emailPageId: String): Flow<YourYouTubePlaylistList?>  // emailPageId = "${email}_${pageId}"
suspend fun deleteAllYourYouTubePlaylist()
fun getChartPlaylist(): Flow<Resource<List<ChartItem>>>   // country code -> YT playlist id
```

### 3.6 `AlbumRepository`
```kotlin
fun getAllAlbums(limit: Int): Flow<List<AlbumEntity>>
fun getAlbum(id: String): Flow<AlbumEntity?>
fun getAlbumAsFlow(id: String): Flow<AlbumEntity?>
fun getLikedAlbums(): Flow<List<AlbumEntity>>
fun insertAlbum(albumEntity: AlbumEntity): Flow<Long>
suspend fun updateAlbumLiked(albumId: String, likeStatus: Int)
suspend fun updateAlbumInLibrary(inLibrary: LocalDateTime, albumId: String)
suspend fun updateAlbumDownloadState(albumId: String, downloadState: Int)
suspend fun insertFollowedArtistSingleAndAlbum(followedArtistSingleAndAlbum: FollowedArtistSingleAndAlbum)
suspend fun deleteFollowedArtistSingleAndAlbum(channelId: String)
suspend fun getAllFollowedArtistSingleAndAlbums(): Flow<List<FollowedArtistSingleAndAlbum>?>
suspend fun getFollowedArtistSingleAndAlbum(channelId: String): Flow<FollowedArtistSingleAndAlbum?>
fun getAlbumData(browseId: String): Flow<Resource<AlbumBrowse>>
fun getAlbumMore(browseId: String, params: String): Flow<Pair<String, List<AlbumsResult>>?>
```

### 3.7 `ArtistRepository`
```kotlin
fun getAllArtists(limit: Int): Flow<List<ArtistEntity>>
fun getArtistById(id: String): Flow<ArtistEntity?>
suspend fun insertArtist(artistEntity: ArtistEntity)
suspend fun updateArtistImage(channelId: String, thumbnail: String)
suspend fun updateFollowedStatus(channelId: String, followedStatus: Int)
fun getFollowedArtists(): Flow<List<ArtistEntity>>
suspend fun updateArtistInLibrary(inLibrary: LocalDateTime, channelId: String)
fun getArtistData(channelId: String): Flow<Resource<ArtistBrowse>>
```

### 3.8 `SearchRepository`
```kotlin
fun getSearchHistory(): Flow<List<SearchHistory>>
fun insertSearchHistory(searchHistory: SearchHistory): Flow<Long>
suspend fun deleteSearchHistory()
fun getSearchDataSong(query: String): Flow<Resource<ArrayList<SongsResult>>>
fun getSearchDataVideo(query: String): Flow<Resource<ArrayList<VideosResult>>>
fun getSearchDataPodcast(query: String): Flow<Resource<ArrayList<PlaylistsResult>>>
fun getSearchDataFeaturedPlaylist(query: String): Flow<Resource<ArrayList<PlaylistsResult>>>
fun getSearchDataArtist(query: String): Flow<Resource<ArrayList<ArtistsResult>>>
fun getSearchDataAlbum(query: String): Flow<Resource<ArrayList<AlbumsResult>>>
fun getSearchDataPlaylist(query: String): Flow<Resource<ArrayList<PlaylistsResult>>>
fun getSuggestQuery(query: String): Flow<Resource<SearchSuggestions>>
```

### 3.9 `AccountRepository`
Google/YouTube account & cookie management.
```kotlin
fun getAccountInfo(cookie: String): Flow<List<AccountInfo>>
fun getYouTubeCookie(): String?
fun insertGoogleAccount(googleAccountEntity: GoogleAccountEntity): Flow<Long>
fun getGoogleAccounts(): Flow<List<GoogleAccountEntity>?>
fun getUsedGoogleAccount(): Flow<GoogleAccountEntity?>
suspend fun deleteGoogleAccount(email: String)
fun updateGoogleAccountUsed(email: String, isUsed: Boolean): Flow<Int>
```

### 3.10 `LyricsCanvasRepository`
Lyrics from multiple providers + Spotify Canvas + AI translation + crowd-sourced "SimpMusic Lyrics" DB. (Provider keys live in `DataStoreManager.Values`.)
```kotlin
fun getSavedLyrics(videoId: String): Flow<LyricsEntity?>
suspend fun insertLyrics(lyricsEntity: LyricsEntity)
suspend fun insertTranslatedLyrics(translatedLyrics: TranslatedLyricsEntity)
fun getSavedTranslatedLyrics(videoId: String, language: String): Flow<TranslatedLyricsEntity?>
suspend fun removeTranslatedLyrics(videoId: String, language: String)
fun getYouTubeCaption(preferLang: String, videoId: String): Flow<Resource<Pair<Lyrics, Lyrics?>>>  // (original, translated?)
fun getCanvas(dataStoreManager: DataStoreManager, videoId: String, duration: Int): Flow<Resource<CanvasResult>>
suspend fun updateCanvasUrl(videoId: String, canvasUrl: String)
suspend fun updateCanvasThumbUrl(videoId: String, canvasThumbUrl: String)
fun getSpotifyLyrics(dataStoreManager: DataStoreManager, query: String, duration: Int?): Flow<Resource<Lyrics>>
fun getLrclibLyricsData(sartist: String, strack: String, duration: Int?): Flow<Resource<Lyrics>>
fun getBetterLyrics(artist: String, track: String, duration: Int?): Flow<Resource<Lyrics>>
fun getAITranslationLyrics(lyrics: Lyrics, targetLanguage: String): Flow<Resource<Lyrics>>
fun getSimpMusicLyrics(videoId: String): Flow<Resource<Lyrics>>
fun getSimpMusicTranslatedLyrics(videoId: String, language: String): Flow<Resource<Lyrics>>
fun voteSimpMusicLyrics(lyricsId: String, upvote: Boolean): Flow<Resource<String>>
fun voteSimpMusicTranslatedLyrics(translatedLyricsId: String, upvote: Boolean): Flow<Resource<String>>
fun insertSimpMusicLyrics(dataStoreManager: DataStoreManager, track: Track, duration: Int, lyrics: Lyrics): Flow<Resource<String>>
fun insertSimpMusicTranslatedLyrics(dataStoreManager: DataStoreManager, track: Track, translatedLyrics: Lyrics, language: String): Flow<Resource<String>>
```

### 3.11 `PodcastRepository`
```kotlin
fun getPodcastData(podcastId: String): Flow<Resource<PodcastBrowse>>
fun insertPodcast(podcastsEntity: PodcastsEntity): Flow<Long>
fun insertEpisodes(episodes: List<EpisodeEntity>): Flow<List<Long>>
fun getPodcastWithEpisodes(podcastId: String): Flow<PodcastWithEpisodes?>
fun getAllPodcasts(limit: Int): Flow<List<PodcastsEntity>>
fun getAllPodcastWithEpisodes(): Flow<List<PodcastWithEpisodes>>
fun getPodcast(podcastId: String): Flow<PodcastsEntity?>
fun getEpisode(videoId: String): Flow<EpisodeEntity?>
fun deletePodcast(podcastId: String): Flow<Int>
fun favoritePodcast(podcastId: String, favorite: Boolean): Flow<Boolean>
fun getPodcastEpisodes(podcastId: String): Flow<List<EpisodeEntity>>
fun getFavoritePodcasts(): Flow<List<PodcastsEntity>>
fun updatePodcastInLibraryNow(id: String): Flow<Int>
```

### 3.12 `AnalyticsRepository`
Local listening analytics (playback events + per-artist rows + Top-N projections).
```kotlin
suspend fun insertPlaybackEvent(videoId: String, channelIds: List<String>, albumBrowseId: String?, durationSecond: Long, listenedSecond: Long): Flow<Long>
suspend fun getPlaybackEventsByOffset(offset: Int, limit: Int): Flow<List<PlaybackEventEntity>>
suspend fun getPlaybackEventsByOffsetAndTimestamp(offset: Int, limit: Int, cutoffTimestamp: LocalDateTime): Flow<List<PlaybackEventEntity>>
suspend fun deleteOldPlaybackEvents(cutoffTimestamp: LocalDateTime)
suspend fun queryTopPlayedSongsLastXDays(x: Int): Flow<List<TopPlayedTracks>>
suspend fun queryTopPlayedSongsInRange(startTimestamp: LocalDateTime, endTimestamp: LocalDateTime): Flow<List<TopPlayedTracks>>
suspend fun queryTopArtistsLastXDays(x: Int): Flow<List<TopPlayedArtist>>
suspend fun queryTopArtistsInRange(startTimestamp: LocalDateTime, endTimestamp: LocalDateTime): Flow<List<TopPlayedArtist>>
suspend fun queryTopAlbumsLastXDays(x: Int): Flow<List<TopPlayedAlbum>>
suspend fun queryTopAlbumsInRange(startTimestamp: LocalDateTime, endTimestamp: LocalDateTime): Flow<List<TopPlayedAlbum>>
suspend fun getTotalPlaybackEventCount(): Flow<Long>
suspend fun getTotalEventArtistCount(): Flow<Long>
suspend fun getTotalListeningTimeInSeconds(): Flow<Long>
suspend fun getPlaybackEventCountInRange(startTimestamp: LocalDateTime, endTimestamp: LocalDateTime): Flow<Long>
```

### 3.13 `CommonRepository`
DB lifecycle, recently-played feed, notifications, cookie extraction from internal WebView DB.
```kotlin
fun init(cookiePath: String, dataStoreManager: DataStoreManager)
fun closeDatabase()
fun getDatabasePath(): String?
suspend fun databaseDaoCheckpoint()                    // WAL checkpoint (used before backup)
fun getAllRecentData(): Flow<List<RecentlyType>>       // polymorphic: songs/albums/artists/playlists
suspend fun insertNotification(notificationEntity: NotificationEntity)
suspend fun getAllNotifications(): Flow<List<NotificationEntity>?>
suspend fun deleteNotification(id: Long)
suspend fun writeTextToFile(text: String, filePath: String): Boolean
suspend fun getCookiesFromInternalDatabase(url: String, packageName: String): CookieItem
```

### 3.14 `CacheRepository`
```kotlin
suspend fun getCacheSize(cacheName: String): Long
fun clearCache(cacheName: String)
suspend fun getAllCacheKeys(cacheName: String): List<String>
```
`cacheName` distinguishes the player/song cache vs the canvas/download caches (named caches on the Media3/VLC side).

### 3.15 `SpotifyImportRepository`
Import a Spotify playlist into a local playlist by matching each Spotify track on YouTube Music. Emits typed progress.
```kotlin
fun getMyPlaylists(): Flow<LocalResource<List<SpotifyPlaylistSummary>>>      // needs active sp_dc session
fun importPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress>     // authed; accepts URL / spotify:playlist:{id} / raw id
fun importPublicPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress> // no auth; reads public embed page
```
Progress states are an explicit machine (see §6.4). Errors are stable keys (`SpotifyImportError`).

### 3.16 `UpdateRepository`
```kotlin
fun checkForGithubReleaseUpdate(): Flow<Resource<UpdateData>>
fun checkForFdroidUpdate(): Flow<Resource<UpdateData>>
```

---

## 4. The player abstraction seam (`mediaservice/`)

This is the most important platform-abstraction boundary in the app. Android implements it on top of Media3/ExoPlayer (`:media3`); Desktop on top of VLCJ (`:media-jvm`). **The domain layer references neither — it only knows `Generic*` types** (`data/player/`).

### 4.1 `MediaPlayerInterface` (`mediaservice/player/MediaPlayerInterface.kt`)
Low-level, ExoPlayer-shaped player contract. Note `int` constants come from `PlayerConstants` (NOT Media3).

**Playback control:**
```kotlin
fun play(); fun pause(); fun stop()
fun seekTo(positionMs: Long)
fun seekTo(mediaItemIndex: Int, positionMs: Long)
fun seekBack(); fun seekForward()
fun seekToNext(); fun seekToPrevious()
fun seekToPreviousMediaItem()  // ALWAYS goes to previous item; bypasses the 3-second "restart current" rule used by seekToPrevious()
fun prepare()
```
**Media item management:**
```kotlin
fun setMediaItem(mediaItem: GenericMediaItem)
fun addMediaItem(mediaItem: GenericMediaItem)
fun addMediaItem(index: Int, mediaItem: GenericMediaItem)
fun removeMediaItem(index: Int)
fun moveMediaItem(fromIndex: Int, toIndex: Int)
fun clearMediaItems()
fun replaceMediaItem(index: Int, mediaItem: GenericMediaItem)
fun getMediaItemAt(index: Int): GenericMediaItem?
fun getCurrentMediaTimeLine(): List<GenericMediaItem>
fun getUnshuffledIndex(shuffledIndex: Int): Int     // maps shuffled order back to original
```
**State (read-only properties):**
```kotlin
val isPlaying: Boolean
val currentPosition: Long
val duration: Long
val bufferedPosition: Long
val bufferedPercentage: Int
val currentMediaItem: GenericMediaItem?
val currentMediaItemIndex: Int
val mediaItemCount: Int
val contentPosition: Long
val playbackState: Int               // PlayerConstants.STATE_*
fun hasNextMediaItem(): Boolean
fun hasPreviousMediaItem(): Boolean
```
**Mutable modes / audio:**
```kotlin
var shuffleModeEnabled: Boolean
var repeatMode: Int                  // PlayerConstants.REPEAT_MODE_*
var playWhenReady: Boolean
var playbackParameters: GenericPlaybackParameters
val audioSessionId: Int
var volume: Float
var skipSilenceEnabled: Boolean
```
**Listeners / lifecycle:**
```kotlin
fun addListener(listener: MediaPlayerListener)
fun removeListener(listener: MediaPlayerListener)
fun release()
```

### 4.2 `MediaPlayerListener` (`mediaservice/player/MediaPlayerListener.kt`)
All methods have empty default bodies (subscribe to only what you need):
```kotlin
fun onPlaybackStateChanged(playbackState: Int) {}
fun onIsPlayingChanged(isPlaying: Boolean) {}
fun onMediaItemTransition(mediaItem: GenericMediaItem?, reason: Int) {}
fun onTimelineChanged(list: List<GenericMediaItem>, reason: String) {}
fun onTracksChanged(tracks: GenericTracks) {}
fun onPlayerError(error: PlayerError) {}
fun shouldOpenOrCloseEqualizerIntent(shouldOpen: Boolean) {}
fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean, list: List<GenericMediaItem>) {}
fun onRepeatModeChanged(repeatMode: Int) {}
fun onIsLoadingChanged(isLoading: Boolean) {}
fun onCrossfadeStateChanged(isCrossfading: Boolean) {}   // emitted by crossfade-capable adapters
fun onVolumeChanged(volume: Float) {}
```

### 4.3 `MediaPlayerHandler` (`mediaservice/handler/MediaPlayerHandler.kt`)
**The orchestrator.** Wraps a `MediaPlayerInterface` and adds queue management, radio/auto-mix, like/dislike, sleep timer, SponsorBlock, format tracking, recent-song restore, etc. Exposes everything to ViewModels as `StateFlow`s. This is the single biggest contract in the layer.

**Exposed state:**
```kotlin
val player: MediaPlayerInterface
val simpleMediaState: StateFlow<SimpleMediaState>
val nowPlaying: StateFlow<GenericMediaItem?>
val queueData: StateFlow<QueueData?>
val controlState: StateFlow<ControlState>
val nowPlayingState: StateFlow<NowPlayingTrackState>
val sleepTimerState: StateFlow<SleepTimerState>
val skipSegments: StateFlow<List<SponsorSkipSegments>?>
val format: StateFlow<NewFormatEntity?>
val currentSongIndex: StateFlow<Int>
```
**Callbacks (set by the service/host):**
```kotlin
var onUpdateNotification: (List<GenericCommandButton>) -> Unit
var pushPlayerError: (PlayerError) -> Unit
var showToast: (ToastType) -> Unit
```
**Operations (selected):**
```kotlin
suspend fun onPlayerEvent(playerEvent: PlayerEvent)
fun toggleRadio(); fun toggleLike(); fun like(liked: Boolean)
fun resetSongAndQueue()
fun sleepStart(minutes: Int); fun sleepStop()
fun removeMediaItem(position: Int)
fun addMediaItem(mediaItem: GenericMediaItem, playWhenReady: Boolean = true)
fun clearMediaItems(); fun addMediaItemList(mediaItemList: List<GenericMediaItem>)
fun playMediaItemInMediaSource(index: Int)
fun currentSongIndex(): Int
fun currentOrderIndex(): Int                          // index within the (possibly shuffled) QueueData
suspend fun swap(from: Int, to: Int)
fun resetCrossfade()
fun shufflePlaylist(randomTrackIndex: Int = 0)
fun loadMore(); fun getRelated(videoId: String)
fun setQueueData(queueData: QueueData.Data)
fun getCurrentMediaItem(): GenericMediaItem?
suspend fun moveItemUp(position: Int); suspend fun moveItemDown(position: Int)
fun addFirstMediaItemToIndex(mediaItem: GenericMediaItem?, index: Int)
fun reset()
suspend fun load(downloaded: Int = 0, index: Int? = null)
suspend fun loadMoreCatalog(listTrack: ArrayList<Track>, isAddToQueue: Boolean = false)
suspend fun updateCatalog(downloaded: Int = 0, index: Int? = null): Boolean
fun addQueueToPlayer()
fun loadPlaylistOrAlbum(index: Int? = null)
fun setCurrentSongIndex(index: Int)
suspend fun playNext(track: Track)
suspend fun <T> loadMediaItem(anyTrack: T, type: String, index: Int? = null)
fun getPlayerDuration(): Long; fun getProgress(): Long
fun startProgressUpdate(); fun stopProgressUpdate()
fun startBufferedUpdate(); fun stopBufferedUpdate()
fun mayBeNormalizeVolume()
fun mayBeSaveRecentSong(runBlocking: Boolean = false)
fun mayBeSavePlaybackState(); fun mayBeRestoreQueue()
fun shouldReleaseOnTaskRemoved(): Boolean
fun release()
```

### 4.4 `DownloadHandler` (`mediaservice/handler/DownloadHandler.kt`)
High-level download orchestration (mirrors Media3's `DownloadManager` states).
```kotlin
interface DownloadHandler {
    suspend fun downloadTrack(videoId: String, title: String, thumbnail: String)
    fun removeDownload(videoId: String)
    fun removeAllDownloads()
    val downloads: StateFlow<Map<String, Pair<Download?, Download?>>>  // videoId -> (audioDownload, videoDownload)
    val downloadTask: StateFlow<Map<String, Int>>                      // videoId -> overall state
    companion object State {           // copied from Media3 so domain has no Media3 dep
        const val STATE_QUEUED = 0; const val STATE_STOPPED = 1; const val STATE_DOWNLOADING = 2
        const val STATE_COMPLETED = 3; const val STATE_FAILED = 4; const val STATE_REMOVING = 5
        const val STATE_RESTARTING = 7
    }
    data class Download(val state: Int)
}
```

---

## 5. Player data wrappers (`data/player/`) — zero-dependency Media3 shadows

These exist so the domain layer (and `:composeApp`) never touch `androidx.media3.*` or VLCJ types. Adapters translate to/from them.

| Type | Definition |
|---|---|
| `GenericMediaItem` | `data class(mediaId: String, uri: String?, metadata: GenericMediaMetadata, customCacheKey: String? = null)`; `companion EMPTY` |
| `GenericMediaMetadata` | `data class(title, artist, albumTitle, artworkUri, description : String? = null each)`; `companion EMPTY`. `description` carries the SONG/VIDEO discriminator (see §9) |
| `GenericPlaybackParameters` | `data class(speed: Float = 1f, pitch: Float = 1f)`; `companion DEFAULT` |
| `GenericTracks` | `data class(groups: List<GenericTrackGroup>)`; inner `GenericTrackGroup(trackCount: Int)` |
| `GenericCommandButton` | `sealed class` → `Like(isLiked)`, `Shuffle(isShuffled)`, `Repeat(repeatState: RepeatState)`, `Radio` (object). Maps to notification action buttons |
| `PlayerError` | `data class(errorCode: Int, errorCodeName: String, message: String?)` |
| `PlayerEvents` | `data class(eventFlags: Int)` + `containsAny(vararg Int)` / `contains(Int)` bitmask helpers |
| `PlayerConstants` | `object` of Media3-mirrored ints (see below) |

`PlayerConstants` values (mirror Media3 so behaviour is identical):
```
STATE_IDLE=1  STATE_BUFFERING=2  STATE_READY=3  STATE_ENDED=4
REPEAT_MODE_OFF=0  REPEAT_MODE_ONE=1  REPEAT_MODE_ALL=2
MEDIA_ITEM_TRANSITION_REASON_REPEAT=0  ..._AUTO=1  ..._SEEK=2  ..._PLAYLIST_CHANGED=3
ERROR_CODE_TIMEOUT=1003   AUDIO_SESSION_ID_UNSET=0   SELECTION_FLAG_DEFAULT=1
```

---

## 6. State machines & sealed hierarchies (defined alongside `MediaPlayerHandler`)

### 6.1 `PlayerEvent` (user/UI intents → `onPlayerEvent`)
`sealed class`: `PlayPause`, `Backward`, `Forward`, `Stop`, `Next`, `Previous`, `SkipToPrevious` (bypasses the 3-s restart), `Shuffle`, `Repeat`, `ToggleLike`, `UpdateProgress(newProgress: Float)`, `UpdateVolume(newVolume: Float)`.

### 6.2 `SimpleMediaState` (player lifecycle the UI renders)
`sealed class`: `Initial`, `Ended`, `Ready(duration: Long)`, `Loading(bufferedPercentage: Int, duration: Long)`, `Progress(progress: Long)`, `Buffering(position: Long)`.

### 6.3 `RepeatState`
`sealed class`: `None`, `All`, `One`. (Distinct from the int `PlayerConstants.REPEAT_MODE_*`; `GenericCommandButton.Repeat` uses this richer type.)

### 6.4 `SpotifyImportProgress` (`data/model/spotify/SpotifyImportProgress.kt`)
```
Initializing
→ FetchingTracks(playlistName, fetched, total)
→ Matching(playlistName, processed, total, matched)   // emitted repeatedly
→ Completed(localPlaylistId, playlistName, total, matched)   // terminal
| Failed(error: SpotifyImportError, message: String? = null) // terminal
```
`enum SpotifyImportError`: `NOT_LOGGED_IN, INVALID_URL, PLAYLIST_NOT_FOUND, NETWORK, RATE_LIMITED, NO_TRACKS_MATCHED, UNKNOWN`.

### 6.5 Handler value/state classes
```kotlin
data class ControlState(isPlaying, isShuffle, repeatState: RepeatState, isLiked, isNextAvailable, isPreviousAvailable, isCrossfading: Boolean, volume: Float /*0..1*/)
data class NowPlayingTrackState(mediaItem: GenericMediaItem, track: Track?, songEntity: SongEntity?) {
    fun isNotEmpty(): Boolean = this != initial()
    companion object { fun initial() = NowPlayingTrackState(GenericMediaItem.EMPTY, null, null) }
}
data class SleepTimerState(isDone: Boolean, timeRemaining: Int)
sealed class ToastType { object ExplicitContent; data class PlayerError(error: String) }
```

### 6.6 `QueueData` — the queue model
```kotlin
data class QueueData(queueState: StateSource = STATE_CREATED, data: Data = Data()) {
    data class Data(
        listTracks: List<Track> = arrayListOf(),
        firstPlayedTrack: Track? = null,
        playlistId: String? = null,
        playlistName: String? = null,
        playlistType: PlaylistType? = null,   // note: the ENUM below, not the marker interface
        continuation: String? = null,
    )
    enum class StateSource { STATE_CREATED, STATE_INITIALIZING, STATE_INITIALIZED, STATE_ERROR }
    // immutable helpers (return copies): addTrackList, addToIndex, removeFirstTrackForPlaylistAndAlbum,
    //   removeTrackWithIndex, setContinuation
    // predicates: isLocalPlaylist(), isRadio(), isPlaylist()
}
enum class PlaylistType { PLAYLIST, LOCAL_PLAYLIST, RADIO }   // <-- handler-local enum
```
> ⚠️ **Name collision:** `QueueData` uses a *local* `enum class PlaylistType { PLAYLIST, LOCAL_PLAYLIST, RADIO }` declared in the same file as `MediaPlayerHandler`. This is **different** from `com.maxrave.domain.data.type.PlaylistType` (the marker *interface* with `enum Type { YOUTUBE_PLAYLIST, RADIO, LOCAL, ALBUM, PODCAST }`). Keep them separate when rebuilding.

---

## 7. Domain entities (`data/entities/**`) — the Room DB schema

These are `@Entity` data classes annotated in `:domain` but assembled into the Room DB by `:data`. `List<...>` / `Map<...>` / `LocalDateTime` fields rely on TypeConverters defined in `:data`. `now()` (from `extension/AllExt.kt`) is the default for timestamp columns. Several entities implement the `data/type` marker interfaces so they can be mixed into polymorphic UI lists.

| Entity (`@Entity tableName`) | Primary key | Fields (type) | Marker interfaces |
|---|---|---|---|
| **SongEntity** (`song`) | `videoId: String=""` | `albumId:String?, albumName:String?, artistId:List<String>?, artistName:List<String>?, duration:String, durationSeconds:Int, isAvailable:Boolean, isExplicit:Boolean, likeStatus:String, thumbnails:String?, title:String, videoType:String, category:String?, resultType:String?, liked:Boolean=false, totalPlayTime:Long=0, downloadState:Int=0, favoriteAt:LocalDateTime?=now(), downloadedAt:LocalDateTime?=now(), inLibrary:LocalDateTime=now(), canvasUrl:String?, canvasThumbUrl:String?` | `RecentlyType` (→ SONG) |
| **AlbumEntity** (`album`) | `browseId: String=""` | `artistId:List<String?>?, artistName:List<String>?, audioPlaylistId:String, description:String, duration:String?, durationSeconds:Int, thumbnails:String?, title:String, trackCount:Int, tracks:List<String>?, type:String, year:String?, liked:Boolean=false, inLibrary, favoriteAt?, downloadedAt?, downloadState:Int=0` | `PlaylistType`(→ALBUM), `RecentlyType`(→ALBUM) |
| **ArtistEntity** (`artist`) | `channelId: String` | `name:String, thumbnails:String?, followed:Boolean=false, followedAt:LocalDateTime?=now(), inLibrary:LocalDateTime=now()` | `RecentlyType`(→ARTIST), `ArtistType` |
| **PlaylistEntity** (`playlist`) | `id: String=""` | `author:String?, description:String, duration:String, durationSeconds:Int, privacy:String="PRIVATE", thumbnails:String, title:String, trackCount:Int, tracks:List<String>?, year:String?, liked, inLibrary, favoriteAt?, downloadedAt?, downloadState:Int` | `PlaylistType` (RADIO if id starts `RDEM`/`RDAMVM`/`RDAT` else YOUTUBE_PLAYLIST), `RecentlyType`(→PLAYLIST) |
| **LocalPlaylistEntity** (`local_playlist`) | `id: Long=0` (autoGen) | `title:String, thumbnail:String?, inLibrary, downloadedAt?, downloadState:Int, youtubePlaylistId:String?, syncState:Int (ColumnInfo "youtube_sync_state" default 0), tracks:List<String>?` | `PlaylistType`(→LOCAL), `HomeContentType`. Nested `object YouTubeSyncState { NotSynced=0, Syncing=1, Synced=2 }` |
| **PairSongLocalPlaylist** (`pair_song_local_playlist`) | `id: Int=0` (autoGen) | `playlistId:Long (indexed, FK→local_playlist.id CASCADE), songId:String (indexed, FK→song.videoId CASCADE), position:Int=0, inPlaylist:LocalDateTime=now()` | — (join/order table) |
| **QueueEntity** (`queue`) | `queueId: Long=0` | `listTrack: List<Track>` | — |
| **NewFormatEntity** (`new_format`) | `videoId: String` | `itag:Int, mimeType:String?, codecs:String?, bitrate:Int?, sampleRate:Int?, contentLength:Long?, loudnessDb:Float?, lengthSeconds:Int?, playbackTrackingVideostatsPlaybackUrl:String?, playbackTrackingAtrUrl:String?, playbackTrackingVideostatsWatchtimeUrl:String?, expiredTime:LocalDateTime=now() (ColumnInfo "expired_time" default 0), cpn:String?, audioUrl:String?, videoUrl:String?, bpm:Int?=null, musicKey:String?=null (col "music_key"), keyScale:String?=null` (last three = Tidal AutoMix metadata) | — |
| **SongInfoEntity** (`song_info`) | `videoId: String` | `author:String?, authorId:String?, authorThumbnail:String?, description:String?, subscribers:String?, viewCount:Int?, uploadDate:String?, like:Int?, dislike:Int?` | — |
| **LyricsEntity** (`lyrics`) | `videoId: String` | `error:Boolean, lines:List<Line>?, syncType:String?` | — |
| **TranslatedLyricsEntity** (`translated_lyrics`) | `videoId: String` | `language:String="en", error:Boolean, lines:List<Line>?, syncType:String?` | — |
| **SearchHistory** (`search_history`) | `query: String` | (just the query) | — |
| **GoogleAccountEntity** (default name) | `email: String=""` | `name:String="", thumbnailUrl:String="", pageId:String?, cache:String?, isUsed:Boolean=false, netscapeCookie:String?` | — |
| **NotificationEntity** (`notification`) | `id: Long=0` (autoGen) | `channelId:String, thumbnail:String?, name:String, single:List<Map<String,String>>, album:List<Map<String,String>>, time:LocalDateTime=now()` | — |
| **FollowedArtistSingleAndAlbum** (`followed_artist_single_and_album`) | `channelId: String` | `name:String, single:List<Map<String,String>>, album:List<Map<String,String>>` | — |
| **SetVideoIdEntity** (`set_video_id`, composite PK `[videoId, youtubePlaylistId]`) | composite | `videoId:String="", setVideoId:String?, youtubePlaylistId:String=""` | — |
| **YourYouTubePlaylistList** (`your_youtube_playlist_list`) | `emailPageId: String` (`{email}_{pageId}`) | `listBrowseIds:List<String>` | — |
| **PodcastsEntity** (`podcast_table`) | `podcastId: String` | `title, authorId, authorName, authorThumbnail:String?, description:String?, thumbnail:String?, isFavorite:Boolean=false, inLibrary, favoriteTime:LocalDateTime?, listEpisodes:List<String>` | `RecentlyType`(→PLAYLIST), `PlaylistType`(→PODCAST) |
| **EpisodeEntity** (`podcast_episode_table`) | `videoId: String` | `podcastId:String (FK→podcast_table.podcastId CASCADE, indexed), title, authorName, authorId, description:String?, createdDay:String?, durationString:String?, thumbnail:String?` | — |
| **PodcastWithEpisodes** (Room relation, not an entity) | — | `@Embedded podcast: PodcastsEntity`, `@Relation episodes: List<EpisodeEntity>` | — |

Constants object: `DownloadState { STATE_NOT_DOWNLOADED=0, STATE_PREPARING=1, STATE_DOWNLOADING=2, STATE_DOWNLOADED=3 }`.

### Analytics entities (`data/entities/analytics/**`)
| Entity | Key | Fields |
|---|---|---|
| **PlaybackEventEntity** (`playback_event`) | `eventId: Long=0` autoGen | `timestamp:LocalDateTime=now(), videoId:String="", albumBrowseId:String?, durationSecond:Long=0, listenedSecond:Long=0` |
| **EventArtistEntity** (`event_artist`, composite PK `[eventId, channelId]`) | composite | `eventId:Long (FK→playback_event.eventId CASCADE), channelId:String, timestamp:LocalDateTime`; indices on `eventId`, `channelId`, `(timestamp,channelId)` |

Query projections (`data/entities/analytics/query/`, not entities — `@ColumnInfo`-mapped POJOs for DAO `@Query`):
`TopPlayedTracks(videoId, playCount:Int=0, totalListeningTime:Long)`, `TopPlayedArtist(channelId, playCount:Int)`, `TopPlayedAlbum(albumBrowseId, playCount:Int)`.

---

## 8. Result wrappers & utils (`utils/`)

### 8.1 `Resource<T>` (network, 2-state)
```kotlin
sealed class Resource<T>(val data: T?=null, val message: String?=null) {
    class Success<T>(data:T): Resource<T>(data)
    class Error<T>(message:String, data:T?=null): Resource<T>(data, message)
}
```
### 8.2 `LocalResource<T>` (local ops, 3-state incl. Loading)
```kotlin
sealed class LocalResource<T>(data, message) { Success(data); Error(message, data?); Loading() }
```
### 8.3 `NoResponseResource` (3-state, no payload): `Success`, `Error(message)`, `Loading`.

**Collector/builder helpers (all in `Resource.kt`):**
- `Flow<LocalResource<T>>.collectResource(onSuccess, onError, onLoading)` and `collectLatestResource(...)`.
- `Flow<NoResponseResource>.collectNoResponseResource(...)` / `collectLatestNoResponseResource(...)`.
- `wrapMessageResource(successMessage, dispatcher=IO, block)` → `Flow<LocalResource<String>>` (emits Loading → Success(msg)/Error).
- `wrapDataResource(dispatcher=IO, block)` → `Flow<LocalResource<T>>`.
- `wrapResultResource(dispatcher=IO, block: () -> Result<T>)` → one-shot `Flow<LocalResource<T>>`.
- `suspend forceNoReturn(dispatcher=IO, block)` = `withContext(dispatcher){ block() }`.

### 8.4 `FilterState`
`sealed class { CustomOrder, OlderFirst, NewerFirst, Title }` — drives local-playlist ordering. String keys live in `DataStoreManager.Values.LOCAL_PLAYLIST_FILTER_*`.

### 8.5 `ModelToEntity.kt` — model↔entity converters (pure functions)
A large set of mappers (no state). Key ones, with **non-obvious transformation logic**:

- `Track.toSongEntity()` — when building `thumbnails`, normalizes the URL: `w120/h120` → `w544/h544` (regex `([wh])120` → `$1544`); `sddefault` → `maxresdefault`.
- `SongEntity.toTrack()` — reconstructs `artists` list by zipping `artistId`/`artistName`; decides `isSong` by checking thumbnail contains both `w544` and `h544`; emits a `Thumbnail(544,…,544)` for songs or `Thumbnail(720,…,1080)` otherwise.
- `ResultSong.toTrack()`, `ResultVideo.toTrack()`, `SongsResult.toTrack()`, `VideosResult.toTrack()`, `Content.toTrack()`, `PodcastBrowse.EpisodeItem.toTrack()` — normalize the many YT search/browse DTOs into the canonical `Track`.
- `AlbumBrowse.toAlbumEntity(id)`, `PlaylistBrowse.toPlaylistEntity()`.
- `LyricsEntity.toLyrics()` / `Lyrics.toLyricsEntity(videoId)` / `TranslatedLyricsEntity.toLyrics()`.
- List helpers: `List<SongEntity>?.toArrayListTrack()`, `ArrayList<SongsResult>.toListTrack()` (`@JvmName("SongResulttoListTrack")`), `ArrayList<VideosResult>.toListTrack()` (`@JvmName("VideoResulttoTrack")`), `List<PodcastBrowse.EpisodeItem>.toListTrack()` (`@JvmName(...)`), `List<Track>.toListVideoId()`, `List<Artist>?.toListName()/toListId()`, `Collection<SongEntity>.toVideoIdList()`, `List<SearchHistory>.toQueryList()`, `List<String>.connectArtists()` (joins with `", "`).
- `Track.addThumbnails()` — forces a maxres thumbnail.
- **Lyrics format converters** (these are the LRC engine):
  - `Lyrics.toSyncedLrcString()` — emits `[MM:SS.cc]<words>` from `LINE_SYNCED` lines; `♫` lines become a space.
  - `Lyrics.toRichSyncLrcString()` — emits rich-sync LRC from `RICH_SYNCED` lines.
  - `Lyrics.toSyncedLyrics()` — strips word-level `<MM:SS.mm>` timings from `RICH_SYNCED`, downgrading to `LINE_SYNCED` (blank lines → `♫`).
  - `Lyrics.toPlainLrcString()` — plain text join.
  - `@JvmName` annotations are required because several extensions share an erased signature (e.g. multiple `ArrayList<X>.toListTrack()`).

> Note: `connectArtists()` and `toListName()` are referenced from both `ModelToEntity.kt` and `extension/AllExt.kt`. Keep one canonical definition (they live in `utils`).

### 8.6 `extension/AllExt.kt` — date helpers, media converters, cookie/HTML utils
- `now(): LocalDateTime = Clock.System.now().toLocalDateTime(currentSystemDefault())` (OptIn `ExperimentalTime`).
- `LocalDateTime.isBefore/isAfter(other)`, `.plusSeconds(Long)`, `.beforeXDays(Int)`, `startTimestampOfThisYear()`.
- `GenericMediaItem.isSong()/isVideo()` — inspect `metadata.description` for `MERGING_DATA_TYPE.SONG`/`.VIDEO` ("Song"/"Video", from `:common`).
- `GenericMediaItem.toSongEntity()`, `SongEntity.toGenericMediaItem()`, `Track.toGenericMediaItem()` — the player↔domain bridge. `Track.toGenericMediaItem()` upgrades `w120` thumbnails to `w544`, falls back to `i.ytimg.com/.../maxresdefault.jpg`, and computes `isSong` from square thumbnail dimensions; sets `customCacheKey = videoId`.
- Cookie helpers: `CookieItem.Content.toNetscapeFormat(includeSubdomains)` (tab-separated Netscape line), `CookieItem.toNetScapeString()` (full Netscape file header + lines).
- `decodeHtmlEntities(text)` — replaces named (`&amp;` etc.) + hex (`&#x..`) + decimal (`&#..`) HTML entities.

---

## 9. Marker types (`data/type/`)

`TypeInteface.kt` (note the file's spelling) declares the polymorphic-list markers used so heterogeneous items can share one composable list:
```kotlin
interface HomeContentType
interface LibraryType
interface PlaylistType : HomeContentType, LibraryType {
    enum class Type { YOUTUBE_PLAYLIST, RADIO, LOCAL, ALBUM, PODCAST }
    fun playlistType(): Type
}
interface ArtistType
interface RecentlyType : LibraryType {
    enum class Type { SONG, ALBUM, ARTIST, PLAYLIST }
    fun objectType(): Type
}
interface SearchResultType { enum class Type { SONG, VIDEO, PLAYLIST, ALBUM, ARTIST, PODCAST }; fun objectType(): Type }
```
`ChartItem(country: Country, ytPlaylistId: String): PlaylistType` with `enum Country { GLOBAL, VIETNAM, ITALY, INDIA, INDONESIA, BRAZIL, MEXICO, UNITED_STATE }` (`playlistType()` → `YOUTUBE_PLAYLIST`).

The `MERGING_DATA_TYPE` discriminator (`"Song"`/`"Video"`) lives in **`:common`** (`com.maxrave.common.Config`), not here, but is stuffed into `GenericMediaMetadata.description` so the player can tell songs from videos.

---

## 10. The `DataStoreManager` interface (`manager/DataStoreManager.kt`)

A single **interface** describing the entire persisted-settings surface (implemented in `:data`/platform with AndroidX DataStore on Android, file-backed on desktop). Every setting is exposed as a `Flow<...>` getter + a `suspend set...` (a handful of player params use non-suspend setters). It is **passed by parameter** into several repository methods (`StreamRepository.getStream`, `LyricsCanvasRepository.getCanvas/getSpotifyLyrics/...`) so those repos read settings without importing a concrete store.

**Grouped settings (getter `Flow` type in parentheses; each has a matching setter):**

- App/meta: `appVersion(String)`+`setAppVersion`; `openAppTime(Int)`+`openApp()/resetOpenAppTime()/doneOpenAppTime()`.
- Region/quality: `location(String)`, `quality`, `downloadQuality`, `videoDownloadQuality`, `videoQuality`, `language(String, getter only)`.
- Generic KV: `getString(key): Flow<String?>`, `putString(key,value)`.
- Auth: `loggedIn(String)`, `cookie(String)`, `pageId(String)`, `setCookie(cookie, pageId?)`, `setLoggedIn(Boolean)`, `dataSyncId(String)`, `visitorData(String)`.
- Playback/audio: `normalizeVolume`, `skipSilent`, `saveStateOfPlayback`, `shuffleKey`, `repeatKey`, `recoverShuffleAndRepeatKey(shuffle, repeat)`, `saveRecentSongAndQueue`, `recentMediaId`, `recentPosition`, `saveRecentSong(mediaId, position)`, `playlistFromSaved`, `playerVolume(Float)`, `playbackSpeed(Float)` (non-suspend `setPlaybackSpeed`), `pitch(Int)` (non-suspend `setPitch`), `watchVideoInsteadOfPlayingAudio`, `endlessQueue`.
- Crossfade: `crossfadeEnabled`, `crossfadeDuration(Int)`, `crossfadeDjMode`. (`Values.CROSSFADE_DURATION_AUTO = 0`.)
- SponsorBlock: `sponsorBlockEnabled`, `getSponsorBlockCategories(): ArrayList<String>`, `setSponsorBlockCategories(...)`.
- Lyrics/translation: `enableTranslateLyric`, `lyricsProvider(String)`, `translationLanguage`, `spotifyLyrics`, `spotifyCanvas`, `youtubeSubtitleLanguage`, `useAITranslation`, `helpBuildLyricsDatabase`, `contributorName`/`contributorEmail`+`setContributorLyricsDatabase(Pair<String,String>?)`, `blurFullscreenLyrics`.
- Spotify tokens: `spdc(String)`, `spotifyClientToken`, `spotifyClientTokenExpires(Long)`, `spotifyPersonalToken`, `spotifyPersonalTokenExpires(Long)`.
- AI: `aiProvider`, `aiApiKey`, `customModelId`, `customOpenAIBaseUrl`, `customOpenAIHeaders`.
- Home/UI: `homeLimit(Int)`, `chartKey`, `translucentBottomBar`, `blurPlayerBackground`, `enableLiquidGlass`, `localPlaylistFilter`, `explicitContentEnabled`.
- Network/proxy: `usingProxy`, `proxyType(ProxyType enum)`, `proxyHost`, `proxyPort(Int)`, `proxyUsername`, `proxyPassword`, `getJVMProxy(): ProxyConfiguration?`.
- Library/sync: `keepYouTubePlaylistOffline`, `combineLocalAndYouTubeLiked`, `sendBackToGoogle`, `maxSongCacheSize(Int)`, `backupDownloaded`.
- Updates: `autoCheckForUpdates`, `updateChannel(String)`, `shouldShowLogInRequiredAlert`.
- Service lifecycle (desktop/android): `killServiceOnExit`, `keepServiceAlive`.
- Discord/analytics: `discordToken`, `richPresenceEnabled`, `localTrackingEnabled`.
- Auto-backup: `autoBackupEnabled`, `autoBackupFrequency(String)`, `autoBackupMaxFiles(Int)`, `autoBackupLastTime(Long)`.

**Nested:** `enum class ProxyType { PROXY_TYPE_HTTP, PROXY_TYPE_SOCKS }`.

**`companion object Values`** (string constants used as flag values — boolean settings are persisted as `"TRUE"`/`"FALSE"` strings, hence the `Flow<String>` types):
```
SIMPMUSIC="simpmusic", YOUTUBE="youtube", LRCLIB="lrclib", BETTER_LYRICS="better_lyrics"
FDROID="fdroid", GITHUB_FOSS_NIGHTLY="github_foss_nightly", GITHUB="github_release"
REPEAT_MODE_OFF/REPEAT_ONE/REPEAT_ALL  (string forms)
TRUE="TRUE", FALSE="FALSE"
CROSSFADE_DURATION_AUTO=0
PROXY_TYPE_HTTP="http", PROXY_TYPE_SOCKS="socks"
AI_PROVIDER_GEMINI="gemini", AI_PROVIDER_OPENAI="openai", AI_PROVIDER_CUSTOM_OPENAI="custom_openai"
LOCAL_PLAYLIST_FILTER_OLDER_FIRST/NEWER_FIRST/TITLE/CUSTOM_ORDER
AUTO_BACKUP_FREQUENCY_DAILY/WEEKLY/MONTHLY
```
> ⚠️ **Do not forget:** boolean prefs are *strings* `"TRUE"`/`"FALSE"`, not real booleans. Rebuilders must keep that encoding or migrations break.

---

## 11. Other domain models worth pinning (`data/model/**`)

Canonical / heavily-referenced ones (all plain data classes unless noted):

- **`Track`** (`browse/album/Track.kt`, `@Serializable`) — the universal song/video unit: `album:Album?, artists:List<Artist>?, duration:String?, durationSeconds:Int?, isAvailable:Boolean, isExplicit:Boolean, likeStatus:String?, thumbnails:List<Thumbnail>?, title:String, videoId:String, videoType:String?, category:String?, feedbackTokens:FeedbackTokens?, resultType:String?, year:String?=null`.
- Search building blocks (`searchResult/songs/`, `@Serializable`): `Artist(id:String?, name:String)`, `Thumbnail(height:Int, url:String, width:Int)`, plus `Album`, `FeedbackTokens`, and result types `SongsResult/VideosResult/ArtistsResult/AlbumsResult/PlaylistsResult`, `SearchSuggestions`.
- Browse: `AlbumBrowse(artists, audioPlaylistId, description?, duration?, durationSeconds, thumbnails?, title, trackCount, tracks:List<Track>, type, year?, otherVersion:List<ResultAlbum>)`; `ArtistBrowse(albums?, channelId?, description?, name, radioId:YouTubeWatchEndpoint?, related?, shuffleId?, singles?, songs?, video:List<ResultVideo>?, featuredOn:List<ResultPlaylist>?, videoList?, subscribed?, subscribers?, thumbnails?, views?)` + nested `Videos`; `PlaylistBrowse(author:Author, description?, duration, durationSeconds, id, privacy, thumbnails:List<Thumbnail>, title, trackCount, tracks:List<Track>, year, shuffleEndpoint?, radioEndpoint?)`; `PlaylistState(id, title, isRadio, author, thumbnail?, description?, year, trackCount, radioEndpoint?, shuffleEndpoint?)`; `PodcastBrowse(... , listEpisode: List<EpisodeItem>)` with nested `EpisodeItem`.
- `YouTubeWatchEndpoint(videoId?, playlistId?, playlistSetVideoId?, params?, index?, watchEndpointMusicSupportedConfigs?)` with nested `WatchEndpointMusicConfig` constants `MUSIC_VIDEO_TYPE_OMV/UGC/ATV`.
- Metadata/lyrics: `Lyrics(error:Boolean=false, lines:List<Line>?, syncType:String?, simpMusicLyrics:SimpMusicLyrics?=null)`, `SimpMusicLyrics(id:String, vote:Int)`, `Line(endTimeMs:String, startTimeMs:String, syllables:List<String>?, words:String)` — all `@Serializable`. `syncType` values used: `"LINE_SYNCED"`, `"RICH_SYNCED"`. `MetadataSong(...)`, `mediaService/Song(...)`.
- Streams: `StreamData(...)`, `AudioStream`, `VideoStream`, `RelatedStream`, `PreviewFrame`, `TimeLine`.
- Misc: `CanvasResult(isVideo, canvasUrl, canvasThumbUrl?)`, `DownloadProgress(audioDownloadProgress:Float, videoDownloadProgress:Float, downloadSpeed:Int, errorMessage:String, isMerging, isError, isDone)` + companions `failed(msg)/AUDIO_DONE/VIDEO_DONE/MERGING/INIT`, `SponsorSkipSegments(actionType, category, description, locked:Int, segment:List<Double>, uUID, videoDuration:Double, votes:Int)`, `AccountInfo(name, email, pageId?, thumbnails:List<Thumbnail>)`, `CookieItem(url, content:List<Content>)`, `ProxyConfiguration(host, port, type:DataStoreManager.ProxyType, username?, password?)`, `UpdateData(tagName, releaseTime?, body)`, `SpotifyPlaylistSummary(id, name, thumbnailUrl?, trackCount, owner?)`, `GenericIntent(action:String?, data:com.eygraber.uri.Uri?, type:String?)`, `ScreenSizeInfo`.
- Home/charts/moods: `HomeItem(contents:List<Content?>, title, subtitle?, thumbnail?, channelId?)`, `Content`, `HomeResponse`, `HomeDataCombine`, `Chart`/`Artists`/`Videos`/`ItemArtist`/`ItemVideo`/`Countries`/`Selected`/`ChartItemPlaylist`, `Mood`/`Genre`/`MoodsMoment` + `genre/*` + `moodmoments/*`.

---

## 12. Who depends on this layer

- **`:composeApp`** (ViewModels, navigation, UI) — consumes repository interfaces + `MediaPlayerHandler`/`DownloadHandler` + `DataStoreManager` + all models. Wired via Koin.
- **`:data`** — implements all 16 repositories + `DataStoreManager` + `CommonRepository`; owns the Room `@Database`/DAOs that the entities here describe, plus TypeConverters for `List`/`Map`/`LocalDateTime`.
- **`:media3` / `:media-jvm`** — implement `MediaPlayerInterface`/`MediaPlayerListener`/`MediaPlayerHandler`/`DownloadHandler`, translating `Generic*` ↔ Media3/VLCJ.
- **`service/*`** — invoked by `:data` implementations; not direct consumers of `:domain`.

---

## 13. Gotchas / "do not forget"

1. **Two `PlaylistType`s.** The marker interface `data.type.PlaylistType` (with `enum Type{YOUTUBE_PLAYLIST,RADIO,LOCAL,ALBUM,PODCAST}`) vs the handler-local `enum PlaylistType{PLAYLIST,LOCAL_PLAYLIST,RADIO}` inside `MediaPlayerHandler.kt`. Different files, different meanings.
2. **Boolean settings are `"TRUE"`/`"FALSE"` strings** in `DataStoreManager` (hence `Flow<String>`).
3. **`DataStoreManager` is dependency-injected by parameter** into several repo methods — it is *not* always field-injected. Preserve those signatures.
4. **Room annotations live here but no DB is generated here.** The `:domain` module only applies KSP to compile the `@Entity` classes; `@Database`/DAOs are in `:data`. `List<Track>`, `List<Map<String,String>>`, `List<String>`, `List<Line>`, `LocalDateTime` columns require TypeConverters supplied by `:data`.
5. **`androidx.paging.common` must stay `api()`** because `LocalPlaylistRepository.getTracksPaging` exposes `PagingData`.
6. **Thumbnail URL normalization is business-critical** (w120→w544, sddefault→maxresdefault). Songs are distinguished from videos by *square* thumbnails / the `MERGING_DATA_TYPE` description tag — multiple converters re-implement this; keep them consistent.
7. **`seekToPrevious()` vs `seekToPreviousMediaItem()` / `PlayerEvent.Previous` vs `SkipToPrevious`** — the former honor a 3-second "restart current track" threshold; the latter always jump to the previous item. Both must exist.
8. **`NewFormatEntity` carries YouTube playback-tracking URLs + `cpn`** consumed by `StreamRepository.initPlayback/updateWatchTime*`. The Tidal AutoMix fields (`bpm`, `musicKey`, `keyScale`) were added with `@ColumnInfo` defaults — keep the column names (`music_key`) and `defaultValue` for migration safety.
9. **File name `TypeInteface.kt` is misspelled** in the repo — keep the exact name to avoid a phantom diff, or rename deliberately.
10. **`MediaPlayerListener` default-empty methods** let new callbacks (`onCrossfadeStateChanged`, `onVolumeChanged`) be added without breaking implementers — preserve default bodies.

---

## 14. Reconstruction checklist (ordered)

1. **Create the KMP module** `core/domain` with targets `android` (ns `com.maxrave.domain`, compileSdk 37, minSdk 26), `jvm`, `iosArm64`, `iosSimulatorArm64` (framework `domainKit`); `jvmToolchain(21)`. Apply plugins: kotlin.multiplatform, android.kotlin.multiplatform.library, android.lint, **ksp**, kotlin.parcelize, kotlin.serialization. Disable `CompileArtProfileTask`.
2. **Add deps** to `commonMain`: `kotlin.stdlib`, `room.runtime`, `kotlinx.serialization.json`, `projects.common`, and `api(androidx.paging.common)`. Test: `kotlin.test`. (kotlinx-datetime + eygraber-uri come transitively; add explicitly if missing.)
3. **Marker types** (`data/type/`): `TypeInteface.kt` (the five interfaces + enums) and `ChartItem`. These are leaf dependencies for entities/models.
4. **Search/browse building-block models** (`data/model/searchResult/songs/*`: `Artist`, `Thumbnail`, `Album`, `FeedbackTokens`, then the `*Result` types) and `data/model/browse/album/Track` — most things reference `Track`.
5. **Remaining models** (`data/model/**`): browse (`AlbumBrowse`, `ArtistBrowse`, `PlaylistBrowse`, `PlaylistState`, `Author`, `PodcastBrowse`), metadata (`Lyrics`/`Line`/`SimpMusicLyrics`/`MetadataSong`), streams (`StreamData`/`YouTubeWatchEndpoint`/…), `canvas/CanvasResult`, `download/DownloadProgress`, `account/AccountInfo`, `cookie/CookieItem`, `network/ProxyConfiguration`, `update/UpdateData`, `spotify/*`, `mediaService/*`, home/chart/mood/genre packages, `intent/GenericIntent`, `ui/ScreenSizeInfo`.
6. **Entities** (`data/entities/**`): the constants (`DownloadState`), then each `@Entity` (Song, Album, Artist, Playlist, LocalPlaylist, PairSongLocalPlaylist, Queue, NewFormat, SongInfo, Lyrics, TranslatedLyrics, SearchHistory, GoogleAccount, Notification, FollowedArtistSingleAndAlbum, SetVideoId, YourYouTubePlaylistList, Podcasts/Episode/PodcastWithEpisodes), analytics (`PlaybackEventEntity`, `EventArtistEntity`) + query projections. Mirror FK/Index/composite-PK/`@ColumnInfo` exactly.
7. **Player wrappers** (`data/player/`): `GenericMediaMetadata` → `GenericMediaItem` → `GenericPlaybackParameters`, `GenericTracks`, `PlayerError`, `PlayerEvents`, `PlayerConstants`, then `GenericCommandButton` (needs `RepeatState`).
8. **Player seam** (`mediaservice/player/`): `MediaPlayerListener`, `MediaPlayerInterface`.
9. **Handlers** (`mediaservice/handler/`): `DownloadHandler`; then `MediaPlayerHandler.kt` including the co-located `RepeatState`, `PlayerEvent`, `SimpleMediaState`, `ControlState`, `NowPlayingTrackState`, `SleepTimerState`, `QueueData`(+`Data`/`StateSource`/helpers), `enum PlaylistType`, `ToastType`.
10. **DataStoreManager** (`manager/`): the full interface + nested `ProxyType` + `companion Values`. Keep boolean-as-string convention.
11. **Utils** (`utils/`): `Resource`/`LocalResource`/`NoResponseResource` + collectors + `wrap*` builders + `forceNoReturn`; `FilterState`; `ModelToEntity` converters (mind `@JvmName`s and thumbnail/lyrics transforms).
12. **Extensions** (`extension/AllExt.kt`): `now()` + date helpers + `GenericMediaItem`/`SongEntity`/`Track` bridges + cookie/HTML helpers (`MERGING_DATA_TYPE` comes from `:common`).
13. **Repository interfaces** (`repository/`): all 16, last (they reference everything above). Verify the `Pair<List<Track>, String?> = (tracks, continuation)` and `Resource`/`LocalResource` return-type conventions.
14. **Verify** via diagnostics only (per project rule, do **not** build): no concrete Room DB here; no Media3/VLCJ imports anywhere in `:domain`; `api(paging.common)` resolves in consumers.
