# 06 — Data Layer (Room, DataStore, Repositories, Paging)

Reconstruction-grade documentation for the **`:data`** module (`core/data/`, package `com.maxrave.data`)
of SimpMusic. This is the implementation layer of Clean Architecture: it holds the **only** concrete
implementations of the repository interfaces declared in `:domain`, plus the Room database, the DataStore
settings store, Paging sources, and the mapping/parsing code that converts service DTOs into domain models
and Room entities.

> KMP module. Targets: `android`, `jvm` (desktop), `iosArm64`, `iosSimulatorArm64` (and iosX64 source files
> exist for sim). `commonMain` holds ~all logic; platform `actual`s exist only for the Room builder, the
> DataStore file path, the file system, and the media-service handler.

---

## 1. Purpose, responsibility, and placement in the dependency rule

The strict rule is `composeApp → domain → data → service/* → common`. The data layer:

- **Implements** the `*Repository` interfaces from `:domain` (`com.maxrave.domain.repository`). `composeApp`
  and ViewModels never see these `*Impl` classes — they are `internal` and bound to the interface type by
  Koin. The only surface the upper layers consume is the interface.
- **Owns** the Room schema. Crucially, **the `@Entity`/`@Dao`-annotated data classes live in `:domain`**
  (`com.maxrave.domain.data.entities.*`), not in `:data`. The `:data` module owns the `@Database`
  (`MusicDatabase`), the `DatabaseDao` interface, the `Converters`, migrations, the two `DataSource`
  wrappers, and Room's KSP codegen (the `schemas/` JSON and the generated `MusicDatabase_Impl`).
- **Combines data sources**: each repository fuses the local `LocalDataSource`/`AnalyticsDatasource`
  (Room) with one or more remote services (`YouTube` from `:kotlinYtmusicScraper`, `Spotify`,
  `AiClient`, `SimpMusicLyricsClient`) and the `DataStoreManager` (settings).
- **Maps** service-layer DTOs (`com.maxrave.kotlinytmusicscraper.models.*`, `spotify.model.*`,
  `org.simpmusic.lyrics.models.*`) into domain models (`com.maxrave.domain.data.model.*`) and Room entities.
- **Wires DI**: exposes three Koin modules — `databaseModule`, `repositoryModule`, and the
  media-handler module — that the apps load at startup.

Nothing in `:data` is referenced directly by `:composeApp` (per the build wiring `androidApp` depends on
`:composeApp` + `:data`, but `composeApp` itself talks to `domain` interfaces only).

---

## 2. Module layout (`core/data/src`)

```
commonMain/kotlin/
  createDataStore.kt                 ← multiplatform DataStore<Preferences> factory (root package)
  DatabaseDao.kt                     ← the @Dao interface (root package, NO package decl → import "DatabaseDao")
  com/maxrave/data/
    db/
      MusicDatabase.kt               ← @Database abstract class + expect getDatabaseBuilder/getDatabasePath
      Converters.kt                  ← @ProvidedTypeConverter (JSON + LocalDateTime <-> epoch millis)
      AutoMigration7_8.kt            ← AutoMigrationSpec(s): AutoMigration7_8, AutoMigration11_12
      datasource/
        LocalDataSource.kt           ← thin wrapper over DatabaseDao (most tables)
        AnalyticsDatasource.kt       ← thin wrapper over DatabaseDao (playback analytics)
    dataStore/DataStoreManagerImpl.kt← ~1468 lines, all settings keys + flows
    paging/LocalPlaylistPagingSource.kt ← 2 PagingSource impls (offset-based + time-based)
    repository/*Impl.kt             ← 16 repository implementations (internal)
    mapping/Mapping.kt              ← DTO → domain/entity extension functions
    parser/                         ← Home/Chart/Artist/Album/Playlist/Moods/Related/LibraryPlaylist parsers
      search/*ResultParser.kt       ← search-result parsers (Song/Video/Album/Artist/Playlist)
    extension/DatabaseExt.kt        ← getFullDataFromDB() pagination helper; ScreenExt.kt
    io/ExpectFileSystem.kt          ← expect fileSystem()/fileDir()
    mediaservice/ExpectMediaHandler.kt
    di/{DatabaseModule,RepositoryModule,MediaHandlerModule}.kt
    di/loader/Loader.kt             ← expect loader (per-platform Koin module bootstrap)

androidMain/.../db/MusicDatabase.android.kt   ← Room.databaseBuilder(Context,…) + manual migrations 5→6,10→11,12→13 + onOpen trigger
jvmMain/.../db/MusicDatabase.jvm.kt           ← Room.databaseBuilder(name=path) under ~/.simpmusic/db
iosMain/.../db/MusicDatabase.ios.kt           ← Room.databaseBuilder(name=NSDocumentDirectory/DB_NAME)
{android,jvm,ios}Main/.../dataStore/DataStoreManagerImpl.{android,jvm,ios}.kt ← createDataStoreInstance()
{android,jvm,ios}Main/.../io/ExpectFileSystem.* + jvmMain/io/HomeFolder.kt
```

The `schemas/` directory contains Room's exported JSON, versions **1 → 22** plus a per-AutoMigrationSpec
folder (`com.maxrave.data.db.AutoMigration11to12Spec/12.json`). Current DB version is **22**,
identityHash `badf4db8a0a5b5c71c298c737721b39b`.

---

## 3. The Room database

### 3.1 `MusicDatabase` (`db/MusicDatabase.kt`)

```kotlin
@Database(
    entities = [
        NewFormatEntity::class, SongInfoEntity::class, SearchHistory::class, SongEntity::class, ArtistEntity::class,
        AlbumEntity::class, PlaylistEntity::class, LocalPlaylistEntity::class, LyricsEntity::class, QueueEntity::class,
        SetVideoIdEntity::class, PairSongLocalPlaylist::class, GoogleAccountEntity::class, FollowedArtistSingleAndAlbum::class,
        NotificationEntity::class, TranslatedLyricsEntity::class, PodcastsEntity::class, EpisodeEntity::class,
        YourYouTubePlaylistList::class, PlaybackEventEntity::class, EventArtistEntity::class,
    ],
    version = 22,
    exportSchema = true,
    autoMigrations = [ /* see §3.4 */ ],
)
@TypeConverters(Converters::class)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun getDatabaseDao(): DatabaseDao
}

expect fun getDatabaseBuilder(converters: Converters): RoomDatabase.Builder<MusicDatabase>
expect fun getDatabasePath(): String
```

