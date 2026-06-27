# 07 — Service: YouTube Music Scraper (`:kotlinYtmusicScraper`)

> Reconstruction-grade documentation. Module path: `core/service/kotlinYtmusicScraper`.
> Gradle include name: `:kotlinYtmusicScraper`. Kotlin package root: `com.maxrave.kotlinytmusicscraper`.
> This is the **largest and most important service module** in SimpMusic: it is a FOSS,
> reverse-engineered client for YouTube Music's hidden **InnerTube** API plus a constellation of
> third-party helper services (SponsorBlock, ReturnYouTubeDislike, Piped, Tidal-like instances,
> SimpMusic chart, GitHub/F-Droid update checks). It also performs **streaming URL extraction** by
> delegating signature/n-param deciphering to NewPipe-derived extractors.

---

## 1. Purpose & Responsibility

This module is the **network/data-source layer for everything that comes out of YouTube Music**. It:

1. Builds and signs requests against the **InnerTube** API (`https://music.youtube.com/youtubei/v1/`)
   using fake "client contexts" that impersonate official YouTube apps (WEB_REMIX, ANDROID_MUSIC,
   IOS, TVHTML5, etc.).
2. Deserializes the deeply-nested JSON "renderer" responses into Kotlin DTOs.
3. **Parses** those renderer DTOs into clean domain-ish models (`SongItem`, `AlbumItem`, `ArtistItem`,
   `PlaylistItem`, `VideoItem`, page objects).
4. **Extracts playable stream URLs** — InnerTube returns ciphered/throttled URLs, so the real URLs are
   obtained via NewPipe-style JS player deciphering (PipePipe + Brave NewPipe forks) behind an
   `expect/actual` `Extractor`.
5. Integrates auxiliary services: SponsorBlock skip-segments, ReturnYouTubeDislike vote counts,
   Piped fallback streams, Tidal-like hi-fi stream lookup, PO-token (BotGuard) generation scaffolding,
   parallel file downloading, and FFmpeg-based post-processing (Android).

### Where it sits in the dependency rule

```
composeApp → domain → data → service/* → common
                              └── :kotlinYtmusicScraper lives here
```

`:kotlinYtmusicScraper` depends **downward** only on `:domain`, `:common`, and `:ktorExt` (see §11).
It is consumed by **`:data`** repository implementations. `composeApp`/`domain` never touch this module
directly; the `YouTube` facade is instantiated once inside `:data`'s Koin graph
(`core/data/src/.../di/DatabaseModule.kt`, `single { YouTube() }`) and used only through repository
interfaces. **The public entry point for the rest of the app is the `YouTube` class.**

---

## 2. Public API Surface — two layers

There are two classes that matter, in a strict facade pattern:

| Class | File | Role |
|-------|------|------|
| `Ytmusic` | `Ytmusic.kt` (commonMain) | **Low-level HTTP client.** One Ktor `HttpClient`, all raw request builders, header/auth signing, download engine. Methods return raw Ktor `HttpResponse`. |
| `YouTube` | `YouTube.kt` (commonMain) | **High-level facade.** Owns one private `Ytmusic` instance, calls `.body<…>()` to deserialize, runs the page/parser logic, returns `Result<DomainModel>`. This is what `:data` injects. |

`YouTube` exposes config as forwarding properties (`var cookie`, `var visitorData`, `var dataSyncId`,
`var pageId`, `var locale`, `var cookiePath`) that delegate to the underlying `Ytmusic`.

### 2.1 `Ytmusic` — low-level client (selected signatures)

All `suspend fun`s return `io.ktor.client.statement.HttpResponse` unless noted. Located in
`com.maxrave.kotlinytmusicscraper.Ytmusic`.

```kotlin
class Ytmusic {
    val normalJson: Json                 // ignoreUnknownKeys=true, explicitNulls=false, encodeDefaults=true
    var cookiePath: Path?
    var locale: YouTubeLocale            // gl=getCountry(), hl=getLanguage()
    var visitorData: String?
    var dataSyncId: String?
    var cookie: String?                  // setter rebuilds cookieMap + calls extractor.logIn(cookie)
    var pageId: String?                  // → X-Goog-Pageid header (multi-account)
    var proxy: ProxyConfig?              // setter closes + recreates httpClient

    // --- search / browse / next ---
    suspend fun search(client, query?, params?, continuation?)           // POST search
    suspend fun browse(client, browseId?, params?, continuation?, countryCode?, setLogin)  // POST browse
    suspend fun playlist(playlistId)                                     // POST browse, params="wAEB"
    suspend fun next(client, videoId?, playlistId?, playlistSetVideoId?, index?, params?, continuation?) // POST next
    suspend fun nextCustom(client, videoId)                             // POST next, RDAMVM<id> radio
    suspend fun nextCtoken(client, continuation)                       // POST browse, type=next
    suspend fun getSearchSuggestions(client, input)                    // POST music/get_search_suggestions
    suspend fun getQueue(client, videoIds?, playlistId?)               // POST music/get_queue

    // --- player / streaming ---
    suspend fun player(client, videoId, playlistId?, cpn?, signatureTimestamp?)  // POST player
    suspend fun noLogInPlayer(videoId, cookie, visitorData?, poToken)            // POST www.youtube.com player (IOS client)
    fun getNewPipePlayer(videoId): List<Pair<Int,String>>             // delegate to extractor → (itag,url)
    suspend fun pipedStreams(videoId, pipedInstance)                   // GET <instance>/streams/<id>
    suspend fun scrapeYouTube(videoId)                                 // GET watch?v=
    suspend fun ghostRequest(videoId, playlistId?)                     // GET watch page for visitorData/cookies

    // --- playback stats (watchtime) ---
    suspend fun initPlayback(url, cpn, customParams?, playlistId?)     // GET (ver=2,c=WEB_REMIX,cpn,...)
    suspend fun atr(url, cpn, customParams?, playlistId?)              // POST playback ATR

    // --- account / library mutations (require login) ---
    suspend fun accountMenu(customCookie?, client)                    // POST account/account_menu
    suspend fun getAccountSwitcherEndpoint(customCookie?)             // GET getAccountSwitcherEndpoint
    suspend fun createYouTubePlaylist(title, listVideoId?)            // POST playlist/create
    suspend fun editYouTubePlaylist(playlistId, title?)              // POST browse/edit_playlist
    suspend fun addItemYouTubePlaylist(playlistId, videoId)          // POST browse/edit_playlist
    suspend fun removeItemYouTubePlaylist(playlistId, videoId, setVideoId)
    suspend fun moveItemYouTubePlaylist(playlistId, setVideoId, movedSetVideoIdSuccessor?)
    suspend fun addToLiked(videoId) / removeFromLiked(videoId)        // POST like/like, like/removelike

    // --- PO token (BotGuard) scaffolding ---
    suspend fun createPoTokenChallenge()                              // POST jnn-pa.googleapis.com Waa/Create
    suspend fun generatePoToken(challenge)                            // POST Waa/GenerateIT

    // --- 3rd-party services ---
    suspend fun returnYouTubeDislike(videoId)                         // GET returnyoutubedislikeapi.com
    suspend fun getSkipSegments(videoId)                              // GET sponsor.ajay.app skipSegments
    suspend fun getSimpMusicChart()                                  // GET chart.simpmusic.org
    suspend fun getSuggestQuery(query)                               // GET suggestqueries.google.com
    suspend fun getYouTubeCaption(url)                               // GET caption XML
    suspend fun searchTidalId(url, query) / getTidalStream(url, tidalId) / getTidalUptime() / probeTidalInstance(url)
    suspend fun checkForGithubReleaseUpdate() / checkForFdroidUpdate()

    // --- download engine ---
    fun download(url, pathString, maxRetries=3, parallelDownloads=4): Flow<Triple<Boolean,Float,Int>>
    fun mergeAudioVideoDownload(filePath): DownloadProgress           // delegate to extractor (FFmpeg)
    fun saveAudioWithThumbnail(filePath, track): DownloadProgress     // delegate to extractor (FFmpeg)
    suspend fun is403Url(url) / test403Error(url)                    // HEAD/GET reachability probes

    companion object { const val TIDAL_UPTIME_URL = "..." }
}

expect fun getCountry(): String   // androidMain/jvmMain: Locale.getDefault().country ; iosMain: NSLocale
expect fun getLanguage(): String  // androidMain/jvmMain: Locale.getDefault().language ; iosMain: NSLocale
```

