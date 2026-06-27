# Subsystem 02 — Settings & Preferences Catalog

> Reconstruction-grade spec for SimpMusic's preference-persistence layer and the Settings UI that drives it.
> Covers: the `DataStoreManager` domain interface, its multiplatform `DataStoreManagerImpl`, the AndroidX
> DataStore (Preferences) factory wiring, the `SettingsViewModel` (+ Android/JVM `expect/actual` halves), and the
> `SettingScreen` UI. This is also the authoritative **persistence/config spec**: every key, type, default, and the
> UI control that toggles it.

---

## 1. Purpose & Responsibility

This subsystem is the single source of truth for **all user-tunable preferences and persisted app state** that is
*not* relational data (relational data lives in Room). It is a typed key/value store backed by **AndroidX DataStore
Preferences** (Protobuf-serialized `.preferences_pb` file). It serves three roles:

1. **Preference catalog** — UI-visible settings (quality, language, lyrics provider, proxy, crossfade, etc.).
2. **Persisted runtime state** — non-UI persisted state (cookies, tokens, recent song/position, visitor data,
   shuffle/repeat keys, open-app counter, player volume, playback speed/pitch).
3. **Feature flags / integration config** — AI provider + keys, Discord token, Spotify tokens, SponsorBlock
   categories, auto-backup config.

### Place in the Clean Architecture dependency rule

```
composeApp (SettingsViewModel, SettingScreen)
    │  depends only on the interface ↓
    ▼
domain  ── interface DataStoreManager (core/domain/.../manager/DataStoreManager.kt)
    ▲  implemented by ↓
    │
data    ── DataStoreManagerImpl  (core/data/.../dataStore/DataStoreManagerImpl.kt)
           + expect/actual createDataStoreInstance()  (android/jvm/ios)
           + createDataStore() factory  (core/data/.../createDataStore.kt)
```

- `composeApp` **never** sees `DataStoreManagerImpl` — it injects the `DataStoreManager` interface via Koin.
- The interface lives in `:domain`; the implementation lives in `:data`. This obeys the strict rule
  `composeApp → domain → data → … → common`.
- `:common` supplies constants (`SETTINGS_FILENAME`, `SELECTED_LANGUAGE`, `SUPPORTED_LANGUAGE`, `QUALITY`,
  `VIDEO_QUALITY`, `SponsorBlockType`, `Config`).

---

## 2. Files in scope

| File | Module / source set | Role |
|------|---------------------|------|
| `core/domain/src/commonMain/kotlin/com/maxrave/domain/manager/DataStoreManager.kt` | `:domain` commonMain | Interface + `Values` companion constants + `ProxyType` enum |
| `core/data/src/commonMain/kotlin/com/maxrave/data/dataStore/DataStoreManagerImpl.kt` | `:data` commonMain | Implementation, all `Preferences.Key`s, defaults; declares `expect fun createDataStoreInstance()` |
| `core/data/src/commonMain/kotlin/createDataStore.kt` | `:data` commonMain (default package) | `createDataStore(producePath)` factory wrapping `PreferenceDataStoreFactory.createWithPath` |
| `core/data/src/androidMain/kotlin/com/maxrave/data/dataStore/DataStoreManagerImpl.android.kt` | `:data` androidMain | `actual createDataStoreInstance()` → `filesDir/datastore/settings.preferences_pb` |
| `core/data/src/jvmMain/kotlin/com/maxrave/data/dataStore/DataStoreManagerImpl.jvm.kt` | `:data` jvmMain | `actual` → `~/.simpmusic/settings.preferences_pb` |
| `core/data/src/iosMain/kotlin/com/maxrave/data/dataStore/DataStoreManagerImpl.ios.kt` | `:data` iosMain | `actual` → NSDocumentDirectory/settings.preferences_pb |
| `core/data/src/commonMain/kotlin/com/maxrave/data/di/DatabaseModule.kt` | `:data` commonMain | Koin `databaseModule` — registers `DataStore<Preferences>` + `DataStoreManager` |
| `composeApp/.../viewModel/SettingsViewModel.kt` | `:composeApp` commonMain | ViewModel; mirrors DataStore Flows into StateFlows; `expect` backup/restore/locale fns |
| `composeApp/.../viewModel/SettingsViewModel.android.kt` | `:composeApp` androidMain | `actual` backup/restore (ZIP), storage fraction, locale change |
| `composeApp/.../viewModel/SettingsViewModel.jvm.kt` | `:composeApp` jvmMain | `actual` backup/restore (ZIP), no storage fraction, locale change |
| `composeApp/.../ui/screen/home/SettingScreen.kt` | `:composeApp` commonMain | The settings UI (~2637 lines), 11 sections |
| `composeApp/.../ui/component/SettingItem.kt` | `:composeApp` commonMain | Reusable row composable (title/subtitle + optional Switch / click / custom view) |
| `composeApp/.../di/ViewModelModule.kt` | `:composeApp` commonMain | Koin `viewModel { SettingsViewModel(...) }` registration |

---

## 3. DataStore plumbing (data layer)

### 3.1 `createDataStore` factory — `core/data/.../createDataStore.kt`

Lives in the **default (root) package** (no `package` line). Signature:

```kotlin
fun createDataStore(producePath: () -> String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        produceFile = { producePath().toPath() }   // okio.Path
    )
```