21 entity classes → **23 tables** (PodcastsEntity declares two tables: `podcast_table` and the related
`podcast_episode_table` via `EpisodeEntity`; `PodcastWithEpisodes` is a `@Relation` projection, not a table).
DB name constant `DB_NAME = "Music Database"` (note the space) in `:common` `Config.kt`. Settings file:
`SETTINGS_FILENAME = "settings"`.

### 3.2 The 21 entities (fields + types)

All entities live in `core/domain/.../data/entities/`. `now()` is `com.maxrave.domain.extension.now()`
returning `kotlinx.datetime.LocalDateTime` (stored as epoch-millis `Long` via `Converters`).

| Entity | Table | PK | Notable fields |
|---|---|---|---|
| `SongEntity` | `song` | `videoId: String` | `albumId/albumName: String?`, `artistId/artistName: List<String>?`, `duration: String`, `durationSeconds: Int`, `isAvailable/isExplicit: Boolean`, `likeStatus: String`, `thumbnails: String?`, `title`, `videoType`, `category/resultType: String?`, `liked: Boolean=false`, `totalPlayTime: Long=0`, `downloadState: Int=0`, `favoriteAt/downloadedAt: LocalDateTime?`, `inLibrary: LocalDateTime`, `canvasUrl/canvasThumbUrl: String?`. Implements `RecentlyType` (SONG). |
| `ArtistEntity` | `artist` | `channelId: String` | `name`, `thumbnails: String?`, `followed: Boolean=false`, `followedAt`, `inLibrary`. Implements `RecentlyType` (ARTIST), `ArtistType`. |
| `AlbumEntity` | `album` | `browseId: String` | `artistId: List<String?>?`, `artistName: List<String>?`, `audioPlaylistId`, `description`, `duration: String?`, `durationSeconds`, `thumbnails`, `title`, `trackCount`, `tracks: List<String>?`, `type`, `year: String?`, `liked`, `inLibrary`, `favoriteAt`, `downloadedAt`, `downloadState`. Implements `PlaylistType` (ALBUM), `RecentlyType`. |
| `PlaylistEntity` | `playlist` | `id: String` | `author: String?`, `description`, `duration`, `durationSeconds`, `privacy="PRIVATE"`, `thumbnails`, `title`, `trackCount`, `tracks: List<String>?`, `year`, `liked`, `inLibrary`, `favoriteAt`, `downloadedAt`, `downloadState`. `playlistType()` returns RADIO if id starts with `RDEM`/`RDAMVM`/`RDAT`, else YOUTUBE_PLAYLIST. |
| `LocalPlaylistEntity` | `local_playlist` | `id: Long` autoGen | `title`, `thumbnail: String?`, `inLibrary`, `downloadedAt`, `downloadState`, `youtubePlaylistId: String?`, `@ColumnInfo("youtube_sync_state",default="0") syncState: Int`, `tracks: List<String>?`. Nested `YouTubeSyncState{NotSynced=0,Syncing=1,Synced=2}`. Implements `PlaylistType` (LOCAL), `HomeContentType`. |
| `PairSongLocalPlaylist` | `pair_song_local_playlist` | `id: Int` autoGen | `@ColumnInfo(index=true) playlistId: Long` (FK→local_playlist.id CASCADE), `@ColumnInfo(index=true) songId: String` (FK→song.videoId CASCADE), `position: Int=0`, `inPlaylist: LocalDateTime`. Join table for local-playlist ordering. |
| `LyricsEntity` | `lyrics` | `videoId` | `error: Boolean`, `lines: List<Line>?`, `syncType: String?`. |
| `TranslatedLyricsEntity` | `translated_lyrics` | `videoId` | `language="en"`, `error`, `lines: List<Line>?`, `syncType`. (Composite lookups by videoId+language in DAO.) |
| `NewFormatEntity` | `new_format` | `videoId` | Stream/format cache: `itag`, `mimeType`, `codecs`, `bitrate`, `sampleRate`, `contentLength: Long?`, `loudnessDb: Float?`, `lengthSeconds`, `playbackTracking*Url` ×3, `@ColumnInfo("expired_time",default="0") expiredTime`, `cpn`, `audioUrl`, `videoUrl`, and Tidal AutoMix metadata `bpm: Int?`, `@ColumnInfo("music_key") musicKey`, `keyScale` (all default NULL). |
| `SongInfoEntity` | `song_info` | `videoId` | `author/authorId/authorThumbnail/description/subscribers/uploadDate: String?`, `viewCount/like/dislike: Int?`. |
| `SearchHistory` | `search_history` | `query: String` | single column. |
| `QueueEntity` | `queue` | `queueId: Long=0` | `listTrack: List<Track>` (serialized via `Converters.fromListTrackToString`). |
| `SetVideoIdEntity` | `set_video_id` | composite `[videoId, youtubePlaylistId]` | `setVideoId: String?`. Maps a song to its YouTube playlist setVideoId (for reorder/remove on synced playlists). |
| `GoogleAccountEntity` | `GoogleAccountEntity` (class-name table) | `email: String` | `name`, `thumbnailUrl`, `pageId: String?`, `cache: String?`, `isUsed: Boolean=false`, `netscapeCookie: String?`. Multiple accounts; `isUsed=1` is the active one. |
| `FollowedArtistSingleAndAlbum` | `followed_artist_single_and_album` | `channelId` | `name`, `single: List<Map<String,String>>`, `album: List<Map<String,String>>`. Snapshot used to diff for "new release" notifications. |
| `NotificationEntity` | `notification` | `id: Long` autoGen | `channelId`, `thumbnail: String?`, `name`, `single/album: List<Map<String,String>>`, `time: LocalDateTime`. |
| `PodcastsEntity` | `podcast_table` | `podcastId: String` | `title`, `authorId/authorName`, `authorThumbnail: String?`, `description`, `thumbnail`, `isFavorite=false`, `inLibrary`, `favoriteTime: LocalDateTime?`, `listEpisodes: List<String>`. Implements `RecentlyType` (PLAYLIST), `PlaylistType` (PODCAST). |
| `EpisodeEntity` | `podcast_episode_table` | `videoId` | `podcastId` (FK→podcast_table.podcastId CASCADE, `@Index("podcastId")`), `title`, `authorName/authorId`, `description`, `createdDay`, `durationString`, `thumbnail`. |
| `YourYouTubePlaylistList` | `your_youtube_playlist_list` | `emailPageId` (`{email}_{pageId}`) | `listBrowseIds: List<String>`. |
| `PlaybackEventEntity` | `playback_event` | `eventId: Long` autoGen | `timestamp`, `videoId`, `albumBrowseId: String?`, `durationSecond: Long`, `listenedSecond: Long`. |
| `EventArtistEntity` | `event_artist` | composite `[eventId, channelId]` | `timestamp`. FK→playback_event.eventId CASCADE; indices on `eventId`, `channelId`, `(timestamp, channelId)`. |