### 2.2 `YouTube` — high-level facade (selected signatures)

Located in `com.maxrave.kotlinytmusicscraper.YouTube`. Almost every method returns `Result<…>`
(via `runCatching`) and deserializes/parses internally.

```kotlin
class YouTube {
    var cookie: String?; var visitorData: String?; var dataSyncId: String?; var pageId: String?
    var locale: YouTubeLocale; var cookiePath: Path?
    fun setProxy(isHttp, host, port) / removeProxy()

    // search
    suspend fun search(query, filter: SearchFilter): Result<SearchResult>
    suspend fun searchContinuation(continuation): Result<SearchResult>
    suspend fun getYTMusicSearchSuggestions(query): Result<SearchSuggestions>

    // catalogue pages
    suspend fun album(browseId, withSongs=true): Result<AlbumPage>
    suspend fun artist(browseId): Result<ArtistPage>
    suspend fun playlist(playlistId): Result<PlaylistPage>
    suspend fun playlistContinuation(continuation)
    suspend fun getPlaylistFullTracks(playlistId): Result<List<SongItem>>
    suspend fun getYouTubePlaylistFullTracksWithSetVideoId(playlistId): Result<List<Pair<SongItem,String>>>
    suspend fun newRelease(): Result<ExplorePage>
    suspend fun moodAndGenres(): Result<List<MoodAndGenres>>
    suspend fun browse(...): Result<BrowseResult>
    suspend fun getLibraryPlaylists() / getMixedForYou()

    // playback
    suspend fun player(videoId, playlistId?=null, noLogIn=false): Result<Triple<String?, PlayerResponse, MediaType>>
    suspend fun newPipePlayer(videoId, tempRes: PlayerResponse): PlayerResponse?  // stream-URL stitching
    suspend fun next(...): Result<NextResult>
    suspend fun nextCustom(videoId)
    suspend fun getSongInfo(videoId): Result<SongInfo>
    suspend fun getFullMetadata(videoId): Result<YouTubeInitialPage>
    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?>
    suspend fun getYouTubeCaption(videoId, preferLang): Result<Pair<Transcript?, Transcript?>>

    // playback statistics
    suspend fun initPlayback(playbackUrl, atrUrl, watchtimeUrl, cpn, playlistId?): Result<Pair<Int,Float>>
    suspend fun updateWatchTime(...) / updateWatchTimeFull(...)

    // account & mutations
    suspend fun accountInfo(customCookie?=null): Result<AccountInfo?>
    suspend fun getAccountListWithPageId(customCookie): Result<List<AccountInfo>>
    suspend fun visitorData(): String?
    suspend fun getLikedInfo(videoId): Result<LikeStatus>
    suspend fun addToLiked(mediaId) / removeFromLiked(mediaId)
    suspend fun createPlaylist(title, listVideoId?) / editPlaylist(playlistId, title)
    suspend fun addPlaylistItem(playlistId, videoId) / removeItemYouTubePlaylist(...) / movePlaylistItem(...)

    // 3rd-party
    suspend fun getSkipSegments(videoId): Result<List<SkipSegments>>
    suspend fun getSimpMusicChart()
    suspend fun getTidalEndpoints(userOverride?=null): TidalEndpoints
    suspend fun getTidalStream(url, query, durationSeconds) / searchTidalMetadata(url, query, durationSeconds)
    suspend fun checkForGithubReleaseUpdate(): Result<GithubResponse>
    suspend fun checkForFdroidUpdate(): Result<FdroidResponse>
    suspend fun pipeStream(...)

    fun download(...): Flow<...>
    fun isManifestUrl(url): Boolean = url.contains(".m3u8") || url.contains(".mpd") || url.contains("manifest")

    @JvmInline value class SearchFilter(val value: String) { companion object { FILTER_SONG/VIDEO/ALBUM/ARTIST/... } }

    companion object {
        const val MAX_GET_QUEUE_SIZE = 1000
        const val DEFAULT_VISITOR_DATA = "CgtsZG1ySnZiQWtSbyiMjuGSBg%3D%3D"
        // TIDAL_FALLBACK_URLS, TIDAL_UPTIME_TTL_MS
    }
}
```