- Uses Okio `Path` (`okio.Path.Companion.toPath`). `PreferenceDataStoreFactory.createWithPath` is the KMP-friendly
  factory (works on Android/JVM/iOS).
- The file is a single `.preferences_pb` Protobuf file.

### 3.2 `expect fun createDataStoreInstance(): DataStore<Preferences>`

Declared at the bottom of `DataStoreManagerImpl.kt` (commonMain). Provides the per-platform path. **All three platforms
use the same filename**: `"$SETTINGS_FILENAME.preferences_pb"` where `SETTINGS_FILENAME = "settings"` (from `:common`
`Config.kt`). So the persisted file is always `settings.preferences_pb`.

| Platform | `actual` location | Resolved path |
|----------|-------------------|---------------|
| Android | `DataStoreManagerImpl.android.kt` | `getKoin().get<Context>().filesDir.resolve("datastore/settings.preferences_pb").absolutePath` → `<app filesDir>/datastore/settings.preferences_pb` |
| JVM/Desktop | `DataStoreManagerImpl.jvm.kt` | `File(getHomeFolderPath(listOf(".simpmusic")), "settings.preferences_pb")` → `~/.simpmusic/settings.preferences_pb` |
| iOS | `DataStoreManagerImpl.ios.kt` | `NSDocumentDirectory` + `/settings.preferences_pb` (via `NSFileManager.defaultManager.URLForDirectory`) |

> **Gotcha (backup/restore relies on this):** Android stores the file under a `datastore/` subfolder, JVM does not.
> The backup/restore code (Section 6) hard-codes these paths. The ZIP entry name is always
> `settings.preferences_pb` (no folder), but the Android extraction target is `filesDir/datastore/...`.

### 3.3 Koin registration — `databaseModule` in `DatabaseModule.kt`

```kotlin
// Datastore (eager — createdAtStart = true)
single(createdAtStart = true) { createDataStoreInstance() }                 // DataStore<Preferences>
single<DataStoreManager>(createdAtStart = true) {                            // bound to the interface
    DataStoreManagerImpl(get<DataStore<Preferences>>())
}
```

- `DataStoreManagerImpl` is `internal` — only reachable inside `:data`. Consumers resolve `DataStoreManager`.
- Both singletons are `createdAtStart = true` (instantiated when the Koin graph starts).
- `databaseModule` also registers Room DB, `YouTube`, `Spotify`, `AiClient`, `SimpMusicLyricsClient`.

### 3.4 `DataStoreManagerImpl` — implementation pattern

`internal class DataStoreManagerImpl(private val settingsDataStore: DataStore<Preferences>) : DataStoreManager`

Every preference follows one of two idiomatic shapes:

**Read (Flow):**
```kotlin
override val <name>: Flow<T> =
    settingsDataStore.data.map { preferences -> preferences[<KEY>] ?: <default> }
```

**Write (suspend):**
```kotlin
override suspend fun set<Name>(value: T) {
    withContext(Dispatchers.IO) {
        settingsDataStore.edit { settings -> settings[<KEY>] = value }
    }
}
```

Key conventions:
- **Boolean values are stored as Strings** `"TRUE"` / `"FALSE"` (the `TRUE`/`FALSE` constants), NOT as boolean keys.
  So most "boolean" preferences are `stringPreferencesKey` and the setter does `if (x) TRUE else FALSE`.
- A handful are genuinely typed: `intPreferencesKey`, `longPreferencesKey`, `floatPreferencesKey`.
- Two setters are **synchronous** and use `runBlocking` (not `suspend`): `setPlaybackSpeed(Float)` and
  `setPitch(Int)` — they are called from non-suspend audio-effect contexts.
- `getJVMProxy()` is also **synchronous** (`runBlocking`) and returns a `ProxyConfiguration?` for the Ktor/OkHttp
  proxy setup.
- Arbitrary string keys: `getString(key)` / `putString(key, value)` use `stringPreferencesKey(key)` on the fly — used
  for `SELECTED_LANGUAGE`, `"CheckForUpdateAt"`, `"AccountName"`, `"AccountThumbUrl"`, and SponsorBlock category keys.

---

## 4. Public API surface — `DataStoreManager` interface

`enum class ProxyType { PROXY_TYPE_HTTP, PROXY_TYPE_SOCKS }` (nested).

`companion object Values` constants (string literals you must reproduce exactly):

```kotlin
const val SIMPMUSIC = "simpmusic"
const val YOUTUBE = "youtube"
const val LRCLIB = "lrclib"
const val BETTER_LYRICS = "better_lyrics"

const val FDROID = "fdroid"
const val GITHUB_FOSS_NIGHTLY = "github_foss_nightly"
const val GITHUB = "github_release"

const val REPEAT_MODE_OFF = "REPEAT_MODE_OFF"
const val REPEAT_ONE = "REPEAT_ONE"
const val REPEAT_ALL = "REPEAT_ALL"

const val TRUE = "TRUE"
const val FALSE = "FALSE"

const val CROSSFADE_DURATION_AUTO = 0

const val PROXY_TYPE_HTTP = "http"
const val PROXY_TYPE_SOCKS = "socks"

const val AI_PROVIDER_GEMINI = "gemini"
const val AI_PROVIDER_OPENAI = "openai"
const val AI_PROVIDER_CUSTOM_OPENAI = "custom_openai"

const val LOCAL_PLAYLIST_FILTER_OLDER_FIRST = "older_first"
const val LOCAL_PLAYLIST_FILTER_NEWER_FIRST = "newer_first"
const val LOCAL_PLAYLIST_FILTER_TITLE = "title"
const val LOCAL_PLAYLIST_FILTER_CUSTOM_ORDER = "custom_order"

const val AUTO_BACKUP_FREQUENCY_DAILY = "daily"
const val AUTO_BACKUP_FREQUENCY_WEEKLY = "weekly"
const val AUTO_BACKUP_FREQUENCY_MONTHLY = "monthly"
```