`PodcastWithEpisodes` is a projection (`@Embedded podcast` + `@Relation(parentColumn="podcastId", entityColumn="podcastId") episodes: List<EpisodeEntity>`).

### 3.3 `Converters` (`db/Converters.kt`)

`@ProvidedTypeConverter` (note: **provided**, so it must be supplied to the builder via `.addTypeConverter(converters)` — Koin creates one `Converters` singleton and passes it). A private `Json { ignoreUnknownKeys=true; encodeDefaults=true; explicitNulls=false }` is reused.

```kotlin
fromString(String?): List<String>?                 // JSON list-of-string (try/catch → null)
fromArrayList(List<String>?): String?
fromStringToListTrack(String?): List<Track>?       // browse.album.Track
fromListTrackToString(List<Track>?): String?
fromListLineToString(List<Line>?): String?         // metadata.Line (lyrics)
fromStringToListLine(String?): List<Line>?
fromStringNull(String?): List<String?>?            // nullable-element list
fromArrayListNull(List<String?>?): String?
fromTimestamp(Long?): LocalDateTime?               // Instant.fromEpochMilliseconds(...).toLocalDateTime(TimeZone.UTC)
dateToTimestamp(LocalDateTime?): Long?             // toInstant(TimeZone.UTC).toEpochMilliseconds()
fromListMapToString(List<Map<String,String>>): String
fromStringToListMap(String): List<Map<String,String>>
```

**Critical:** all `LocalDateTime` columns are persisted as **epoch milliseconds in UTC**. Any reconstruction
must keep `TimeZone.UTC` or stored ordering/timestamps shift.

### 3.4 Migrations & schema versioning

`exportSchema = true` with `room { schemaDirectory("$projectDir/schemas") }` in `build.gradle.kts`.
KSP is wired per target: `add("kspAndroid"/"kspIosSimulatorArm64"/"kspIosArm64"/"kspJvm", libs.room.compiler)`
(no `kspCommon` — Room codegen runs per platform).

**AutoMigrations** (declared in the `@Database`, validated against `schemas/*.json`):
`2→3, 1→3, 3→4, 2→4, 3→5, 4→5, 6→7, 7→8 (spec AutoMigration7_8), 8→9, 9→10, 11→12 (spec AutoMigration11_12),
13→14, 14→15, 15→16, 16→17, 17→18, 16→18, 15→18, 18→19, 17→19, 16→19, 19→20, 18→20, 17→20, 20→21,
19→21, 18→21, 21→22, 20→22, 19→22.` (Many skip-version edges exist so an old install can jump versions.)

`AutoMigrationSpec`s (`db/AutoMigration7_8.kt`):
- `AutoMigration7_8 : AutoMigrationSpec` — `@DeleteTable("format")`; `onPostMigrate` runs `DROP TABLE IF EXISTS format`.
- `AutoMigration11_12 : AutoMigrationSpec` — `@DeleteColumn("local_playlist","synced_with_youtube_playlist")`.

**Manual migrations are Android-only** (declared inside the Android `actual` builder, *not* in common —
see §3.5): `5→6`, `10→11`, `12→13`. They run hand-written SQL via the new KMP `SQLiteConnection` API
(`connection.prepare(...).use { cursor.step() }`, `connection.execSQL(...)`):

- **5→6**: reads each `local_playlist.tracks` JSON column, explodes it into `pair_song_local_playlist`
  rows (`playlistId, songId, position, inPlaylist`-as-epoch-millis); also `ALTER TABLE format ADD COLUMN
  lengthSeconds/youtubeCaptionsUrl/cpn`; creates the `pair_song_local_playlist` table + its two indices.
- **10→11**: rebuilds `set_video_id` to a composite-key table (`videoId, setVideoId, youtubePlaylistId`,
  PK `[videoId, youtubePlaylistId]`); back-fills setVideoIds by matching songs against synced playlists.
- **12→13**: `ALTER TABLE song ADD COLUMN canvasUrl TEXT`.

Plus an Android `addCallback` `onOpen` that (idempotently) creates a SQL **trigger**
`on_delete_pair_song_local_playlist`: when a pair row is deleted, decrement `position` of all later rows in
the same playlist. This keeps `position` contiguous without app-side reindexing.

### 3.5 Per-platform Room builders (`expect`/`actual`)

`getDatabaseBuilder(converters)` and `getDatabasePath()` are `expect`. All actuals call
`.addTypeConverter(converters)` (because Converters is `@ProvidedTypeConverter`). The driver and coroutine
context are **not** set in the actuals — they are set centrally in `databaseModule` (`.setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()`).