> **Heritage note (kept verbatim in source):** "This library is from z-huang/InnerTune and I just
> modified it to comply with SimpMusic." Many renderer DTO shapes mirror InnerTune.

---

## 3. The InnerTube call mechanism (the core "trick")

YouTube Music has no public API. The module impersonates official first-party clients. Everything
funnels through two private helpers in `Ytmusic`.

### 3.1 `createClient()` — the single Ktor client

```kotlin
HttpClient(getEngine()) {   // getEngine() comes from :ktorExt (OkHttp on Android/JVM, Darwin on iOS)
    expectSuccess = true
    install(HttpRedirect) { checkHttpMethod = false; allowHttpsDowngrade = true }
    install(Logging) { logger = Logger.DEFAULT; level = LogLevel.ALL }
    install(ContentNegotiation) {
        protobuf()                          // ktor-serialization-kotlinx-protobuf
        json(normalJson)                    // lenient JSON
        xml(format = XML { xmlDeclMode = Charset; autoPolymorphic = true }, contentType = Text.Xml)  // captions
    }
    install(ContentEncoding) { brotli(1.0F); gzip(0.9F); deflate(0.8F) }   // brotli from :ktorExt
    if (proxy != null) engine { proxy = this@Ytmusic.proxy }
    defaultRequest { url("https://music.youtube.com/youtubei/v1/") }      // base URL → endpoints are relative
}
```

A **second** `downloadClient` (lazy, no logging, redirect-following) is used only for file downloads.

### 3.2 `HttpRequestBuilder.ytClient(client, setLogin, isUsingReferer, customCookie)` — request decoration

This private extension stamps every InnerTube request with the impersonation headers:

| Header | Value |
|--------|-------|
| `Content-Type` | `application/json` |
| `X-Goog-Api-Format-Version` | `1` |
| `X-YouTube-Client-Name` | `client.xClientName ?: 1` |
| `X-YouTube-Client-Version` | `client.clientVersion` |
| `X-Goog-Authuser` | `0` |
| `X-Goog-Pageid` | `pageId` (only if set — multi-account) |
| `x-origin` | `https://music.youtube.com` |
| `Referer` | `client.referer` (only if `isUsingReferer` and client has one) |
| `User-Agent` | `client.userAgent` |
| query `prettyPrint` | `false` |

When `setLogin == true` and a cookie is present, it adds **`Cookie`** and computes the
**SAPISIDHASH authorization** (see §4).

### 3.3 Client contexts (`YouTubeClient`)

`models/YouTubeClient.kt` defines a `@Serializable data class YouTubeClient` plus a `companion object`
of preset clients. `toContext(locale, visitorData)` produces the `Context` object embedded in every
request body. Key presets (values are load-bearing — they must match real YouTube clients or requests
are rejected):

| Preset | clientName | clientVersion | xClientName | userAgent / notes |
|--------|-----------|---------------|-------------|-------------------|
| `WEB_REMIX` | `WEB_REMIX` | `1.20260304.03.00` | — | desktop UA, referer = `music.youtube.com`. **Default for most calls.** |
| `WEB` | `WEB` | `2.20250312.04.00` | — | used for `getSongInfo`/captions |
| `WEB_EMBEDDED` | `WEB_EMBEDDED_PLAYER` | `1.20250310.01.00` | — | embedded player |
| `ANDROID_MUSIC` | `ANDROID_MUSIC` | `7.27.52` | 21 | `com.google.android.apps.youtube.music/7.27.52 ...` |
| `ANDROID` | `ANDROID` | `17.13.3` | — | mobile player |
| `IOS` | `IOS` | `19.45.4` | 5 | deviceModel `iPhone16,2`, used by `noLogInPlayer` |
| `TVHTML5` | `TVHTML5` | `7.20250312.16.00` | — | Cobalt UA; `player()` injects `thirdParty.embedUrl` for this client |
| `TVHTML5_SIMPLY` | `TVHTML5_SIMPLY_EMBEDDED_PLAYER` | `2.0` | — | PlayStation UA |
| `MWEB` | `MWEB` | `2.20241202.07.00` | 2 | iPad UA |

`USER_AGENT_WEB` (`Chrome/140 ... Mac OS X`) is a public `const` reused by the NewPipe downloaders.
Each preset carries an `api_key` field (legacy InnerTube key); current code mostly relies on the
context object rather than the `key=` query param, but the keys are kept.

### 3.4 `Context` body shape

`models/Context.kt`:

```kotlin
@Serializable data class Context(val client: Client, val thirdParty: ThirdParty? = null) {
    @Serializable data class Client(
        clientName, clientVersion, deviceMake?, deviceModel?, userAgent,
        gl, hl, visitorData, osName?, osVersion?, timeZone?, utcOffsetMinutes?)
    @Serializable data class ThirdParty(val embedUrl: String)   // for TVHTML5 embed player
}
```

`gl`/`hl` come from `YouTubeLocale` (country/language). `visitorData` is the anti-bot session token.

---

## 4. Authentication / cookie / account handling

YouTube Music auth is **cookie + SAPISIDHASH**, the same scheme browsers use:

1. The login flow (elsewhere in the app) captures the Google cookie string and sets `YouTube.cookie`.
   Setting `cookie` on `Ytmusic` (a) parses it into `cookieMap` via `parseCookieString`, and
   (b) calls `extractor.logIn(cookie)` so the NewPipe extractors see the session.
2. For authenticated requests (`setLogin = true`), `ytClient` builds the **SAPISIDHASH**:

   ```kotlin
   val currentTime = epochSeconds / 1000
   val sapisid = cookieMap["SAPISID"] ?: cookieMap["__Secure-3PAPISID"]
   val hash = sha1("$currentTime $sapisid https://music.youtube.com")
   header("Authorization", "SAPISIDHASH ${currentTime}_$hash")
   ```

   `sha1` is in `utils/Utils.kt`. If neither `SAPISID` nor `__Secure-3PAPISID` is present, no auth
   header is added (anonymous request).
3. **Multi-account**: `pageId` → `X-Goog-Pageid`, `dataSyncId`, and `getAccountSwitcherEndpoint` /
   `getAccountListWithPageId(customCookie)` let the app enumerate and switch Google accounts on one cookie.