Non-trivial signatures (everything else is a `val <x>: Flow<…>` + `suspend fun set<X>(…)` pair):

```kotlin
val appVersion: Flow<String>; suspend fun setAppVersion(version: String)
val openAppTime: Flow<Int>
suspend fun openApp()            // increments openAppTime by 1
suspend fun resetOpenAppTime()   // sets to 0
suspend fun doneOpenAppTime()    // sets to 31 (sentinel: "review prompt already handled")

fun getString(key: String): Flow<String?>
suspend fun putString(key: String, value: String)

val cookie: Flow<String>; val pageId: Flow<String>; val loggedIn: Flow<String>
suspend fun setCookie(cookie: String, pageId: String?)   // writes COOKIE + PAGE_ID (pageId ?: "")
suspend fun setLoggedIn(logged: Boolean)                 // stores TRUE/FALSE

val shuffleKey: Flow<String>; val repeatKey: Flow<String>
suspend fun recoverShuffleAndRepeatKey(shuffle: Boolean, repeat: Int)
    // repeat: 1→REPEAT_ONE, 2→REPEAT_ALL, 0/else→REPEAT_MODE_OFF

val recentMediaId: Flow<String>; val recentPosition: Flow<String>
suspend fun saveRecentSong(mediaId: String, position: Long)   // position stored as String

suspend fun getSponsorBlockCategories(): ArrayList<String>
suspend fun setSponsorBlockCategories(categories: ArrayList<String>)
    // each SponsorBlockType.value is its own string key = TRUE/FALSE

val proxyType: Flow<ProxyType>; suspend fun setProxyType(proxyType: ProxyType)
fun getJVMProxy(): ProxyConfiguration?   // synchronous (runBlocking); null when usingProxy != TRUE

val playbackSpeed: Flow<Float>; fun setPlaybackSpeed(speed: Float)   // NON-suspend
val pitch: Flow<Int>;            fun setPitch(pitch: Int)            // NON-suspend

val contributorName: Flow<String>; val contributorEmail: Flow<String>
suspend fun setContributorLyricsDatabase(contributor: Pair<String,String>?)  // null → clears both
```

`ProxyConfiguration` (referenced from `:domain` `data.model.network`):
`ProxyConfiguration(host: String, port: Int, type: ProxyType, username: String?, password: String?)`. In
`getJVMProxy()`, empty username/password strings are coerced to `null` via `.ifEmpty { null }`.

---

## 5. Complete Preference Catalog (persistence spec)

Format: **Property** (interface `val`) · **Key string** · **Type** · **Default** · **What it controls** · **UI control**.
"bool→str" means stored as `"TRUE"`/`"FALSE"` via `stringPreferencesKey`. Grouped by `SettingScreen` section
(Section 7 lists section order). Items without a UI control are persisted runtime state.

### 5.1 User Interface section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `translucentBottomBar` | `translucent_bottom_bar` | bool→str | `TRUE` | See content behind bottom nav | Switch |
| `blurFullscreenLyrics` | `blur_fullscreen_lyrics` | bool→str | `FALSE` | Blur fullscreen lyrics bg | Switch |
| `blurPlayerBackground` | `blur_player_background` | bool→str | `FALSE` | Blur player bg | Switch |
| `enableLiquidGlass` | `liquid_glass` | bool→str | `FALSE` | iOS-style liquid glass (Android-only; auto-forced off on non-Android in VM `init`) | Switch (Android only) |