- **Android** (`MusicDatabase.android.kt`): `Room.databaseBuilder(getKoin().get()/*Context*/, MusicDatabase::class.java, DB_NAME)`. Adds the three manual migrations and the `onOpen` trigger callback (see §3.4). `getDatabasePath()` = `context.getDatabasePath(DB_NAME).path`.
- **JVM/Desktop** (`MusicDatabase.jvm.kt`): `Room.databaseBuilder<MusicDatabase>(name = getDatabasePath())`. Path = `getHomeFolderPath([".simpmusic","db"]) / DB_NAME` (see `io/HomeFolder.kt`). No manual migrations/trigger on desktop.
- **iOS** (`MusicDatabase.ios.kt`): `Room.databaseBuilder<MusicDatabase>(name = NSDocumentDirectory + "/" + DB_NAME)` via `NSFileManager`.

`BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled`, alias `androidx-sqlite-bundled`) is used on every
platform so the SQLite version is consistent. iOS targets add `linkerOpts("-lsqlite3")` and the framework
is `isStatic=true`, baseName `dataKit`.

---

## 4. `DatabaseDao` — the DAO (`DatabaseDao.kt`)

> File has **no package declaration**, so consumers write `import DatabaseDao`. Annotated `@Dao interface`.
> ~140 methods. Highlights below; this is the single DAO for the whole DB.

**Composite `@Transaction` aggregators** (Kotlin default-method bodies, not SQL):
- `getAllRecentData(): List<RecentlyType>` — unions top-30 of songs/artists/albums/playlists/podcasts,
  sorts by each type's `inLibrary` (nulls first), returns the last 30.
- `getAllDownloadedPlaylist()` / `getAllDownloadingPlaylist(): List<PlaylistType>` — page through
  albums+playlists in batches of 100 (`getDownloaded*`/`getDownloading*`), merge, sort by
  `downloadedAt ?: inLibrary`.
- `insertPlaybackWithArtists(videoId, channelIds, albumBrowseId, durationSecond, listenedSecond): Long` —
  inserts one `PlaybackEventEntity`, then one `EventArtistEntity` per channelId sharing the event timestamp.

**Per-table CRUD** (representative signatures):
- Song: `getRecentSongs(limit,offset)`, `getAllSongs(limit)`, `getLikedSongs(limit,offset)` (`WHERE liked=1 ORDER BY favoriteAt DESC`), `getSong(videoId): SongEntity?`, `getSongAsFlow(videoId): Flow<SongEntity?>`, `updateTotalPlayTime`/`resetTotalPlayTime`, `updateSongInLibrary`, `updateLiked(liked, videoId, favoriteAt = if(liked==1) now() else null)`, `insertSong(@Insert IGNORE): Long`, `updateCanvasUrl`/`updateCanvasThumbUrl`/`updateThumbnailsSongEntity`, `getMostPlayedSongs(): Flow<List<SongEntity>>` (`totalPlayTime>1 ORDER BY ... LIMIT 50`), `updateDownloadState(downloadState, videoId, downloadedAt = if(==3) now() else null)`, `getDownloadedSongs`/`getDownloadingSongs`/`getPreparingSongs`, `getSongByListVideoIdFull(list) LIMIT 1000`, `getCanvasSong(max)` (`canvasThumbUrl IS NOT NULL ORDER BY totalPlayTime DESC`), `getDownloadedVideoIdByListVideoId(list): Flow<List<String>>`.
- Artist/Album/Playlist mirror the above with `followed/followedAt`, `liked/favoriteAt`, `inLibrary`, `downloadState/downloadedAt` updaters and `getDownloaded*`/`getDownloading*`/`getLiked*` selectors.
- Local playlist: `getAllLocalPlaylists(limit,offset)`, `getLocalPlaylist(id): LocalPlaylistEntity?`, `insertLocalPlaylist`, `insertLocalPlaylistReturnId(...): Long` (returns generated id — used by Spotify import), `deleteLocalPlaylist`, `updateLocalPlaylistTitle/Tracks/Thumbnail/InLibrary/DownloadState`, `updateLocalPlaylistYouTubePlaylistId`, `updateLocalPlaylistYouTubePlaylistSyncState`, `unsyncLocalPlaylist(id)` (`SET youtube_sync_state=0, youtubePlaylistId=NULL`), `getDownloadStateFlowOfLocalPlaylist(id): Flow<Int>`, `getListTracksFlowOfLocalPlaylist(id): Flow<List<String>>`, `getLocalPlaylistByYoutubePlaylistId(...)`.
- `pair_song_local_playlist` (the ordering engine): `getPlaylistPairSong(playlistId,limit,offset)`, `getPlaylistPairSongByOffset(... LIMIT 50 OFFSET :offset)`, `getPlaylistPairSongByTitle(... JOIN song ORDER BY s.title)`, `getPlaylistPairSongByOlderFirst/NewerFirst(playlistId, cutPoint)` (keyset on `inPlaylist`), `getNewestPlaylistPairSong`, `editPositionOfSongInPlaylist`, `shiftPositionsForward/Backward(playlistId, from, to)` (bulk `position ± 1` for drag-reorder), `getAllPlaylistPairSongByPosition`, `deletePairSongLocalPlaylist`, `getPlaylistPairOfSong(videoId, localPlaylistId)`.
- Lyrics: `insertLyrics`/`getLyrics`; translated: `insertTranslatedLyrics`/`getTranslatedLyrics(videoId, language="en")`/`removeTranslatedLyrics`.
- Format/info: `insertNewFormat`(REPLACE)/`updateNewFormat`(@Update)/`getNewFormat`/`getNewFormatAsFlow`; `insertSongInfo`/`getSongInfo`.
- Queue: `recoverQueue(QueueEntity)` (REPLACE)/`getQueue() LIMIT 1`/`deleteQueue()`.
- Google accounts: `insertGoogleAccount(): Long`, `getAllGoogleAccount`, `getUsedGoogleAccount(): GoogleAccountEntity?` (`isUsed=1`), `updateGoogleAccountUsed(isUsed, email): Int`, `deleteGoogleAccount(email)`.
- Followed/notifications/podcasts/episodes/your-yt-playlists: standard insert/get/delete; `getPodcastWithEpisodes(podcastId): PodcastWithEpisodes?` and `getAllPodcastWithEpisodes(...)` are `@Transaction @Query` (Room joins the relation).
- Analytics queries (raw SQL aggregates returning DTOs): `queryTopPlayedSongsInRange(start,end): List<TopPlayedTracks>` (`COUNT(*) playCount, SUM(listenedSecond) totalListeningTime GROUP BY videoId ORDER BY playCount DESC LIMIT 100`), `queryTopArtistsInRange → List<TopPlayedArtist>` (over `event_artist`), `queryTopAlbumsInRange → List<TopPlayedAlbum>` (`albumBrowseId IS NOT NULL`), plus counts/sums (`getTotalPlaybackEventCount`, `getTotalEventArtistCount`, `getTotalListeningTimeInSeconds`, `getPlaybackEventCountInRange`), `deleteOldPlaybackEvents(cutoff)`.
- Raw/maintenance: `@RawQuery raw(RoomRawQuery): Int`; default `checkpoint()` runs `pragma wal_checkpoint(full)` (called before backup/export).