4. `accountMenu()` → `AccountMenuResponse` → `toListAccountInfo()` / `accountInfo()` returns the
   logged-in `AccountInfo` (name, avatar, etc.).
5. `getAuthorizationHeader()` exposes the same SAPISIDHASH for callers that build requests outside
   `ytClient` (e.g. streaming).

`utils/Utils.kt` also has `generateNetscapeCookies(...)` (for yt-dlp/extractor cookie files) and
`parseCookieString` (`"k=v; k2=v2"` → `Map`).

---

## 5. Endpoints used (InnerTube paths, relative to base URL)

| Method (`Ytmusic`) | HTTP path | Body type | Purpose |
|--------------------|-----------|-----------|---------|
| `search` | `search` | `SearchBody` | search + continuation |
| `browse` / `playlist` | `browse` | `BrowseBody` | albums, artists, playlists, explore, home, library, continuations |
| `next` / `nextCustom` | `next` | `NextBody` / `BrowseBody` | watch-next queue, radio (`RDAMVM<id>`), lyrics/related browse endpoints |
| `nextCtoken` | `browse?type=next` | `BrowseBody` | up-next continuation |
| `player` | `player` | `PlayerBody` | playability + (ciphered) streaming data |
| `noLogInPlayer` | `https://www.youtube.com/youtubei/v1/player` | `PlayerBody` (IOS ctx) | anonymous player w/ PO token |
| `getSearchSuggestions` | `music/get_search_suggestions` | `GetSearchSuggestionsBody` | autocomplete |
| `getQueue` | `music/get_queue` | `GetQueueBody` | hydrate up to `MAX_GET_QUEUE_SIZE=1000` videoIds |
| `accountMenu` | `account/account_menu` | `AccountMenuBody` | account info |
| `createYouTubePlaylist` | `playlist/create` | `CreatePlaylistBody` | create playlist |
| `editYouTubePlaylist` / add/remove/move | `browse/edit_playlist` | `EditPlaylistBody` | mutate playlist (`ACTION_*`) |
| `addToLiked` / `removeFromLiked` | `like/like`, `like/removelike` | `LikeBody` | like state |
| `initPlayback` / `atr` | absolute watchtime URLs | — | playback stats reporting |

**Off-InnerTube** absolute-URL calls: `returnyoutubedislikeapi.com/Votes`, `sponsor.ajay.app/api/skipSegments`,
`suggestqueries.google.com`, `music.youtube.com/sw.js_data`, `www.youtube.com/watch` (ghost/scrape),
`jnn-pa.googleapis.com` (PO token), `chart.simpmusic.org`, `api.github.com`, `f-droid.org`, Tidal-like instances.

### Request-body DTOs (`models/body/`)

All carry `context: Context`. Notable fields:

- **`SearchBody`**: `query?`, `params?` (the base64 `SearchFilter`).
- **`BrowseBody`**: `browseId?`, `params?`, `formData?`, `enablePersistentPlaylistPanel?`, `isAudioOnly?`,
  `tunerSettingValue?`, `playlistId?`, `continuation?`, `watchEndpointMusicSupportedConfigs?`.
- **`NextBody`**: `videoId?`, `playlistId?`, `playlistSetVideoId?`, `index?`, `params?`, `continuation?`.
- **`PlayerBody`**: `videoId`, `playlistId?`, `cpn?`, `contentCheckOk=true`, `racyCheckOk=true`,
  `playbackContext?` (holds `signatureTimestamp` and `html5Preference="HTML5_PREF_WANTS"`),
  `serviceIntegrityDimensions?` (a hard-coded default `poToken` string lives here).
- **`EditPlaylistBody.Action`**: `action` ∈ `ACTION_SET_PLAYLIST_NAME`, `ACTION_ADD_VIDEO`,
  `ACTION_REMOVE_VIDEO`, `ACTION_MOVE_VIDEO_BEFORE`; plus `addedVideoId`/`removedVideoId`/`setVideoId`/
  `movedSetVideoIdSuccessor`. `playlistId` always has its `VL` prefix removed before sending.
- **`CreatePlaylistBody`**: `title`, `description="Created by SimpMusic"`, `privacyStatus=PRIVATE`, `videoIds?`.
- **`FormData`**: `selectedValues: List<String> = ["ZZ"]` (country selector for charts/explore).
- **`AccountMenuBody`**: defaults `deviceTheme=DEVICE_THEME_SELECTED`, `userInterfaceTheme=USER_INTERFACE_THEME_DARK`.
- **`GetQueueBody`**, **`GetSearchSuggestionsBody`**, **`LikeBody`** (`target.videoId`), **`GetTranscriptBody`**,
  **`NotificationBody`**.

---

## 6. Streaming URL extraction (the hardest part)

InnerTube's `player` response returns formats whose `url` is either missing or a **`signatureCipher`**
(an obfuscated signature) plus an `n` throttling parameter — both must be deciphered by running
YouTube's base.js. SimpMusic does **not** reimplement the JS interpreter; it delegates to two
NewPipe-derived extractor libraries through an `expect/actual` abstraction.

### 6.1 The `Extractor` expect/actual abstraction

`extractor/Extractor.kt` (commonMain):

```kotlin
expect class Extractor() {
    fun init()
    fun logIn(cookie: String?)
    fun mergeAudioVideoDownload(filePath: String): DownloadProgress
    fun saveAudioWithThumbnail(filePath: String, track: SongItem): DownloadProgress
    fun newPipePlayer(videoId: String): List<Pair<Int, String>>   // → (itag, decipheredUrl)
}
```

| Platform | actual file | `newPipePlayer` | FFmpeg post-processing |
|----------|-------------|-----------------|------------------------|
| **Android** | `Extractor.android.kt` | PipePipe → Brave fallback (HEAD-checked) | Real FFmpeg via `com.arthenica.ffmpegkit` |
| **JVM/Desktop** | `Extractor.jvm.kt` | PipePipe → Brave fallback; also adds DASH/HLS manifest as itag 96 | No-op (returns failure/AUDIO_DONE) |
| **iOS** | `Extractor.ios.kt` | returns `emptyList()` (stubbed) | not supported |