### 5.2 Content section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| (YouTube account) | uses `loggedIn`,`cookie`,`pageId` + Room accounts | — | — | YouTube account mgmt | Click → account screen |
| `language` (read via `getString(SELECTED_LANGUAGE)`) | `selected_language` | String | `SUPPORTED_LANGUAGE.codes.first()` = `"en-US"` | App language | Click → select-one dialog (26 langs) + restart warning |
| `location` | `location` | String | `"VN"` | Content country | Click → select-one dialog (ISO country codes) |
| `quality` | `quality` | String | `QUALITY.items[0]` = `"Low - 66kps"` | Audio streaming quality | Click → select-one (`Low/Medium/High`) |
| `downloadQuality` | `download_quality` | String | `QUALITY.items[0]` | Audio download quality | Click → select-one |
| `watchVideoInsteadOfPlayingAudio` | `watch_video_instead_of_playing_audio` | bool→str | `FALSE` | Play video track instead of audio-only | Switch |
| `videoQuality` | `video_quality` | String | `"720p"` | Video streaming quality | Click → select-one (`1080p/720p/360p`) |
| `videoDownloadQuality` | `video_download_quality` | String | `"720p"` | Video download quality | Click → select-one |
| `sendBackToGoogle` | `send_back_to_google` | bool→str | `FALSE` | Send listening history to Google | Switch |
| `explicitContentEnabled` | `explicit_content_enabled` | bool→str | `TRUE` | Allow explicit content | Switch |
| `keepYouTubePlaylistOffline` | `keep_youtube_playlist_offline` | bool→str | `FALSE` | Keep YT playlists offline | Switch |
| `localTrackingEnabled` | `local_tracking_enabled` | bool→str | `FALSE` | Local listening tracking | Switch |
| `combineLocalAndYouTubeLiked` | `combine_local_and_youtube_liked` | bool→str | `FALSE` | Merge local + YT liked songs | Switch |
| `usingProxy` | `using_proxy` | bool→str | `FALSE` | Enable proxy | Switch (reveals sub-rows) |
| `proxyType` | `proxy_type` | enum→str (`http`/`socks`) | `PROXY_TYPE_HTTP` | Proxy protocol | Click → select-one (HTTP/SOCKS) |
| `proxyHost` | `proxy_host` | String | `""` | Proxy host | Click → text-field (validated by `isValidProxyHost`) |
| `proxyPort` | `proxy_port` | Int | `8000` | Proxy port | Click → text-field (validated `toIntOrNull`) |
| `proxyUsername` | `proxy_username` | String | `""` | Proxy auth user | Click → text-field |
| `proxyPassword` | `proxy_password` | String | `""` | Proxy auth pass | Click → text-field |

### 5.3 Playback section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `normalizeVolume` | `normalize_volume` | bool→str | `FALSE` | Loudness normalization | Switch |
| `skipSilent` | `skip_silent` | bool→str | `FALSE` | Skip silence | Switch |
| `saveStateOfPlayback` | `save_state_of_playback` | bool→str | `FALSE` | Persist shuffle/repeat | Switch |
| `saveRecentSongAndQueue` | `save_recent_song` | bool→str | `FALSE` | Persist last song + queue | Switch |
| `endlessQueue` | `endless_queue` | bool→str | `FALSE` | Auto-extend queue (radio) | Switch |
| `crossfadeEnabled` | `crossfade_enabled` | bool→str | `FALSE` | Enable crossfade | Switch |
| `crossfadeDuration` | `crossfade_duration` | Int (ms) | `5000` | Crossfade length (0 = `CROSSFADE_DURATION_AUTO`) | Slider/select |
| `crossfadeDjMode` | `crossfade_dj_mode` | bool→str | `TRUE` | DJ-style crossfade | Switch |
| `maxSongCacheSize` | `maxSongCacheSize` | Int (MB; -1 = ∞) | `-1` | Player cache cap | Click → select-one (`LIMIT_CACHE_SIZE`) |
| `keepServiceAlive` | `keep_service_alive` | bool→str | `FALSE` | Keep playback service alive | Switch |
| `killServiceOnExit` | `kill_service_on_exit` | bool→str | `FALSE` | Stop service when app closes | Switch |
| `playerVolume` | `player_volume` | Float (0..1) | `1.0` | Player volume (coerced 0..1) | runtime (not a settings row) |
| `playbackSpeed` | `playback_speed` | Float | `1.0` | Tempo | player UI (non-suspend setter) |
| `pitch` | `pitch` | Int | `0` | Pitch shift | player UI (non-suspend setter) |
| `shuffleKey` | `shuffle_key` | bool→str | `FALSE` | Persisted shuffle | runtime |
| `repeatKey` | `repeat_key` | String | `REPEAT_MODE_OFF` | Persisted repeat | runtime |
| `recentMediaId` | `recent_song_media_id` | String | `""` | Last-played media id | runtime |
| `recentPosition` | `recent_song_position` | String | `"0"` | Last-played position (ms as string) | runtime |

### 5.4 Lyrics section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `lyricsProvider` | `lyrics_provider` | String | `SIMPMUSIC` | Main lyrics source (`simpmusic`/`youtube`/`lrclib`/`better_lyrics`/`spotify`) | Click → select-one |
| `enableTranslateLyric` | `use_translation_language` | bool→str | `FALSE` | Enable lyric translation | Switch |
| `translationLanguage` | `translation_language` | String | first 2 chars of `language` (else `"en"`) | Target translate lang | Click → select-one |
| `youtubeSubtitleLanguage` | `youtube_subtitle_language` | String | first 2 chars of `language` (else `"en"`) | YT caption language | Click → select-one |
| `helpBuildLyricsDatabase` | `help_build_lyrics_database` | bool→str | `FALSE` | Contribute lyrics to SimpMusic DB | Switch |
| `contributorName` | `contributor_name` | String | `""` | Lyrics contributor name | text-field |
| `contributorEmail` | `contributor_email` | String | `""` | Lyrics contributor email | text-field |

### 5.5 AI section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `aiProvider` | `ai_provider` | String | `AI_PROVIDER_GEMINI` (VM state inits to `AI_PROVIDER_OPENAI`) | AI backend (`gemini`/`openai`/`custom_openai`) | Click → select-one |
| `aiApiKey` | `ai_gemini_api_key` | String | `""` | AI API key (presence → `isHasApiKey`) | text-field |
| `useAITranslation` | `use_ai_translation` | bool→str | `FALSE` | Use AI for lyric translation | Switch |
| `customModelId` | `custom_model_id` | String | `""` | Custom OpenAI model id | text-field |
| `customOpenAIBaseUrl` | `custom_openai_base_url` | String | `""` | Custom OpenAI base URL | text-field |
| `customOpenAIHeaders` | `custom_openai_headers` | String | `""` | Custom OpenAI headers | text-field |