**Conflict strategies matter:** `insertSong`/`insertArtist`/`insertAlbum`/`insertPlaylist`/`insertLocalPlaylist`
use `IGNORE` (don't clobber user state like `liked`/`inLibrary`); `insertLyrics`/`insertNewFormat`/`insertSongInfo`/`recoverQueue`/`insertSetVideoId`/`insertPair...`/`insertGoogleAccount`/`insertPodcast`/`insertTranslatedLyrics`/`insertYourYouTubePlaylist`/`insertAndReplacePlaylist`/`insertRadioPlaylist` use `REPLACE`; `insertPlaybackEvent` uses `ABORT`; `insertNotification`/`insertEventArtist` plain.

The analytics query DTOs (`com.maxrave.domain.data.entities.analytics.query`): `TopPlayedTracks(videoId, playCount: Int, totalListeningTime: Long)`, `TopPlayedArtist`, `TopPlayedAlbum` — `@ColumnInfo`-annotated POJOs (not entities).

---

## 5. DataSource wrappers

Both are `internal class … (private val databaseDao: DatabaseDao)`. They are an indirection layer so
repositories never touch `DatabaseDao` directly — useful for testing and to centralize a few computed helpers.

- **`LocalDataSource`** (`db/datasource/LocalDataSource.kt`) — ~120 delegating methods covering every table
  except analytics. A few add logic beyond pure delegation:
  - `getPlaylistPairSongByOffset(playlistId, offset, filterState)` — switches DAO method on `FilterState`:
    `CustomOrder → getPlaylistPairSongByOffset(offset*50)`, `Title → getPlaylistPairSongByTitle(offset*50)`,
    else `null`.
  - `getPlaylistPairSongByTime(playlistId, filterState, localDateTime)` — `OlderFirst → ...OlderFirst`,
    `NewerFirst → ...NewerFirst`, else `null` (keyset pagination on `inPlaylist`).
  - `favoritePodcast(podcastId, isFavorite)` — reads the podcast, `copy(isFavorite, favoriteTime = if … now() else null)`, re-inserts (REPLACE), returns success.
  - `updatePodcastInLibraryNow(id)` — sets `inLibrary = now()`.
- **`AnalyticsDatasource`** (`db/datasource/AnalyticsDatasource.kt`) — wraps playback analytics; adds the
  `LastXDays` convenience variants computing `startTimestamp = now().beforeXDays(x)`, `endTimestamp = now()`.

Both are registered `single(createdAtStart = true)` in `databaseModule`.

---

## 6. DataStore (settings)

### 6.1 Factory & paths

`createDataStore.kt` (root package) is the multiplatform factory:

```kotlin
fun createDataStore(producePath: () -> String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { producePath().toPath() })  // okio Path
```

`createDataStoreInstance(): DataStore<Preferences>` is `expect` (declared via the `actual` files):
- Android: `context.filesDir/datastore/settings.preferences_pb`.
- JVM: `getHomeFolderPath([".simpmusic"]) / settings.preferences_pb`.
- iOS: NSDocumentDirectory equivalent.

Library: `androidx.datastore:datastore-preferences` (alias `datastore-preferences`, v1.2.1).

### 6.2 `DataStoreManagerImpl` (`dataStore/DataStoreManagerImpl.kt`, ~1468 lines)

`internal class DataStoreManagerImpl(private val settingsDataStore: DataStore<Preferences>) : DataStoreManager`.
Implements the `DataStoreManager` **interface from `:domain`** (`com.maxrave.domain.manager`). Each setting is
a `Preferences.Key` (top-level `private val … = stringPreferencesKey("…")` etc.) exposed as a read `Flow<…>`
(`settingsDataStore.data.map { it[KEY] ?: default }`) plus a `suspend set…()` that does
`withContext(Dispatchers.IO){ settingsDataStore.edit { it[KEY] = value } }`. Examples:
`appVersion`/`setAppVersion`, `openAppTime`/`openApp()`/`resetOpenAppTime()`/`doneOpenAppTime()`,
`location` (default `"VN"`), `quality`/`downloadQuality` (default `COMMON_QUALITY.items[0]`),
`videoDownloadQuality` (default `"720p"`), `language` (key `SELECTED_LANGUAGE`, default
`SUPPORTED_LANGUAGE.codes.first()`), `loggedIn`/`cookie`/`pageId`/`setCookie(cookie, pageId)`, plus a generic
`getString(key)`/`putString(key,value)` escape hatch. The class also holds keys for SponsorBlock, proxy
(`ProxyConfiguration`, types HTTP/SOCKS), repeat mode (OFF/ONE/ALL), AI provider (Gemini default), lyrics
provider (SimpMusic/GitHub), local-playlist filter, crossfade, etc. (`DataStoreManager.Values.*` constants
come from `:domain`). The default `Json` for any serialized settings mirrors Converters' config.

---

## 7. Repositories (the 16 `*Impl`)

All are `internal`, implement a `:domain` interface, and are registered in `repositoryModule` as
`single<Interface>(createdAtStart = true){ Impl(get(), …) }`. The common pattern: **wrap each read in
`flow { emit(localDataSource.x()) }.flowOn(Dispatchers.IO)`** (cold flow, IO-confined), and wrap writes in
`withContext(Dispatchers.IO)`. Remote calls go through the service clients' `Result`-returning suspend
functions and use `.onSuccess/.onFailure` to emit `Resource`/`LocalResource` sealed results.

DI constructor wiring (from `RepositoryModule.kt`, arg order matters):

| Interface ← Impl | Constructor deps |
|---|---|
| `AccountRepository` ← `AccountRepositoryImpl` | (DataStoreManager, YouTube) |
| `AlbumRepository` ← `AlbumRepositoryImpl` | (LocalDataSource, YouTube) |
| `ArtistRepository` ← `ArtistRepositoryImpl` (file `ArtistRepositoryImpl.kt.kt`) | (LocalDataSource, YouTube) |
| `CommonRepository` ← `CommonRepositoryImpl` | `(get(named(SERVICE_SCOPE)) /*CoroutineScope*/, LocalDataSource, DataStoreManager, YouTube, …, …)` then `.init("${fileDir()}/ytdlp-cookie.txt", get())` |
| `HomeRepository` ← `HomeRepositoryImpl` | (DataStoreManager, YouTube) |
| `LocalPlaylistRepository` ← `LocalPlaylistRepositoryImpl` | (LocalDataSource, YouTube) |
| `LyricsCanvasRepository` ← `LyricsCanvasRepositoryImpl` | (LocalDataSource, YouTube, Spotify, SimpMusicLyricsClient, DataStoreManager) — 5 deps |
| `PlaylistRepository` ← `PlaylistRepositoryImpl` | (LocalDataSource, YouTube, DataStoreManager) |
| `PodcastRepository` ← `PodcastRepositoryImpl` | (LocalDataSource, YouTube) |
| `SearchRepository` ← `SearchRepositoryImpl` | (LocalDataSource, YouTube) |
| `SongRepository` ← `SongRepositoryImpl` | (DataStoreManager, LocalDataSource, YouTube) |
| `SpotifyImportRepository` ← `SpotifyImportRepositoryImpl` | 4 deps (LocalDataSource, YouTube, Spotify, …) |
| `StreamRepository` ← `StreamRepositoryImpl` | (LocalDataSource, YouTube) |
| `UpdateRepository` ← `UpdateRepositoryImpl` | 1 dep (Ktor client for GitHub releases) |
| `AnalyticsRepository` ← `AnalyticsRepositoryImpl` | (AnalyticsDatasource) |

`SERVICE_SCOPE = "serviceScope"` is a named `CoroutineScope` qualifier defined in `:common` `Config.kt`.

### Representative behaviors

- **`SongRepositoryImpl`** — purely-local reads (`getAllSongs`, `getLikedSongs`, `getDownloadedSongs` via
  `getFullDataFromDB`), plus remote ops via `YouTube`: `getSongInfo` (fetch → map to `SongInfoEntity` →
  `emit` → cache `insertSongInfo`; on failure fall back to cached `getSongInfoEntity`), `getRelatedData`
  (`youTube.next(WatchEndpoint(videoId))` → `Resource<Pair<List<Track>,String?>>`), `getRadioFromEndpoint`,
  `getContinueTrack` (handles `RRDAMVM…` radio prefix vs playlist continuation), `addToYouTubeLiked`/
  `removeFromYouTubeLiked`, `downloadToFile` (maps `youTube.download(...)` progress to `DownloadProgress`).
  **Order-preservation gotcha:** `getSongsByListVideoId` re-sorts results by the input list because
  `WHERE videoId IN (...)` returns rowid order, not caller order — it builds `associateBy { videoId }` then
  `listVideoId.mapNotNull { byId[it] }`. Album tracks, local-playlist items, and queue snapshots depend on it.
- **`AnalyticsRepositoryImpl`** — pure pass-through to `AnalyticsDatasource`, each method returns
  `Flow<…>` via `flow{ emit(…) }.flowOn(Dispatchers.IO)` (or `withContext` for the delete).
- **`LocalPlaylistRepositoryImpl`** — owns the Paging integration (§8); `listTrackFlow(id)` maps the raw
  `tracks` JSON column through `Converters().fromString(...)`; reorder/sync logic uses
  `shiftPositions*`, `editPositionOfSongInPlaylist`, `set_video_id`, and `verifyYouTubePlaylistId`.

---

## 8. Paging

Library: `androidx.paging` (`paging-common` 3.5.0 in `:data`; `paging-compose` consumed in `:composeApp`).

Two `internal PagingSource`s in `paging/LocalPlaylistPagingSource.kt`, both keyed differently and selected by
`FilterState` inside `LocalPlaylistRepositoryImpl.getTracksPaging(id, filter): Flow<PagingData<Pair<SongEntity, PairSongLocalPlaylist>>>`:

- **`LocalPlaylistPagingSource : PagingSource<Int, Pair<SongEntity, PairSongLocalPlaylist>>`** — used for
  `FilterState.CustomOrder` and `FilterState.Title`. Offset-based: `key ?: 0` is the page index;
  `localDataSource.getPlaylistPairSongByOffset(playlistId, filter, offset=currentPage)` returns ≤50 pairs;
  then `getSongByListVideoIdFull(pair.songId…)`, joined back via `associateBy { videoId }` and **re-ordered to
  match the pair list** (`mapNotNull { idValue[it.songId]?.let { s -> s to it } }`). `nextKey = if songs empty
  null else currentPage+1`. `Pager(PagingConfig(pageSize=100, prefetchDistance=5))`.
- **`LocalPlaylistTimeBasedPagingSource : PagingSource<Long, …>`** — used for `OlderFirst`/`NewerFirst`.
  **Keyset pagination** keyed by `inPlaylist` epoch-millis (its own `Converters()` instance converts
  `LocalDateTime ↔ Long`). For `NewerFirst` page 0 it seeds from `getNewestPlaylistPairSong` and prepends it;
  otherwise it converts the `Long` key to a `LocalDateTime` cut-point and calls
  `getPlaylistPairSongByTime(...)`. `nextKey` = last pair's `inPlaylist` as epoch millis, nulled when empty or
  unchanged (to stop the loop). `getRefreshKey` resolves the anchor item's `inPlaylist` back to a `Long`.

`FilterState` (in `:domain` `utils`): `CustomOrder`, `Title`, `OlderFirst`, `NewerFirst` — the first two are
offset-paged, the last two keyset-paged.

---

## 9. Mapping & parsing

- **`mapping/Mapping.kt`** (~502 lines) — `internal` extension functions converting service DTOs ↔ domain
  models/entities. E.g. `SongItem.toTrack()`, `VideoItem.toTrack()`, `List<SongItem>?.toListTrack()`
  (`@JvmName("SongItemtoTrack")`), `Track.toSongItemForDownload()`, `YouTubeWatchEndpoint.toWatchEndpoint()`,
  plus lyrics/canvas/account mappers pulling from `kotlinytmusicscraper.models`, `spotify.model.*`,
  `org.simpmusic.lyrics.models.*` (uses `parseSyncedLyrics`/`parseRichSyncLyrics`/`parseUnsyncedLyrics`).
- **`parser/`** — converts the scraper's *Page DTOs into domain browse models:
  `parseAlbumData(AlbumPage): AlbumBrowse` (formats duration `"%02d:%02d"`, builds `Track`/`ResultAlbum`,
  maps `otherVersion`), and the larger `HomeParser` (833 LOC), `PlaylistParser` (544), `MoodsGenresParser`
  (338), `ArtistParser`, `ChartParser`, `RelatedParser`, `LibraryPlaylistParser`. `toListThumbnail()` lives
  here and is reused widely.
- **`parser/search/`** — one parser per search result type: `SongResultParser`, `VideoResultParser`,
  `AlbumResultParser`, `ArtistResultParser`, `PlaylistResultParser`. Used by `SearchRepositoryImpl`.

These are the layer's "anti-corruption" boundary: service shapes never leak above `:data`.

---

## 10. DI wiring (3 Koin modules)

**`databaseModule`** (`di/DatabaseModule.kt`) — all `single(createdAtStart = true)`:
1. `Converters()`.
2. `MusicDatabase` = `getDatabaseBuilder(get<Converters>()).setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()`.
3. `DatabaseDao` = `get<MusicDatabase>().getDatabaseDao()`.
4. `LocalDataSource(get<DatabaseDao>())`, `AnalyticsDatasource(get<DatabaseDao>())`.
5. `createDataStoreInstance()` → `DataStore<Preferences>`.
6. `DataStoreManager` = `DataStoreManagerImpl(get())`.
7. **Service singletons** (lifted here so they're shared app-wide): `YouTube()`, `Spotify()`, `AiClient()`, `SimpMusicLyricsClient()`.

**`repositoryModule`** (`di/RepositoryModule.kt`) — the 16 bindings in §7. `CommonRepositoryImpl` additionally
runs `.init("${fileDir()}/ytdlp-cookie.txt", get())` at creation (writes the yt-dlp cookie file path).

**`MediaHandlerModule.kt`** + `mediaservice/ExpectMediaHandler.kt` — binds the platform media-service handler
(`ExpectMediaHandler` is `expect`, actuals: Android `MediaServiceHandlerImpl`/`ExpectMediaHandler.android.kt`,
JVM `JvmMediaPlayerHandlerImpl`/`mac/*`, iOS stubs). `di/loader/Loader.kt` is the `expect` bootstrap each
platform uses to assemble the Koin module list.

`platform(libs.koin.bom)` + `koin-core` (commonMain), `koin-android` (androidMain). `createdAtStart = true`
everywhere means the DB/DataStore/services are eagerly built when Koin starts.

---

## 11. Dependencies (version-catalog aliases)

commonMain: `kotlin-stdlib`, `kotlinx-serialization-json`, `datastore-preferences` (1.2.1),
`room-runtime` (2.8.4), `androidx-sqlite-bundled` (2.6.2), `androidx-room-migration`, `koin-core`,
`paging-common` (3.5.0) — and module deps `projects.{common, domain, aiService, lyricsService, spotify,
kotlinYtmusicScraper, kizzy}`.
androidMain: `koin-android`, `room-ktx`, `projects.media3`.
jvmMain: `projects.mediaJvm`, `nowplaying` (org.simpmusic:nowplayingcenter 0.0.1), `jna`, `jna-platform`.
Build plugins (`build.gradle.kts`): `kotlin-multiplatform`, `android-kotlin-multiplatform-library`,
`android-lint`, `kotlin-serialization`, `room` (id `androidx.room` 2.8.4), `ksp`. `jvmToolchain(21)`,
android `compileSdk=37 minSdk=26 namespace=com.maxrave.data`. Compiler args:
`-Xmulti-dollar-interpolation`, `-Xwhen-guards`. `CompileArtProfileTask` disabled.

**Who depends on `:data`:** only the app entry points (`androidApp` directly; `composeApp`/`desktopApp`
indirectly through Koin module loading) — never via direct class import, always via `:domain` interfaces.

---

## 12. Gotchas / do-not-forget

1. **Entities live in `:domain`, not `:data`.** Room annotations are on the domain data classes; `:data`
   only owns `@Database`/`@Dao`/`Converters`/migrations. Don't move them.
2. `DatabaseDao.kt` and `createDataStore.kt` have **no package** → `import DatabaseDao` / top-level imports.
3. `Converters` is `@ProvidedTypeConverter` — you **must** pass it via `.addTypeConverter(converters)` in
   every platform builder, and it must be a Koin singleton.
4. **All timestamps are epoch-millis UTC.** Keep `TimeZone.UTC` in both converter directions.
5. Driver + IO context are set **once** in `databaseModule` (`BundledSQLiteDriver`, `Dispatchers.IO`), not in
   the per-platform `actual`s. iOS needs `linkerOpts("-lsqlite3")` and `isStatic=true`.
6. **Manual migrations (5→6, 10→11, 12→13) are Android-only.** They live inside the Android `actual` builder.
   Desktop/iOS rely solely on AutoMigrations + a fresh DB. A reconstructed JVM/iOS DB cannot upgrade an old
   Android schema across those manual steps.
7. The `on_delete_pair_song_local_playlist` trigger (Android `onOpen`) keeps `position` contiguous after
   deletes — without it, drag-reorder math breaks. It's created idempotently each open.
8. `WHERE id IN (...)` does **not** preserve order; repositories re-sort (`getSongsByListVideoId`, paging
   sources). Forget this and album/queue/playlist ordering scrambles.
9. Insert conflict strategy is load-bearing: user-state tables use `IGNORE` so re-inserting a song from a
   remote fetch doesn't wipe `liked`/`inLibrary`; cache/format tables use `REPLACE`.
10. `insertLocalPlaylistReturnId` exists specifically because Spotify import needs the new row id immediately.
11. `getFullDataFromDB { limit, offset -> … }` (extension) is the canonical "fetch everything in 100-row
    pages" helper used by most "getAll…" repository flows; the DAO's `@Transaction` aggregators do the same
    inline for downloaded/downloading playlists.
12. `GoogleAccountEntity` table name is the class name (`GoogleAccountEntity`), not snake_case — it has no
    explicit `tableName`.
13. KSP is per-target (`kspAndroid`/`kspJvm`/`kspIosArm64`/`kspIosSimulatorArm64`) — there is no `kspCommon`.
    Schemas are exported to `core/data/schemas/` and committed; bumping `version` requires a new JSON + an
    AutoMigration (or manual migration) edge or the build fails room schema validation.

---

## 13. Reconstruction checklist (ordered)

1. **Module skeleton.** Create `:data` KMP module (android/jvm/iosArm64/iosSimulatorArm64). Apply plugins
   `kotlin.multiplatform`, `android.kotlin.multiplatform.library`, `kotlin.serialization`, `androidx.room`,
   `ksp`. Set `room { schemaDirectory("$projectDir/schemas") }`, `jvmToolchain(21)`, compiler args
   `-Xmulti-dollar-interpolation -Xwhen-guards`. Add deps: room-runtime, androidx-sqlite-bundled,
   room-migration, datastore-preferences, paging-common, koin-core/bom, serialization-json, and
   `projects.{common,domain,aiService,lyricsService,spotify,kotlinYtmusicScraper,kizzy}`. Wire KSP per target.
   iOS framework `dataKit` static + `-lsqlite3`.
2. **Entities** (in `:domain`): create the 21 `@Entity` data classes (§3.2) with their PKs, FKs, indices,
   `@ColumnInfo` names/defaults, and the `RecentlyType`/`PlaylistType`/`HomeContentType` interface impls.
   Add the analytics query DTOs (`TopPlayedTracks/Artist/Album`) and `PodcastWithEpisodes` projection.
3. **Converters**: `@ProvidedTypeConverter class Converters` with the 12 converters (§3.3), shared
   `Json{ignoreUnknownKeys; encodeDefaults; explicitNulls=false}`, UTC epoch-millis time conversion.
4. **DatabaseDao**: top-level `@Dao interface DatabaseDao` (no package) with all queries (§4), correct
   `@Insert` conflict strategies, the `@Transaction` aggregators, `@RawQuery raw` + `checkpoint()`.
5. **`MusicDatabase`**: `@Database(entities=…, version=22, exportSchema=true, autoMigrations=[…])`,
   `@TypeConverters(Converters::class)`, `abstract fun getDatabaseDao()`. Declare `expect getDatabaseBuilder`
   /`getDatabasePath`. Add the two `AutoMigrationSpec`s (`AutoMigration7_8` delete-table `format`,
   `AutoMigration11_12` delete-column). Generate/commit `schemas/…/22.json`.
6. **Platform DB actuals**: Android (`Room.databaseBuilder(Context, …, DB_NAME)` + manual migrations 5→6,
   10→11, 12→13 + `onOpen` trigger), JVM (`name = ~/.simpmusic/db/DB_NAME`), iOS (NSDocumentDirectory).
   All call `.addTypeConverter(converters)`.
7. **DataStore**: `createDataStore(producePath)` factory (okio path), `expect createDataStoreInstance()` +
   actuals (Android filesDir/datastore, JVM ~/.simpmusic, iOS docs). Implement `DataStoreManagerImpl` against
   the `:domain` `DataStoreManager` interface (key-per-setting, read Flow + IO `edit` write).
8. **DataSources**: `internal LocalDataSource(dao)` and `internal AnalyticsDatasource(dao)` delegating, with
   the `FilterState`-switching pair-song helpers and `favoritePodcast`/`updatePodcastInLibraryNow`/`LastXDays`.
9. **Mapping/parsing**: port `mapping/Mapping.kt` and the `parser/`(+`parser/search/`) functions so service
   DTOs become domain models/entities. Add `extension/DatabaseExt.kt` `getFullDataFromDB`.
10. **Paging**: the two `PagingSource`s (offset + time-keyset) with the song re-order join.
11. **Repositories**: the 16 `internal *Impl` (flow/`flowOn(IO)` reads, `withContext(IO)` writes,
    `Resource`/`LocalResource` wrapping of remote calls). Preserve constructor arg order from §7.
12. **DI**: `databaseModule` (Converters → DB w/ `BundledSQLiteDriver()` + `setQueryCoroutineContext(IO)` →
    Dao → DataSources → DataStore → DataStoreManager → service singletons), `repositoryModule` (bind
    interface→Impl, `CommonRepositoryImpl.init(...)`), `MediaHandlerModule` + `ExpectMediaHandler` actuals,
    `di/loader/Loader` actuals. Everything `single(createdAtStart=true)`.
13. **Verify** with Room schema export against `schemas/22.json` (identityHash must match) and confirm AppStart
    Koin graph resolves (DB + DataStore eagerly created).