### 6.2 The dual-extractor fallback algorithm (Android & JVM)

```
newPipePlayer(videoId):
  try PipePipe (dev.maxrave.pipepipe.extractor):
      streamInfo = StreamInfo.getInfo(YouTube, "https://music.youtube.com/watch?v=<id>")
      streams = audioStreams + videoStreams + videoOnlyStreams → map { itagItem.id to content }
      if !hasRequiredItags()      → log + fall through to Brave
      else if !headCheckRandomStream()  → log + fall through to Brave
      else return PipePipe result
  catch Throwable → log + fall through
  // Brave fallback (org.schabi.newpipe.extractor):
  StreamInfo.getInfo(YouTube, "https://www.youtube.com/watch?v=<id>") → same mapping
  (JVM also appends manifest URL as itag 96)
```

**Quality gates** (`BraveNewPipeUtils.kt`, identical on android/jvm):

```kotlin
private val REQUIRED_AUDIO_ITAGS = setOf(250, 251, 774, 141)
private val REQUIRED_VIDEO_ITAGS = setOf(137, 136, 134)
fun List<Pair<Int,String>>.hasRequiredItags(): Boolean =
    REQUIRED_AUDIO_ITAGS.any{it in itags} && REQUIRED_VIDEO_ITAGS.any{it in itags}
fun List<Pair<Int,String>>.headCheckRandomStream(): Boolean   // HEAD one required-itag URL, expect 2xx
```

So PipePipe is only trusted if it yields at least one audio **and** one video itag from the required
sets **and** a random required URL responds 2xx to a HEAD; otherwise Brave (a different base.js
implementation) is tried. This redundancy survives YouTube cipher rotations.

### 6.3 Stitching extractor URLs back into the InnerTube response (`YouTube.newPipePlayer`)

The clever part: SimpMusic keeps InnerTube's rich `PlayerResponse` (metadata, loudness, playability)
but **swaps the URLs** with the deciphered ones:

```
newPipePlayer(videoId, tempRes):
  if tempRes.playabilityStatus.status != "OK" → return null
  streamsList = ytMusic.getNewPipePlayer(videoId)         // (itag, url) pairs
  if empty → return null
  decoded = tempRes.copy(streamingData = streamingData.copy(
      formats        = formats.map { it.copy(url = streamsList.find{itag==it.itag}?.second) },
      adaptiveFormats= adaptiveFormats.map { it.copy(url = streamsList.find{itag}?.second) },
      hlsManifestUrl = streamsList.firstOrNull{itag==96}?.second))
  // also append synthetic manifest Format entries (itag 96 = HLS 1920x1080, others 1080x720)
  randomUrl = (all adaptive+progressive urls).randomOrNull() ?: return null
  if !is403Url(randomUrl) → return decoded  else → null   // final 403 sanity check
```

`itag 96` is the convention used for the HLS/DASH manifest URL. `isManifestUrl()` detects
`.m3u8`/`.mpd`/`manifest`.

### 6.4 `YouTube.player()` — the full playback entry point

Returns `Result<Triple<cpn?, PlayerResponse, MediaType>>`.

1. Generate a random 16-char **`cpn`** (Client Playback Nonce) from the URL-safe alphabet.
2. Compute **`signatureTimestamp`** = days since epoch (UTC). (YouTube ties cipher era to this.)
3. Call `ytMusic.player(WEB_REMIX, videoId, playlistId, cpn, signatureTimestamp)`.
4. Post-process `playbackTracking` URLs: pull the `fexp` query param off `serverAbrStreamingUrl`
   and append it to `atrUrl`/`videostatsPlaybackUrl`/`videostatsWatchtimeUrl` (so playback stats match).
5. Call `newPipePlayer(videoId, tempRes)` to decipher + stitch URLs; throw `"No URL found"` if null.
6. Decide **`MediaType`**: if the first thumbnail is square (`height == width`) → `MediaType.Song`,
   else `MediaType.Video`.

`PipedResponse` + `FormatExt.toListFormat()` provide a **Piped fallback** path (convert Piped audio
streams to `PlayerResponse.StreamingData.Format`). `listPipedInstances` holds ~8 public Piped mirrors.

### 6.5 `PlayerResponse` DTO (`models/response/PlayerResponse.kt`)

```kotlin
data class PlayerResponse(
    responseContext, playabilityStatus(status, reason?), playerConfig?(audioConfig.loudnessDb…),
    streamingData?(hlsManifestUrl?, formats?, adaptiveFormats, expiresInSeconds, serverAbrStreamingUrl?),
    videoDetails?(videoId,title,author,channelId,authorAvatar,lengthSeconds,musicVideoType,viewCount,thumbnail,description),
    playbackTracking?(videostatsPlaybackUrl, videostatsWatchtimeUrl, atrUrl),  // each = { baseUrl }
    captions?)
// Format: itag,url?,mimeType,bitrate,width?,height?,contentLength?,quality,fps?,qualityLabel?,
//         averageBitrate?,audioQuality?,approxDurationMs?,audioSampleRate?,audioChannels?,
//         loudnessDb?,lastModified?,signatureCipher?   ; val isAudio get() = width == null
```

### 6.6 NewPipe signature deciphering helper (Android, `NewPipeUtils.kt`)

A `NewPipeDownloaderImpl : Downloader` wraps OkHttp for the PipePipe library (handles 429→ReCaptcha,
async calls, header merging, forces `USER_AGENT_WEB`). `NewPipeUtils.getStreamUrl(format, videoId)`
shows the manual cipher path used as backup:

```kotlin
url = format.url ?: signatureCipher.let { cipher ->
    val p = parseQueryString(cipher); s = p["s"]; sp = p["sp"]; base = URLBuilder(p["url"])
    base.parameters[sp] = YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, s)
    base.toString()
}
YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, url)  // n-param
```

`getSignatureTimestamp(videoId)` is also available via `YoutubeJavaScriptPlayerManager`.

---

## 7. PO token / BotGuard scaffolding

YouTube increasingly requires a **Proof-of-Origin (PO) token** generated by BotGuard JS. The module
contains the plumbing (not always active):