> **Default mismatch (do not "fix" blindly):** the DataStore default for `aiProvider` is `AI_PROVIDER_GEMINI`, but
> the ViewModel `_aiProvider` StateFlow initializes to `AI_PROVIDER_OPENAI`. The persisted value wins once the Flow
> emits; the VM seed only matters for the first frame.

### 5.6 Spotify section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `spdc` | `sp_dc` | String | `""` | Spotify `sp_dc` cookie (login state: non-empty = logged in) | Click → login screen / logout |
| `spotifyLyrics` | `spotify_lyrics` | bool→str | `FALSE` | Use Spotify lyrics | Switch |
| `spotifyCanvas` | `spotify_canvas` | bool→str | `FALSE` | Show Spotify Canvas video | Switch |
| `spotifyClientToken` | `spotify_client_token` | String | `""` | Spotify client token | runtime |
| `spotifyClientTokenExpires` | `spotify_client_token_expires` | Long | `0` | Client token expiry epoch | runtime |
| `spotifyPersonalToken` | `spotify_personal_token` | String | `""` | Spotify personal token | runtime |
| `spotifyPersonalTokenExpires` | `spotify_personal_token_expires` | Long | `0` | Personal token expiry epoch | runtime |

### 5.7 Discord Integration section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `discordToken` | `discord_token` | String | `""` | Discord auth token (non-empty → `discordLoggedIn`) | Click → login / `logOutDiscord()` |
| `richPresenceEnabled` | `rich_presence` | bool→str | `FALSE` | Enable Discord Rich Presence | Switch |

### 5.8 SponsorBlock section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `sponsorBlockEnabled` | `sponsor_block_enabled` | bool→str | `FALSE` | Master toggle | Switch |
| (categories) | one string key per `SponsorBlockType.value` | bool→str each | `FALSE` (absent) | Which segment types to skip | multi-select dialog |

`SponsorBlockType.value` keys (each its own `stringPreferencesKey`): `sponsor`, `selfpromo`, `interaction`,
`intro`, `outro`, `preview`, `music_offtopic`, `poi_highlight`, `filler`.
`getSponsorBlockCategories()` returns the list of keys whose value == `TRUE`. `setSponsorBlockCategories(list)` writes
`TRUE` for every member of `list` and `FALSE` for every other `SponsorBlockType`.

> **Latent bug to preserve/note:** in `setSponsorBlockCategories`, the "unselected" branch writes the key using
> `category.toString()` (the data-object class name) rather than `category.value`, whereas the selected branch and the
> reader use `category.value`. Reproduce faithfully unless explicitly told to fix.

### 5.9 Storage section (no persisted prefs; actions only)

Computed/derived (not stored in DataStore):
- `cacheSize` (`Config.PLAYER_CACHE`), `downloadedCacheSize` (`Config.DOWNLOAD_CACHE`),
  `canvasCacheSize` (`Config.CANVAS_CACHE`), `thumbCacheSize` (Coil disk cache size), `fraction`
  (`SettingsStorageSectionFraction`, Android-only — JVM returns `null`).
- Actions: `clearPlayerCache()`, `clearDownloadedCache()` (also flips downloaded songs to
  `DownloadState.STATE_NOT_DOWNLOADED` and calls `downloadUtils.removeAllDownloads()`), `clearCanvasCache()`,
  `clearThumbnailCache()` (clears Coil disk cache).

### 5.10 Backup section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `backupDownloaded` | `backup_downloaded` | bool→str | `FALSE` | Include downloaded audio in backup | Switch |
| `autoBackupEnabled` | `auto_backup_enabled` | bool→str | `FALSE` | Enable scheduled auto-backup | Switch |
| `autoBackupFrequency` | `auto_backup_frequency` | String | `AUTO_BACKUP_FREQUENCY_DAILY` | Cadence (`daily`/`weekly`/`monthly`) | select-one |
| `autoBackupMaxFiles` | `auto_backup_max_files` | Int | `5` | Retain N backup files | select/stepper |
| `autoBackupLastTime` | `auto_backup_last_time` | Long | `0` | Last backup epoch | runtime |

Manual actions: `backup(uri)` and `restore(uri)` (Section 6).

### 5.11 About section

| Property | Key | Type | Default | Controls | UI control |
|---|---|---|---|---|---|
| `autoCheckForUpdates` | `auto_check_for_updates` | bool→str | `TRUE` | Auto update check | Switch |
| `updateChannel` | `update_channel` | String | `GITHUB` = `"github_release"` | Update channel (`fdroid`/`github_foss_nightly`/`github_release`) | select-one |
| `shouldShowLogInRequiredAlert` | `should_show_log_in_required_alert` | bool→str | `TRUE` | Show "login required" alert | runtime/dismiss |
| `appVersion` | `app_version` | String | `""` | Persisted last-run version | runtime |
| `openAppTime` | `open_app_time` | Int | `0` | App-open counter (review prompt; 31 = done) | runtime |
| `dataSyncId` | `data_sync_id` | String | `""` | YT data sync id | runtime |
| `visitorData` | `visitor_data` | String | `""` | YT visitor data | runtime |
| `playlistFromSaved` | `from_saved_playlist` | String | `""` | Source playlist id | runtime |
| `localPlaylistFilter` | `local_playlist_filter` | String | `LOCAL_PLAYLIST_FILTER_OLDER_FIRST` | Local playlist sort | library UI |
| `chartKey` | `chart_key` | String | `"ZZ"` | Charts region | charts UI |
| `homeLimit` | `home_limit` | Int | `5` | Home feed page size | home UI |