- `Ytmusic.createPoTokenChallenge()` → `POST jnn-pa.googleapis.com/$rpc/...Waa/Create` with
  `["O43z0dpjhgX20SCx4KAo"]` (the `poTokenChallengeRequestKey`) and a fixed `poHeader()` set
  (`x-goog-api-key: AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw`, `content-type: application/json+protobuf`,
  Edge UA, etc.).
- `Ytmusic.generatePoToken(challenge)` → `...Waa/GenerateIT` with `[key, challenge]`.
- `commonMain/assets/po_token.html` ships the **BotGuard VM bootstrap JS** (`loadBotGuard`,
  `snapshot`, vmFunctions) — intended to run the BotGuard program in a WebView/JS engine to mint a token.
- `YouTube.poTokenJsonDeserializer` (array-polymorphism JSON) + `String.getPoToken()` parse the
  bracketed protobuf-JSON token out of the response.
- `PlayerBody.ServiceIntegrityDimensions.poToken` carries a hard-coded fallback token; `noLogInPlayer`
  takes a real `poToken` argument.

`ghostRequest(videoId, playlistId?)` + `getVisitorData(videoId, playlistId?)` scrape the watch page
(`var ytInitialPlayerResponse` / `var ytInitialData`) using **ksoup** to harvest a fresh `visitorData`,
session cookies, and `playbackTracking` when the InnerTube path needs them.

---

## 8. Page / Parser pattern (JSON → models)

InnerTube responses are deeply-nested "renderer" trees. The module separates **DTOs** (`models/`,
1:1 with JSON, `@Serializable`) from **parsing logic** (`pages/` + `parser/`) that flattens renderers
into clean models. The facade then navigates `response.contents?.…?.…` chains and calls a page/parser.

### 8.1 Renderer DTOs (`models/`)

Mirror the JSON exactly. Examples:
`MusicResponsiveListItemRenderer`, `MusicTwoRowItemRenderer`, `MusicCarouselShelfRenderer`,
`MusicShelfRenderer`, `MusicPlaylistShelfRenderer`, `MusicCardShelfRenderer`, `SectionListRenderer`,
`GridRenderer`, `PlaylistPanelRenderer`/`PlaylistPanelVideoRenderer`, `MusicQueueRenderer`, `Tabs`,
`NavigationEndpoint`, `Menu`, `Badges`, `Thumbnails`/`ThumbnailRenderer`, `Runs`/`Run`,
`Continuation`, `ResponseContext`, `Button`, `Icon`, `SubscribeButtonRenderer`.

`Continuation` (`models/Continuation.kt`) uses `@JsonNames("nextContinuationData","nextRadioContinuationData")`
to tolerate YouTube's naming variants. `List<Continuation>.getContinuation()` (in `MusicShelfRenderer.kt`)
pulls `firstOrNull()?.nextContinuationData?.continuation`.

`Endpoint.kt` is a sealed hierarchy: `WatchEndpoint` (videoId/playlistId/params + `MUSIC_VIDEO_TYPE_*`
configs), `BrowseEndpoint` (browseId + `MUSIC_PAGE_TYPE_*` configs, with `isArtistEndpoint`/`isAlbumEndpoint`
helpers), `SearchEndpoint`, `QueueAddEndpoint`, `ShareEntityEndpoint`, `PlaylistEditEndpoint`.

### 8.2 Clean output models (`models/YTItem.kt`)

`sealed class YTItem { id, title, thumbnail, explicit, shareLink, type }` with subclasses:
`SongItem` (artists, album?, duration, badges, `likeStatus`, `setVideoId`, `endpoint`),
`VideoItem`, `AlbumItem` (browseId+playlistId), `PlaylistItem` (play/shuffle/radio endpoints),
`ArtistItem`. `shareLink` points at `https://simpmusic.org/app/...`. `enum YTItemType { SONG, VIDEO,
ALBUM, PLAYLIST, ARTIST }`.

### 8.3 Page objects (`pages/`)

Each page is an `object` (or data class + object) with `fromX(...)`/`toYTItem(...)` factory functions:
`SearchPage`, `SearchSummaryPage`, `SearchSuggestionPage`, `AlbumPage`, `ArtistPage`,
`ArtistItemsPage`/`ArtistItemsContinuationPage`, `PlaylistPage`/`PlaylistContinuationPage`,
`NextPage` (+ `NextResult`), `RelatedPage`, `ExplorePage`, `NewReleaseAlbumPage`, `MoodAndGenres`,
`BrowseResult`. Example — `SearchPage.toYTItem(renderer)` branches on
`renderer.isSong/isArtist/isAlbum/isPlaylist` and builds the matching `YTItem`, mining `flexColumns`,
`secondaryLine` (split on the `" • "` separator), `menu` items (icon `MUSIC_SHUFFLE`/`MIX`), `badges`
(`MUSIC_EXPLICIT_BADGE`), and `overlay…playNavigationEndpoint.watchPlaylistEndpoint`.

### 8.4 Parser extensions (`parser/`)

`parser/PlaylistParser.kt`: `BrowseResponse.fromPlaylistToTrack()`,
`.fromPlaylistToTrackWithSetVideoId()` (returns `Pair<SongItem, setVideoId>`),
`.fromPlaylistContinuationToTracks()`, plus continuation-token helpers
(`getPlaylistContinuation`, `getContinuePlaylistContinuation`, `getReloadParams`, `hasReloadParams`,
`getSuggestionSongItems`). These walk **both** layouts: `singleColumnBrowseResultsRenderer` (older) and
`twoColumnBrowseResultsRenderer.secondaryContents` (newer) — YouTube serves either.
`parser/YtItemParser.kt`: `List<Badges>.toSongBadges()`, `String?.toDurationSeconds()`.

### 8.5 Helper extensions

`models/Runs.kt`: `List<Run>.splitBySeparator()` (splits on `" • "`), `List<Run>.oddElements()`
(every even index — artists are interleaved with separators). `extension/StringExt.kt`: `sha256`,
`verifyYouTubePlaylistId` (ensures `VL` prefix), `stripMarkdown`. `extension/MapExt.kt`: reflective
`asMap()`. `extension/FormatExt.kt`: Piped→Format conversion. `utils/Utils.kt`: `sha1`, `parseTime`
(`"m:ss"`→seconds), `parseCookieString`, `generateNetscapeCookies`, `decodeTidalManifest`, `decodeBase64`.

---

## 9. SponsorBlock + ReturnYouTubeDislike + other 3rd-party integrations

### SponsorBlock
`Ytmusic.getSkipSegments(videoId)` → `GET https://sponsor.ajay.app/api/skipSegments/` with
`category` repeated for: `sponsor, selfpromo, interaction, intro, outro, preview, music_offtopic,
poi_highlight, filler` and `service=YouTube`. Deserialized to `List<SkipSegments>` —
`SkipSegments(actionType, category, description, locked, segment: List<Double>, UUID, videoDuration, votes)`.
`segment` is `[startSeconds, endSeconds]`. Used by the player to auto-skip non-music segments.

### ReturnYouTubeDislike
`Ytmusic.returnYouTubeDislike(videoId)` → `GET https://returnyoutubedislikeapi.com/Votes?videoId=` →
`ReturnYouTubeDislikeResponse(id, dateCreated, likes, dislikes, rating, viewCount, deleted)`. Folded into
`getSongInfo()` to supply like/dislike/viewCount.

### Tidal-like hi-fi streams
`getTidalEndpoints(userOverride?)` resolves a working instance: a user override wins; otherwise
`resolveTidalFallbackUrl` probes `TIDAL_FALLBACK_URLS` (`hifi.geeked.wtf`, `*.monochrome.tf`, …)
sequentially behind a `Mutex`, caching the first reachable one for `TIDAL_UPTIME_TTL_MS` (5 min).
`getTidalStream(url, query, durationSeconds)` searches by query, matches the item whose duration is
within ±1s, then fetches a `HIGH`-quality stream → `TidalStreamResult(stream, bpm, musicKey, keyScale)`.
`probeTidalInstance` is a 2 s-timeout `/search?s=probe` liveness check.

### Other
SimpMusic chart (`chart.simpmusic.org/api/playlists`), GitHub/F-Droid update checks, Google
suggest-queries autocomplete, `sw.js_data` (service-worker config scrape for visitorData).

---

## 10. File download engine (`Ytmusic.download`)

`download(url, pathString, maxRetries=3, parallelDownloads=4): Flow<Triple<Boolean, Float, Int>>`
(emits `Triple<isDone, progress, speedKbps>`) using **okio** `FileSystem.SYSTEM`:

1. HEAD with `Range: bytes=0-0` to detect Range support; HEAD for `Content-Length`.
2. If Range supported **and** `fileSize > CHUNK_SIZE*2` (2 MB) → **parallel download**: split into
   `parallelDownloads` chunks, each a `Range` request expecting **HTTP 206**, written to
   `temp_chunks_<name>/chunk_N.tmp`, with exponential-backoff retries (`500ms·2^(n-1)`, capped 10 s),
   then concatenated into the final file and temp dir cleaned up.
3. Else → **single-threaded** download with a separate progress-emitter coroutine (200 ms tick,
   emits when progress changes ≥1%), same backoff retry.

`DOWNLOAD_USER_AGENT` is a Chrome 131 Windows UA. Post-download, Android delegates to FFmpeg:
`mergeAudioVideoDownload` (mux `.mp4`+`.webm` → `-SimpMusic.mp4`) and `saveAudioWithThumbnail`
(transcode `.webm`→`.mp3`, then inject ID3 cover + title/artist/album metadata via `ffmpegkit`).
`DownloadProgress` is the result enum/holder (`VIDEO_DONE`, `AUDIO_DONE`, `failed(reason)`).

---

## 11. Dependencies & build wiring

`build.gradle.kts` — KMP library targeting **android (compileSdk 37, minSdk 26)**, **jvm**,
**iosArm64**, **iosSimulatorArm64** (framework `kotlinytmusicscraperKit`). Plugins:
`kotlin.multiplatform`, `android.kotlin.multiplatform.library`, `android.lint`, `kotlin.serialization`.
Compiler arg `-Xexpect-actual-classes`.

**commonMain deps** (version-catalog aliases): `projects.domain`, `projects.common`, `projects.ktorExt`;
`okio`, `kotlinx-datetime`, `kotlinx-serialization-json`, `kotlin-reflect`;
`ktor-client-encoding`, `ktor-client-content-negotiation`, `ktor-client-logging`,
`ktor-serialization-kotlinx-json`, `ktor-serialization-kotlinx-xml`, `ktor-serialization-kotlinx-protobuf`;
`ksoup-html`, `ksoup-entities` (HTML scraping); `koin-bom` platform.

**androidMain / jvmMain deps**: `pipepipe-extractor` (`com.github.maxrave-dev:PipePipeExtractor`),
`brave-extractor` (`com.github.maxrave-dev:BravePipeExtractor`), `okhttp3-okhttp`; android adds
`ffmpeg-kit-audio` (`io.github.maxrave-dev:ffmpeg-kit-audio`), `gson`, `koin-android`.
**iosMain**: no extra deps (extractor stubbed).

**Critical build hack** (do not remove):
```kotlin
configurations.all { exclude(group = "com.google.protobuf", module = "protobuf-java") }
```
PipePipe pulls full `protobuf-java`; Brave pulls `protobuf-javalite`. Both occupy `com.google.protobuf.*`
→ DEX duplicate-class failure. The full variant is excluded globally so javalite wins.
`CompileArtProfileTask` is disabled.

`getEngine()` / `brotli` come from **`:ktorExt`** (platform HTTP engine + brotli encoder).
`Logger` comes from `:common` (`com.maxrave.logger.Logger`). `now()` extension from `:domain`.

**Consumed by `:data`**: `SearchRepositoryImpl`, `StreamRepositoryImpl`, `AlbumRepositoryImpl`,
`ArtistRepositoryImpl`, `SongRepositoryImpl`, `PlaylistRepositoryImpl`, `PodcastRepositoryImpl`,
`AccountRepositoryImpl`, `CommonRepositoryImpl`, `LyricsCanvasRepositoryImpl` — all in
`core/data/src/commonMain/.../repository/`. `YouTube` is a Koin `single` created in
`core/data/src/.../di/DatabaseModule.kt`.

---

## 12. Platform variations summary