### Key-type cross-reference (companion `Settings` keys)

- `stringPreferencesKey`: all `*_TOKEN` except expiry, all `bool→str`, all string prefs (cookie, page_id, location,
  quality, lyrics_provider, etc.).
- `intPreferencesKey`: `crossfade_duration`, `maxSongCacheSize`, `home_limit`, `proxy_port`, `pitch`,
  `open_app_time`, `auto_backup_max_files`.
- `longPreferencesKey`: `spotify_client_token_expires`, `spotify_personal_token_expires`, `auto_backup_last_time`.
- `floatPreferencesKey`: `player_volume`, `playback_speed`.

---

## 6. SettingsViewModel — flows, state, and key algorithms

`class SettingsViewModel(dataStoreManager, commonRepository, songRepository, accountRepository, cacheRepository) : BaseViewModel()`.
Injected via Koin `viewModel { SettingsViewModel(get(), get(), get(), get(), get()) }`. Additionally injects
`DownloadHandler` via `by inject()`, and uses `mediaPlayerHandler` (from `BaseViewModel`) for `getAudioSessionId()`.

### 6.1 State pattern

For nearly every preference there is a private `MutableStateFlow` + public `StateFlow` + a private `get<X>()` that
`collect`s the DataStore Flow into the StateFlow + a public `set<X>(value)` that writes via `dataStoreManager` then
re-calls `get<X>()`. Boolean prefs are converted with `value == DataStoreManager.TRUE`.

`getData()` is the bulk loader — it calls all `get*()` methods once (typically from screen entry) and launches the
storage-fraction computation. `init {}` calls `getYoutubeSubtitleLanguage()`, `getHelpBuildLyricsDatabase()`, and
launches a collector that **force-disables Liquid Glass on non-Android platforms** (`if getPlatform() != Android && it
{ setEnableLiquidGlass(false) }`).

### 6.2 Dialog state models (UI contract)

```kotlin
data class SettingAlertState(
    val title: String,
    val message: String? = null,
    val textField: TextFieldData? = null,
    val selectOne: SelectData? = null,
    val multipleSelect: SelectData? = null,
    val confirm: Pair<String, (SettingAlertState) -> Unit>,
    val dismiss: String,
) {
    data class TextFieldData(
        val label: String,
        val value: String = "",
        val verifyCodeBlock: ((String) -> Pair<Boolean, String?>)? = null, // (isValid, errorMsg)
    )
    data class SelectData(val listSelect: List<Pair<Boolean, String>>) { // (isSelected, label)
        fun getSelected(): String
        fun getListSelected(): List<String>
    }
}
data class SettingBasicAlertState(
    val title: String, val message: String? = null,
    val confirm: Pair<String, () -> Unit>, val dismiss: String,
)
```

`alertData`/`basicAlertData` StateFlows drive a single shared dialog in `SettingScreen`. A row's `onClick` calls
`viewModel.setAlertData(SettingAlertState(...))`; the dialog renders a text field, a single-select, or a multi-select
based on which field is non-null; `confirm.second(state)` applies the change.

### 6.3 Storage fraction model

```kotlin
data class SettingsStorageSectionFraction(
    otherApp, downloadCache, playerCache, canvasCache, thumbCache, appDatabase, freeSpace: Float = 0f
) { fun combine(): Float = sum of all }
```

### 6.4 expect/actual functions (declared in commonMain `SettingsViewModel.kt`)

```kotlin
expect suspend fun calculateDataFraction(cacheRepository: CacheRepository): SettingsStorageSectionFraction?
expect suspend fun restoreNative(commonRepository, uri: Uri, getData: () -> Unit = {})
expect suspend fun backupNative(commonRepository, uri: Uri, backupDownloaded: Boolean)
expect fun getPackageName(): String
expect fun getFileDir(): String
expect fun changeLanguageNative(code: String)
```

`Uri` is `com.eygraber.uri.Uri` (multiplatform URI lib).

#### Android actuals (`SettingsViewModel.android.kt`)

- `calculateDataFraction`: uses `StorageStatsManager` (`getTotalBytes`/`getFreeBytes` on `StorageManager.UUID_DEFAULT`),
  Coil disk-cache size, and `getSizeOfFile(filesDir)`; returns a valid fraction only when the accounting balances
  (`totalByte == freeSpace + otherApp + simpMusicSize + thumbSize`), else `null`.
- `backupNative`: opens the SAF `OutputStream` (`contentResolver.openOutputStream(uri.toAndroidUri())`), writes a ZIP
  containing: `settings.preferences_pb` (from `filesDir/datastore/...`), then `DB_NAME` (after
  `commonRepository.databaseDaoCheckpoint()`); if `backupDownloaded` also adds `EXOPLAYER_DB_NAME` and recursively the
  `DOWNLOAD_EXOPLAYER_FOLDER`.
- `restoreNative`: reads the ZIP, routes entries: settings → `filesDir/datastore/...`; `DB_NAME` → checkpoint+close DB
  then overwrite DB file; `EXOPLAYER_DB_NAME` → app DB path; `DOWNLOAD_EXOPLAYER_FOLDER/*` → clears folder once then
  restores files. **Then it force-restarts the app** (`Intent.makeRestartActivityTask` + `Runtime.getRuntime().exit(0)`).
- `changeLanguageNative(code)`: `AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code))`.
- `getPackageName()`/`getFileDir()` read from the Koin-resolved `Context`.

#### JVM actuals (`SettingsViewModel.jvm.kt`)

- `calculateDataFraction` → always `null` (desktop has no storage-fraction UI).
- `backupNative`/`restoreNative`: plain `File` ZIP at `uri.toString()` path; settings file at
  `~/.simpmusic/settings.preferences_pb`; only handles settings + `DB_NAME` (no ExoPlayer/download folder). Restore
  toasts and `exitProcess(0)` after 2s.
- `changeLanguageNative(code)`: `Locale.setDefault(Locale.forLanguageTag(code))` — note the `"id-ID" → "in-ID"`
  remap for legacy Java Indonesian locale.
- `getPackageName()`/`getFileDir()` return `""`.

> Helper `operator fun File.div(child: String): File` (Android file) builds nested paths used by backup/restore.

### 6.5 Account flow (lives in this VM, not strictly a preference)

`getAllGoogleAccount()`, `addAccount(cookie, netscapeCookie?)`, `setUsedAccount(acc?)`, `logOutAllYouTube()`,
`logOutDiscord()` orchestrate `accountRepository` (Room) + `dataStoreManager` (cookie/loggedIn/pageId) + writing a
`ytdlp-cookie.txt` file. They store `"AccountName"` / `"AccountThumbUrl"` via `putString`. Cookie+loggedIn are set
optimistically and rolled back on failure in `addAccount`.

---

## 7. SettingScreen UI

`composeApp/.../ui/screen/home/SettingScreen.kt` (~2637 lines). `@Composable fun SettingScreen(..., viewModel: SettingsViewModel = koinViewModel())`.
A `LazyColumn` of `item(key=...)` blocks, each beginning with a section header
`Text(stringResource(Res.string.<section>), style = typo().labelMedium, color = white)`. Section order:

1. `user_interface`  2. `content`  3. `playback`  4. `lyrics`  5. `ai`  6. `spotify`  7. `discord_integration`
8. `sponsorBlock`  9. `storage`  10. `backup`  11. `about_us`.

Each setting row is a `SettingItem`. The single shared alert/dialog is driven by `viewModel.alertData` /
`viewModel.basicAlertData`. Selection/text dialogs are built inline (e.g. language change wraps a second
`SettingAlertState` confirmation warning about restart).

### `SettingItem` composable (`ui/component/SettingItem.kt`)

```kotlin
@Composable fun SettingItem(
    title: String = "Title",
    subtitle: String = "Subtitle",
    smallSubtitle: Boolean = false,
    isEnable: Boolean = true,
    onClick: (() -> Unit)? = null,
    switch: Pair<Boolean, ((Boolean) -> Unit)>? = null, // (checked, onCheckedChange)
    onDisable: (() -> Unit)? = null,                    // fired in LaunchedEffect when !isEnable
    otherView: @Composable (() -> Unit)? = null,        // custom trailing content
)
```

Behavior: clickable only when `onClick != null && isEnable`; greyscaled (`Modifier.greyScale()`) when `!isEnable`;
renders a Material3 `Switch` when `switch != null`. The three control archetypes are: **Switch** (boolean prefs),
**click → dialog** (select-one / text-field), and **click → navigation** (account/login screens).

---

## 8. Dependencies & build wiring

- **Library:** `androidx.datastore:datastore-preferences` version **1.2.1** — version catalog alias
  `libs.datastore.preferences` (`gradle/libs.versions.toml`: `datastore-preferences = "1.2.1"`). Declared in
  `core/data/build.gradle.kts` commonMain as `implementation(libs.datastore.preferences)`.
- **Okio** — supplies `Path`/`toPath()` for `createWithPath` (transitively via datastore/ktor).
- **Koin** — `single`/`viewModel` DSL; `org.koin.mp.KoinPlatform.getKoin()` used in platform path/backup code.
- **Coil3** (`coil3.SingletonImageLoader`) — thumbnail disk-cache size/clear in the VM.
- **cmptoast** (`multiplatform.network.cmptoast`) — toasts in backup/restore.
- **com.eygraber.uri** — multiplatform `Uri`.
- **Modules used by VM:** `:domain` (`DataStoreManager`, repos, `DownloadHandler`, `LocalResource`,
  `GoogleAccountEntity`, `DownloadState`), `:common` (`Config`, `QUALITY`, `VIDEO_QUALITY`, `SELECTED_LANGUAGE`,
  `DB_NAME`, `EXOPLAYER_DB_NAME`, `DOWNLOAD_EXOPLAYER_FOLDER`, `SETTINGS_FILENAME`), `:media3` (Android `stopService`).