| Concern | commonMain | androidMain | jvmMain | iosMain |
|---------|-----------|-------------|---------|---------|
| `getCountry()`/`getLanguage()` | `expect` | `Locale.getDefault()` | `Locale.getDefault()` | `NSLocale.currentLocale` (note: country/language appear swapped in source) |
| `Extractor` | `expect class` | PipePipe+Brave, FFmpeg post-proc | PipePipe+Brave + manifest(itag 96), no FFmpeg | full stub (empty list / unsupported) |
| HTTP engine | via `:ktorExt getEngine()` | OkHttp | OkHttp | Darwin |
| Downloaders | — | `NewPipeDownloaderImpl`, `BraveNewPipeDownloaderImpl` (OkHttp) | same (jvm copies) | — |

---

## 13. Gotchas / do-not-forget

- **InnerTube version strings are perishable.** `clientVersion`/`api_key` in `YouTubeClient` must track
  real apps; stale values get requests rejected. WEB_REMIX is the default for almost everything.
- **`signatureTimestamp` = days-since-epoch (UTC).** Not a wall-clock timestamp; mismatch breaks ciphers.
- **`cpn` must be a fresh random 16-char nonce per playback** for watchtime stats to work.
- **Playlist IDs**: edit/move calls `removePrefix("VL")`; UI/parsing often re-add `VL` via
  `verifyYouTubePlaylistId()`. `playlist()` always sends `params="wAEB"`.
- **itag 96 is the manifest sentinel** for HLS/DASH URLs in the extractor pipeline.
- **`hasRequiredItags()` + `headCheckRandomStream()`** are the trust gate before accepting PipePipe;
  without them, dead/ciphered URLs leak to the player.
- **protobuf exclusion is mandatory** (see §11) or the Android build fails with duplicate classes.
- **`expectSuccess = true`** on the Ktor client → non-2xx throws; every facade method wraps in
  `runCatching`, so callers must handle `Result.failure`.
- **Two clients**: the logging-heavy main client and a logging-free `downloadClient` (logging during
  large downloads tanks performance — comment in source).
- **iOS playback is non-functional** (extractor stub) — iOS is a build target, not a shipping player.
- **SAPISIDHASH** silently produces no auth header if `SAPISID`/`__Secure-3PAPISID` cookies are absent;
  authenticated endpoints then return anonymous data, not an error.
- **Responses serve two layouts** (`singleColumnBrowseResultsRenderer` vs `twoColumnBrowseResultsRenderer`);
  parsers must try both or playlists silently return empty.
- **JSON config**: `ignoreUnknownKeys = true`, `explicitNulls = false` — YouTube adds fields constantly;
  DTOs only model what's used.
- **XML content negotiation** exists solely for caption/transcript endpoints.

---

## 14. Reconstruction checklist (ordered)

1. **Create the KMP module** `core/service/kotlinYtmusicScraper` with targets android/jvm/iosArm64/
   iosSimulatorArm64; plugins `kotlin.multiplatform`, `android.kotlin.multiplatform.library`,
   `android.lint`, `kotlin.serialization`; compiler arg `-Xexpect-actual-classes`; android
   namespace `com.maxrave.kotlinytmusicscraper`, compileSdk 37, minSdk 26.
2. **Wire deps** (§11) including `projects.domain/common/ktorExt`, ktor (json+xml+protobuf+encoding+
   logging+content-negotiation), okio, kotlinx-datetime/serialization, ksoup; android/jvm add
   pipepipe-extractor, brave-extractor, okhttp; android adds ffmpeg-kit-audio + gson. Add the global
   `exclude protobuf-java` and disable `CompileArtProfileTask`.
3. **Define `YouTubeLocale`, `YouTubeClient` + presets, `Context`** (the impersonation core). Get the
   client versions/keys right.
4. **Implement `Ytmusic`**: the dual Ktor clients, `ytClient()` header decoration, SAPISIDHASH auth in
   `getAuthorizationHeader()`, cookie setter (→ `cookieMap`, `extractor.logIn`), proxy setter.
5. **Add request-body DTOs** (`models/body/*`) and the InnerTube request methods in `Ytmusic`
   (search/browse/next/player/getQueue/suggestions/account/playlist-edit/like/initPlayback/atr).
6. **Add response DTOs** (`models/`, `models/response/*`, `models/youtube/*`): renderer tree
   (`MusicResponsiveListItemRenderer`, shelves, `SectionListRenderer`, `Tabs`, `Continuation`,
   `NavigationEndpoint`, `Endpoint`, `Runs`, `Thumbnails`, `Badges`, `Menu`), plus `PlayerResponse`,
   `BrowseResponse`, `SearchResponse`, `NextResponse`, `AccountMenuResponse`, etc. Use lenient JSON.
7. **Add clean models** (`YTItem` hierarchy, `SongInfo`, `SearchSuggestions`, `MediaType`,
   `DownloadProgress`) and helper extensions (`splitBySeparator`, `oddElements`, `getContinuation`,
   `parseTime`, `sha1`, `parseCookieString`).
8. **Implement the `Extractor` expect/actual**: common `expect class`; android/jvm PipePipe→Brave
   fallback with `hasRequiredItags()`/`headCheckRandomStream()` gates and the OkHttp `Downloader`
   subclasses; android FFmpeg merge/transcode; iOS stub.
9. **Implement `pages/` + `parser/`**: page factory objects and `BrowseResponse` parser extensions
   handling both single/two-column layouts.
10. **Implement the `YouTube` facade**: forwarding config properties, `SearchFilter` value class,
    all `Result`-returning methods, and especially the playback pipeline — `player()` (cpn,
    signatureTimestamp=days-since-epoch, fexp propagation) → `newPipePlayer()` URL stitching
    (itag swap, itag-96 manifests, random-URL 403 check) → `MediaType` decision.
11. **Add 3rd-party integrations**: SponsorBlock categories, ReturnYouTubeDislike, Tidal fallback
    (mutex + probe + TTL cache), SimpMusic chart, GitHub/F-Droid updates, Piped fallback.
12. **Add the download engine** (okio parallel/single with backoff, Range/206 handling) and PO-token
    scaffolding (`createPoTokenChallenge`/`generatePoToken`, `assets/po_token.html`, ghost-request
    visitorData scraping with ksoup).
13. **Expose `YouTube` to `:data`** as a Koin `single`; consume only through repository impls.
14. **Add `expect/actual getCountry()/getLanguage()`** per platform.