- **Depends on this subsystem:** essentially every feature — playback (media3/media-jvm read crossfade, volume, speed,
  pitch, normalize, skip-silent), networking (`getJVMProxy`, cookie/visitorData/dataSyncId), lyrics/AI/Spotify/Discord
  services, home/library/charts UI, update checker, auto-backup scheduler.
- No KSP, no buildkonfig, no special manifest entry for this subsystem (DataStore writes to internal app storage; SAF
  is used for backup file I/O on Android — uses `contentResolver` so no `WRITE_EXTERNAL_STORAGE` needed).

---

## 9. Gotchas & "do not forget"

1. **Booleans are strings.** Read with `== DataStoreManager.TRUE`; write with `if (x) TRUE else FALSE`. Don't switch
   to `booleanPreferencesKey` — it would orphan existing `.preferences_pb` data and break backups.
2. **Filename is always `settings.preferences_pb`**; Android nests it in `datastore/`, JVM/iOS do not. Backup/restore
   hard-codes these.
3. **`crossfadeDjMode` default is `TRUE`** (the only bool→str defaulting to TRUE besides `translucentBottomBar`,
   `shouldShowLogInRequiredAlert`, `autoCheckForUpdates`, `explicitContentEnabled`).
4. **`maxSongCacheSize` default `-1` = unlimited** (∞); maps via `LIMIT_CACHE_SIZE` in `:common`.
5. **`setPlaybackSpeed`/`setPitch` and `getJVMProxy` are synchronous** (`runBlocking`) — keep them non-suspend.
6. **`openAppTime` sentinel 31** marks the review-prompt flow complete (`doneOpenAppTime()`).
7. **Liquid Glass auto-off** on non-Android is enforced in the VM `init` collector, not the UI.
8. **SponsorBlock unselected-key bug** writes `category.toString()` — preserve unless told otherwise (Section 5.8).
9. **Restore restarts the app** on Android (process exit) and exits after 2s on Desktop — restore is destructive and
   non-reversible mid-flight.
10. **`translationLanguage`/`youtubeSubtitleLanguage` defaults are derived** from the first 2 chars of `language` at
    read time (computed inside the `.map`), not a static literal.
11. **`aiApiKey` key is `ai_gemini_api_key`** (historical name) even though it stores any provider's key.
12. All singletons are `createdAtStart = true` — the DataStore file is opened at app launch.

---

## 10. Reconstruction checklist (ordered)

1. **Common constants** (`:common`): add `SETTINGS_FILENAME = "settings"`, `SELECTED_LANGUAGE = "selected_language"`,
   `SUPPORTED_LANGUAGE` (26 `items`/`codes` pairs, first = `English`/`en-US`), `QUALITY`
   (`["Low - 66kps","Medium - 129kps","High - 256kps (YT Premium)"]`, itags `250,251,774`), `VIDEO_QUALITY`
   (`["1080p","720p","360p"]`, itags `137,136,134`), `LIMIT_CACHE_SIZE`, `SponsorBlockType` sealed class with 9
   data-objects + `toList()`/`fromValue()`.
2. **Domain interface** (`:domain`): create `DataStoreManager` with all `val Flow<…>` + `suspend fun set…` pairs from
   Sections 4–5, the nested `enum ProxyType`, and the `companion object Values` with the exact string literals.
3. **Add dependency**: `datastore-preferences = "1.2.1"` + alias in version catalog; `implementation(libs.datastore.preferences)`
   in `:data` commonMain.
4. **Factory** (`:data` commonMain root pkg): `createDataStore(producePath)` → `PreferenceDataStoreFactory.createWithPath`.
5. **Impl** (`:data` commonMain): `internal class DataStoreManagerImpl(settingsDataStore)` — implement every member with
   the read/write pattern; define the `companion object Settings` with all `Preferences.Key`s (correct key types per
   Section 5). Add `expect fun createDataStoreInstance(): DataStore<Preferences>`.
6. **Platform actuals**: android → `filesDir/datastore/settings.preferences_pb`; jvm → `~/.simpmusic/settings.preferences_pb`;
   ios → NSDocumentDirectory.
7. **DI** (`:data` `databaseModule`): `single { createDataStoreInstance() }` and
   `single<DataStoreManager> { DataStoreManagerImpl(get()) }`, both `createdAtStart = true`.
8. **ViewModel** (`:composeApp` commonMain): `SettingsViewModel(5 deps)`, the StateFlow mirroring pattern, `getData()`
   bulk loader, `init` (subtitle/liquid-glass), dialog models (`SettingAlertState`, `SettingBasicAlertState`,
   `SettingsStorageSectionFraction`), and the six `expect` functions.
9. **VM actuals**: android (storage fraction via `StorageStatsManager`, ZIP backup/restore incl. download folder,
   locale via `AppCompatDelegate`, app restart) and jvm (null fraction, file ZIP backup/restore, `Locale.setDefault`,
   `exitProcess`).
10. **DI** (`:composeApp` `viewModelModule`): `viewModel { SettingsViewModel(get(),get(),get(),get(),get()) }`.
11. **UI**: `SettingItem` composable; `SettingScreen` LazyColumn with the 11 sections (Section 7) and one shared
    alert dialog bound to `alertData`/`basicAlertData`.
12. **Verify** each row in Section 5 maps to the correct key/default/control; confirm boolean prefs read/write via
    `TRUE`/`FALSE`.
