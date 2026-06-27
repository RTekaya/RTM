# 08 — Service: Spotify (Canvas, Lyrics, Auth, Import)

> Reconstruction-grade documentation for the Spotify subsystem of SimpMusic.
> A different engineer should be able to rebuild this subsystem from this document alone.

---

## 1. Purpose & responsibility

The Spotify subsystem provides four loosely-coupled features, all built on Spotify's **undocumented web-player / mobile-web-player private APIs** (no official Developer App, no OAuth client secret — it authenticates by re-using a logged-in browser session's `sp_dc` cookie):

1. **Auth** — turn an `sp_dc` cookie into the two tokens every other call needs:
   - a **personal (web-player) access token** (Bearer), derived with a **TOTP** scheme that mirrors `open.spotify.com`'s own client; and
   - a **client token** (`Client-Token` header), obtained from `clienttoken.spotify.com`.
2. **Canvas** — fetch the looping "Canvas" video/image art for a track (protobuf API).
3. **Lyrics** — fetch Spotify's time-synced "color-lyrics" for a track (requires login).
4. **Playlist Import** — import a Spotify playlist into a local SimpMusic playlist by matching each Spotify track against YouTube Music. Two paths: an **authenticated** path (Web API, also lists the user's own playlists) and a **public/embed** path (no auth).

### Where it lives in the architecture

```
composeApp (UI: SpotifyLoginScreen, SpotifyImportScreen, SpotifyImportBottomSheet, ViewModels)
    │  (talks only to domain interfaces)
    ▼
domain  (SpotifyImportRepository interface, SpotifyImportProgress, SpotifyPlaylistSummary, SpotifyImportError;
         LyricsCanvasRepository interface; DataStoreManager token/cookie keys)
    ▼
data    (SpotifyImportRepositoryImpl, LyricsCanvasRepositoryImpl, Mapping.kt; provides Spotify() singleton via Koin)
    ▼
service/spotify  (Spotify, SpotifyClient, SpotifyAuth, SpotifyTotp + DTOs)  ──► service/ktorExt (engine, brotli)
    ▼
common  (Config.SPOTIFY_LOG_IN_URL)
```

The strict dependency rule holds: `composeApp` never imports `:spotify` or `:data` directly — it depends on `com.maxrave.domain.repository.SpotifyImportRepository` (and `LyricsCanvasRepository`), which `:data` implements. The `:data` layer is the **only** module that imports the `:spotify` service. The `:spotify` module knows nothing about domain entities, Room, or DataStore — it returns raw DTOs.

### Module identity

- Gradle module: `:spotify` → `core/service/spotify`
- Kotlin package root: `com.maxrave.spotify`
- Android namespace: `com.maxrave.spotify`, `compileSdk = 37`, `minSdk = 26`
- KMP targets: `android`, `jvm`, `iosArm64`, `iosSimulatorArm64` (XCFramework base name `spotifyKit`). **No `iosX64` target.**

---

## 2. Build wiring (`core/service/spotify/build.gradle.kts`)

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.kotlin.serialization)   // required: protobuf + json @Serializable DTOs
}

kotlin {
    android { namespace = "com.maxrave.spotify"; compileSdk = 37; minSdk = 26 }
    val xcfName = "spotifyKit"
    iosArm64 { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm { }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlin.stdlib)
            implementation(projects.ktorExt)                         // getEngine(), brotli()
            implementation(libs.ktor.client.encoding)                // ContentEncoding plugin
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.protobuf) // Canvas protobuf
            implementation(libs.ktor.client.logging)
            implementation(libs.kotlin.reflect)
            implementation(libs.kotlin.test)
            implementation(libs.common)                              // :common
            implementation(libs.logging)
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
        androidMain.dependencies { implementation(libs.kotlin.onetimepassword) } // TOTP
        iosMain.dependencies { /* none */ }
        jvmMain.dependencies { implementation(libs.kotlin.onetimepassword) }      // TOTP
    }
}

tasks.withType<CompileArtProfileTask> { enabled = false }
```

Relevant version-catalog aliases (`gradle/libs.versions.toml`):

| Alias | Coordinate | Version |
|---|---|---|
| `kotlin-onetimepassword` | `dev.turingcomplete:kotlin-onetimepassword` | `3.0.0` |
| `ktor-serialization-kotlinx-protobuf` | `io.ktor:ktor-serialization-kotlinx-protobuf` | (ktor version) |
| `brotli-dec` | `org.brotli:dec` | `0.1.2` (used by `:ktorExt` for brotli decoding) |

> **Gotcha:** `kotlin-onetimepassword` is only on `androidMain` + `jvmMain`. iOS has a stub `generateTotp` that throws `TODO()`. iOS therefore cannot produce the personal token (Canvas/Lyrics/authenticated import are unavailable on iOS). The public (embed) import path does NOT use TOTP and works everywhere.

---

## 3. Public API surface — `:spotify` module

### 3.1 `class Spotify` (`commonMain/.../Spotify.kt`)

This is the **public facade**. It owns a private `SpotifyClient` and a private `SpotifyAuth`. Most methods return `kotlin.Result<T>` via `runCatching`. Note: `Spotify()` takes **no constructor args** — it is registered as a Koin singleton in `:data`.

```kotlin
class Spotify {
    private val spotifyClient = SpotifyClient()
    private val spotifyAuth = SpotifyAuth(spotifyClient)

    fun removeProxy()
    fun setProxy(isHttp: Boolean, host: String, port: Int)   // http or socks; prepends http:// if missing

    // ── Auth ─────────────────────────────────────────────
    suspend fun getPersonalToken(spdc: String): Result<PersonalTokenResponse>
        // legacy: GET open.spotify.com/get_access_token (often fails now → use TOTP variant)
    suspend fun getPersonalTokenWithTotp(spdc: String): Result<PersonalTokenResponse>
        // delegates to spotifyAuth.refreshToken(spdc) — the reliable path
    suspend fun getClientToken(): Result<ClientTokenResponse>

    // ── Search (for matching track → lyrics/canvas) ──────
    suspend fun searchSpotifyTrack(query: String, authToken: String, clientToken: String): Result<SpotifySearchResponse>

    // ── Lyrics & Canvas ──────────────────────────────────
    suspend fun getSpotifyLyrics(trackId: String, token: String, clientToken: String): Result<SpotifyLyricsResponse>
    suspend fun getSpotifyCanvas(trackId: String, token: String, clientToken: String): Result<CanvasResponse>

    // ── Web API playlists (authenticated import) ─────────
    suspend fun getMyPlaylists(authToken: String, clientToken: String, offset: Int, limit: Int = 50): Result<SpotifyUserPlaylistsResponse>
    suspend fun getPlaylist(playlistId: String, authToken: String, clientToken: String): Result<SpotifyPlaylistResponse>
    suspend fun getPlaylistTracks(playlistId: String, authToken: String, clientToken: String, offset: Int, limit: Int = 100): Result<SpotifyTracksPage>

    // ── Public embed (no auth) ───────────────────────────
    suspend fun getPublicPlaylist(playlistId: String): Result<SpotifyEmbedResponse.Entity>
}
```

`getMyPlaylists`/`getPlaylist`/`getPlaylistTracks` call `HttpResponse.requireSuccess()` first, which throws `SpotifyApiException` on non-2xx so the caller can map HTTP 401/403/404/429 to meaningful errors rather than deserializing an error payload into an empty object.

```kotlin
class SpotifyApiException(
    val statusCode: Int,
    val retryAfterSeconds: Int? = null,   // from Retry-After header
    val bodySnippet: String? = null,      // first 180 chars of body
) : Exception(/* "Spotify API error 429 (retry after 30s): ..." */)
```

`getPublicPlaylist` is special: it fetches the embed HTML, extracts the `__NEXT_DATA__` `<script>` JSON with a regex, parses it with a lenient `Json` (`ignoreUnknownKeys`, `isLenient`, `explicitNulls=false`), and returns the playlist `Entity`. Helper regex:

```kotlin
Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
```

### 3.2 `class SpotifyClient` (`commonMain/.../SpotifyClient.kt`)

The raw HTTP layer. Builds two Ktor `HttpClient`s lazily:
- `spotifyClient` — full negotiation (text/plain + protobuf + json). Used for everything except client-token.
- `jsonClient` (`onlyJson = true`) — JSON only. Used for `getSpotifyClientToken()`.

Client config (both):

```kotlin
HttpClient(getEngine()) {                       // OkHttp (Android/JVM), Darwin (iOS)
    followRedirects = true
    expectSuccess = false
    install(HttpCache)
    install(Logging) { logger = Logger.DEFAULT; level = LogLevel.ALL }
    install(HttpSend) { maxSendCount = 100 }     // allow many redirects/retries
    install(HttpCookies) { storage = AcceptAllCookiesStorage() }
    install(ContentNegotiation) {
        // when !onlyJson: register text/plain (kotlinx json) + protobuf(ProtoBuf{encodeDefaults=true})
        json(Json { prettyPrint=true; isLenient=true; ignoreUnknownKeys=true; explicitNulls=false; encodeDefaults=true })
    }
    install(ContentEncoding) { brotli(1.0F); gzip(0.9F); deflate(0.8F) }   // brotli from :ktorExt
    defaultRequest { url("https://api.spotify.com") }
    if (proxy != null) engine { proxy = this@SpotifyClient.proxy }
}
```

`var proxy: ProxyConfig?` — its setter **closes and recreates** `spotifyClient` so the proxy takes effect.

`USER_AGENT` companion constant (most calls):
```
Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/74.0.3729.157 Safari/537.36
```

#### Endpoints (exact URLs, headers, params)

| Method | HTTP | URL | Key headers / params / body |
|---|---|---|---|
| `getSpotifyLastestTotpSecret()` | GET | `https://raw.githubusercontent.com/xyloflake/spot-secrets-go/refs/heads/main/secrets/secretDict.json` | `User-Agent`, `Content-Type: application/json`. Returns `{ "<version>": [int,...], ... }` |
| `getSpotifyServerTime(spdc)` | GET | `https://open.spotify.com/api/server-time` | `Cookie: sp_dc=<spdc>`, `App-platform: WebPlayer`, `Spotify-App-Version: 1.2.61.20.g3b4cd5b2`, `Accept`, `Origin`, `Referer`. Returns `{ "serverTime": <seconds> }` |
| `getSpotifyAccessToken(spdc, otpValue, reason, sTime, cTime, totpVersion)` | GET | `https://open.spotify.com/api/token` | `Cookie: sp_dc=<spdc>`; params `reason`, `productType=mobile-web-player`, `totp=<otp>`, `totpServer=<otp>`, `totpVer=<version>`. Returns `PersonalTokenResponse` |
| `getSpotifyLyricsToken(spdc)` | GET | `https://open.spotify.com/get_access_token?reason=transport&productType=web_player` | `Cookie: sp_dc=<spdc>` (legacy, no TOTP) |
| `getSpotifyLyrics(token, clientToken, trackId)` | GET | `https://spclient.wg.spotify.com/color-lyrics/v2/track/<trackId>?format=json&vocalRemoval=false&market=from_token` | `Authorization: Bearer <token>`, `Client-Token`, `App-platform: WebPlayer` |
| `searchSpotifyTrack(q, authToken, clientToken)` | GET | `https://api-partner.spotify.com/pathfinder/v1/query?operationName=searchTracks` | Bearer + Client-Token. `variables = {"searchTerm":"<q>","offset":0,"limit":3,"numberOfTopResults":3,"includeAudiobooks":true,"includePreReleases":false}`, `extensions = {"persistedQuery":{"version":1,"sha256Hash":"bc1ca2fcd0ba1013a0fc88e6cc4f190af501851e3dafd3e1ef85840297694428"}}` |
| `getPlaylistEmbed(playlistId)` | GET | `https://open.spotify.com/embed/playlist/<id>` | `Accept: text/html`. **No auth.** Returns HTML with `__NEXT_DATA__` |
| `getMyPlaylists(authToken, clientToken, offset, limit=50)` | GET | `https://api.spotify.com/v1/me/playlists` | `webApiHeaders()` + `offset`, `limit` |
| `getPlaylist(playlistId, authToken, clientToken)` | GET | `https://api.spotify.com/v1/playlists/<id>` | `webApiHeaders()` + `market=from_token`, `additional_types=track` |
| `getPlaylistTracks(playlistId, authToken, clientToken, offset, limit=100)` | GET | `https://api.spotify.com/v1/playlists/<id>/tracks` | `webApiHeaders()` + `market=from_token`, `additional_types=track`, `offset`, `limit` |
| `getSpotifyCanvas(trackId, token, clientToken)` | POST | `https://spclient.wg.spotify.com/canvaz-cache/v0/canvases` | `Accept/Content-Type: application/protobuf`, `Authorization: Bearer`, `Client-Token`, `User-Agent: Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)`. Body = `CanvasBody(tracks=[Track(track_uri="spotify:track:<id>")])` as **protobuf** |
| `getSpotifyClientToken()` | POST | `https://clienttoken.spotify.com/v1/clienttoken` | JSON. Body = `SpotifyClientBody(client_data=ClientData())`. Uses `jsonClient` |

`webApiHeaders(authToken, clientToken)` private helper (critical to avoid 429 on web tokens):
```
User-Agent: <USER_AGENT>
Content-Type: application/json
Authorization: Bearer <authToken>
Accept: application/json
Client-Token: <clientToken>
App-platform: WebPlayer
Origin: https://open.spotify.com
Referer: https://open.spotify.com/
```

There is also `getRandomUserAgent()` (randomized macOS/WebKit/Chrome/Safari UA) — present but not used by the active flows.

### 3.3 `class SpotifyAuth(spotifyClient)` (`commonMain/.../auth/SpotifyAuth.kt`)

Holds the rotating TOTP secret and runs the personal-token refresh state machine.

```kotlin
class SpotifyAuth(private val spotifyClient: SpotifyClient) {
    var totpSecret: Pair<Int, List<Int>>? = null   // (version, cipherBytes)

    suspend fun getTotpSecret(): Result<Boolean>
    suspend fun refreshToken(spDc: String): Result<PersonalTokenResponse>
}
```

### 3.4 `object SpotifyTotp` + `expect fun generateTotp` (`commonMain/.../auth/SpotifyTotp.kt`)

```kotlin
object SpotifyTotp {
    val TOTP_SECRET_V22 = 22 to listOf(99,101,119,123,69,120,91,123,97,74,53,48,76,102,55,69,110,54)
    fun at(timestamp: Long, totpSecret: Pair<Int, List<Int>>?): String   // timestamp in ms
    // private generateSecret(...) and base32Encode(...)
}
expect fun generateTotp(secret: String, timestamp: Long): String
```

- `androidMain` / `jvmMain` actual (identical):
  ```kotlin
  actual fun generateTotp(secret: String, timestamp: Long): String {
      val googleAuthenticator = GoogleAuthenticator(secret.toByteArray())   // dev.turingcomplete.kotlinonetimepassword
      return googleAuthenticator.generate(timestamp = Date(timestamp))
  }
  ```
  `GoogleAuthenticator` defaults: HMAC-SHA1, 6 digits, 30-second time step — matches Spotify's scheme.
- `iosMain` actual: `TODO("Not yet implemented")` (throws).

### 3.5 `extensions/StringExt.kt`
```kotlin
fun randomString(length: Int): String   // hex chars; helper, not on the critical path
```

---

## 4. The TOTP auth flow (most non-obvious part) — step by step

This reproduces what `open.spotify.com` does in JS to mint a web-player token. **Driver: `SpotifyAuth.refreshToken(spDc)`.**

1. **Fetch rotating TOTP secret** (if `totpSecret == null`) via `getTotpSecret()`:
   - GET the community-maintained `secretDict.json` → `Map<String, List<Int>>` keyed by version string.
   - Take the **last** entry; `totpSecret = (version.toInt(), cipherBytes)`.
   - On failure, the code falls back to the hardcoded `TOTP_SECRET_V22`.
2. **Get Spotify server time**: `getSpotifyServerTime(spDc)` → parse `{"serverTime": <seconds>}`. (Spotify validates the OTP against *its* clock, so local time is not used.)
3. **Generate the OTP**: `SpotifyTotp.at(serverTime * 1000L, totpSecret)`.
   - **Secret derivation** (`generateSecret`), reproducing the Python reference (misiektoja / spotify_monitor):
     1. For each cipher byte at index `i`: `transformed[i] = byte XOR ((i % 33) + 9)`.
     2. Concatenate all transformed ints **as decimal strings** (no separator) → a big string.
     3. `joined.toByteArray()` (UTF-8) → hex string.
     4. `hexStr.hexToByteArray()` → Base64-encode → Base64-decode → **Base32-encode** (custom, alphabet `ABCDEFGHIJKLMNOPQRSTUVWXYZ234567`, 8-char padding), then `trimEnd('=')`.
   - The resulting base32 string is the HOTP/TOTP secret fed to `generateTotp` (Google Authenticator: SHA1, 6 digits, T=30s, counter = `timestamp_ms / 1000 / 30`).
4. **Request token (transport first)**: `getSpotifyAccessToken(spdc, otpValue, reason="transport", sTime, cTime, totpVersion = totpSecret.first)` → GET `open.spotify.com/api/token` with `productType=mobile-web-player`, `totp`, `totpServer`, `totpVer`. Parse `PersonalTokenResponse`.
5. **Validate length**: a valid `accessToken` is **374 characters**. If `tokenData?.accessToken?.length != 374`, **retry with `reason="init"`**.
6. **Final validation**: if `accessToken.isEmpty()` → throw `"Unsuccessful token request"`. Otherwise return the `PersonalTokenResponse`.

> **Do-not-forget:** `sTime`/`cTime` are passed through but only `totp`/`totpServer`/`totpVer`/`reason`/`productType` end up as query params in `getSpotifyAccessToken`. The 374-char check is the empirical signal that the OTP was accepted; getting it wrong (e.g. stale secret, wrong server time) yields a short anonymous token.

### Client token flow
`getClientToken()` → POST `clienttoken.spotify.com/v1/clienttoken` with `SpotifyClientBody` (carrying a fixed `client_id = d8a5ed958d274c2e8ee717e6a4b0971d`, `client_version`, and a fixed `js_sdk_data` device fingerprint). Returns `ClientTokenResponse.grantedToken.token` plus `expiresAfterSeconds`.

---

## 5. Canvas flow (step by step)

Driver in `:data`: `LyricsCanvasRepositoryImpl.getCanvas(dataStoreManager, videoId, duration)`.

1. Load the local `SongEntity` for `videoId`; build a search query `"<title> <firstArtist>"` heavily sanitized (strips `feat./ft./avec/…`, ` & `, ` и `, parentheses, dots).
2. Resolve tokens: if cached `spotifyPersonalToken`/`spotifyClientToken` are non-empty **and** not expired (compare `*Expires` to `now()`), reuse them; otherwise if `spdc` is set, call `getClientToken()` + `getPersonalTokenWithTotp(spdc)` and persist both tokens + expiries to DataStore.
3. `searchSpotifyTrack(q, authToken, clientToken)` → from `SpotifySearchResponse`, pick the track whose `duration.totalMilliseconds` is within `< 1` of the requested `duration` (else first item).
4. `getSpotifyCanvas(track.item.data.id, personalToken, clientToken)` → `CanvasResponse` (protobuf).
5. `CanvasResponse.toCanvasResult()` (`Mapping.kt`): take first canvas's `canvas_url`; choose the largest thumbnail by `height+width`; `isVideo = canvasUrl.contains(".mp4")`. Returns domain `CanvasResult(isVideo, canvasUrl, canvasThumbUrl)` or `null`.

---

## 6. Lyrics flow (step by step)

Driver: `LyricsCanvasRepositoryImpl.getSpotifyLyrics(dataStoreManager, query, duration)`. Same token-resolution + search-by-duration logic as Canvas (note: this method uses `runBlocking { }` around token requests and is **not** `flowOn(Dispatchers.IO)` unlike the others — a quirk to preserve). Then:

1. `getSpotifyLyrics(trackId, personalToken, clientToken)` → `SpotifyLyricsResponse`.
2. `SpotifyLyricsResponse.toLyrics()` (`Mapping.kt`): maps `lyrics.lines[*]` (`startTimeMs`, `endTimeMs`, `words`) to domain `Lyrics` with `syncType = lyrics.syncType` and empty `syllables`.

> **Login required:** the `color-lyrics` endpoint rejects anonymous tokens. Without `sp_dc`, lyrics return `Resource.Error("Not found")`.

---

## 7. Playlist import flow

### 7.1 Domain contract (`domain/.../repository/SpotifyImportRepository.kt`)
```kotlin
interface SpotifyImportRepository {
    fun getMyPlaylists(): Flow<LocalResource<List<SpotifyPlaylistSummary>>>
    fun importPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress>        // authenticated
    fun importPublicPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress>  // embed, no auth
}
```

Domain progress model (`domain/.../model/spotify/SpotifyImportProgress.kt`):
```kotlin
sealed interface SpotifyImportProgress {
    data object Initializing
    data class FetchingTracks(playlistName: String, fetched: Int, total: Int)
    data class Matching(playlistName: String, processed: Int, total: Int, matched: Int)
    data class Completed(localPlaylistId: Long, playlistName: String, total: Int, matched: Int)
    data class Failed(error: SpotifyImportError, message: String? = null)
}
enum class SpotifyImportError { NOT_LOGGED_IN, INVALID_URL, PLAYLIST_NOT_FOUND, NETWORK, RATE_LIMITED, NO_TRACKS_MATCHED, UNKNOWN }

data class SpotifyPlaylistSummary(id, name, thumbnailUrl: String?, trackCount: Int, owner: String?)
```

### 7.2 Implementation (`data/.../repository/SpotifyImportRepositoryImpl.kt`)

Constructor: `SpotifyImportRepositoryImpl(spotify: Spotify, dataStoreManager: DataStoreManager, youTube: YouTube, localDataSource: LocalDataSource)`. Constants:

```
MAX_TRACKS_TO_IMPORT = 1000
SPOTIFY_PAGE_SIZE = 100            // playlist tracks page
SPOTIFY_PLAYLISTS_PAGE_SIZE = 50  // user playlists page (max)
MAX_PLAYLISTS = 200
DURATION_TOLERANCE_SECONDS = 5
```

#### Token resolution (cached, 60s skew)
- `resolvePersonalToken()`: reuse cached if `cachedExpiry > now + 60_000`; else need `spdc`, call `getPersonalTokenWithTotp(spdc)`, persist token + `accessTokenExpirationTimestampMs`. Returns `null` if no `spdc`.
- `resolveClientToken()`: reuse cached if not (near-)expired; else `getClientToken()`, persist token + `(expiresAfterSeconds*1000 + now)`.
- `resolveTokens()`: both, or `null`.

#### `getMyPlaylists()`
`flow{}` on `Dispatchers.IO`: emit `Loading`; if no tokens → `Error(NOT_LOGGED_IN.name)`. Page through `me/playlists` (offset += items.size) until `MAX_PLAYLISTS`, `next == null`, or empty page; map each `SpotifySimplifiedPlaylist.toSummaryOrNull()` (`trackCount = items.total ?: tracks.total ?: 0`, `owner = owner.displayName`). On per-page failure, `fetchErrorMessage(throwable)`:
- `SpotifyApiException` 401/403 → `NOT_LOGGED_IN.name`; else the full exception message (carries status/Retry-After/body); non-API → `NETWORK.name`.

#### `importPlaylist(urlOrId)` (authenticated)
`flow{}` on IO:
1. `Initializing`; `parsePlaylistId` (see below); null → `Failed(INVALID_URL)`.
2. `resolveTokens()` null → `Failed(NOT_LOGGED_IN)`.
3. `getPlaylist(id, tokens)`: failure → `Failed(NETWORK, msg)`; `id == null` → `Failed(PLAYLIST_NOT_FOUND)`.
4. `collectSpotifyTracks(...)`: add playable from first page (`track.id != null && name not blank`); emit `FetchingTracks`; loop `getPlaylistTracks(offset, 100)` while `next != null` and `< MAX_TRACKS_TO_IMPORT`, emitting `FetchingTracks` per page. Truncate to 1000.
5. For each track, `matchOnYouTube(track)`; dedupe by `videoId` (`seenVideoIds`); emit `Matching(processed, total, matched)`.
6. Empty matches → `Failed(NO_TRACKS_MATCHED)`.
7. `createLocalPlaylist(name, thumbnail, matchedSongs)` → `Completed(localPlaylistId, name, total, matched)`.

#### `importPublicPlaylist(urlOrId)` (no auth)
`flow{}` on IO: `Initializing`; `parsePlaylistId`; `getPublicPlaylist(id)` (embed) → failure → `Failed(PLAYLIST_NOT_FOUND, msg)`. `name = entity.name ?: entity.title`; thumbnail from `coverArt.sources.first().url`; tracks = `entity.trackList` filtered to non-blank titles, `take(1000)`. Emit one `FetchingTracks(name, n, n)`. For each track: `artist = subtitle.replace(' ',' ').substringBefore(',').trim()` (handles comma-separated artists with non-breaking spaces), `matchOnYouTube(title, artist, duration)`; dedupe; emit `Matching`. Then create playlist and `Completed`.

#### YouTube matching (`matchOnYouTube`)
```
query = "<title> <artist>"   // trimmed, blanks removed
youTube.search(query, YouTube.SearchFilter.FILTER_SONG)  → parseSearchSong(result)
best = first song whose |durationSec - spotifyDurationSec| <= 5  (if spotify duration > 0)
       else songs.first()
return best.toTrack().toSongEntity()
```

#### Persisting (`createLocalPlaylist`)
Insert `LocalPlaylistEntity(title, thumbnail, tracks = matched.videoIds, downloadState = STATE_NOT_DOWNLOADED, syncState = NotSynced)` → `insertLocalPlaylistReturnId`. For each matched song: insert `SongEntity` if absent, then `insertPairSongLocalPlaylist(PairSongLocalPlaylist(playlistId, songId=videoId, position=index, inPlaylist=now()))`.

#### `parsePlaylistId(input)` (companion, the URL parser)
```
spotify:playlist:([A-Za-z0-9]+)                              → group 1
open\.spotify\.com/(?:[a-z-]+/)?playlist/([A-Za-z0-9]+)      → group 1 (optional locale segment, strips ?si=...)
raw id: no '/' and no ':' and matches [A-Za-z0-9]{16,}       → itself
else                                                          → null
```

---

## 8. UI layer (`composeApp`)

### 8.1 Spotify login (`SpotifyLoginScreen.kt`)
- `LogInViewModel` + `SettingsViewModel`. Loads `Config.SPOTIFY_LOG_IN_URL = "https://accounts.spotify.com/en/login"` in a `PlatformWebView` (expect/actual: `PlatformWebView`, `rememberWebViewState`, `createWebViewCookieManager`).
- On each page load, reads `cookieManager.getCookie(url)`, splits into pairs → `viewModel.setFullSpotifyCookies(...)`. When `url` starts with `https://open.spotify.com` **or** matches `accounts.spotify.com` + `status`, and the cookie contains `sp_dc=`, calls `viewModel.saveSpotifySpdc(it)` then `cookieManager.removeAllCookies()`.
- On `spotifyStatus == true`: `settingsViewModel.setSpotifyLogIn(true)`, toast, `navigateUp()`.
- A green "Cookie" FAB opens `DevCookieLogInBottomSheet` (manual cookie list); a "LogoDev" action opens `DevLogInBottomSheet` for pasting `sp_dc` directly.

`LogInViewModel.saveSpotifySpdc(cookie)`: split on `"; "`, find token starting `sp_dc=`, `substringAfter("sp_dc=")` → `dataStoreManager.setSpdc(spdc)` and `_spotifyStatus.value = true`. (So the stored `spdc` is the **bare value**, not `sp_dc=...`.)

### 8.2 Dedicated public-import screen (`SpotifyImportScreen.kt` + `SpotifyImportViewModel.kt`)
- `SpotifyImportViewModel(spotifyImportRepository)` exposes `state: StateFlow<SpotifyImportProgress?>`; `import(url)` collects `importPublicPlaylist(url)`; `reset()`.
- UI states: idle/`Failed` → link `OutlinedTextField` + "Import"; `Matching/FetchingTracks` → progress bar + `processed/total • matched ✓`; `Completed` → check icon + "Open playlist" → `LocalPlaylistDestination(localPlaylistId)`. Error mapping: `INVALID_URL`/`NO_TRACKS_MATCHED`/`PLAYLIST_NOT_FOUND` → friendly strings.

### 8.3 Authenticated multi-playlist picker (`SpotifyImportBottomSheet.kt`, driven by `LibraryViewModel`)
- Reachable from `LibraryScreen` ("Import from Spotify"). `LibraryViewModel` exposes `spotifyLoggedIn` (from `spdc.isNotEmpty()`), `spotifyPlaylists: StateFlow<LocalResource<List<SpotifyPlaylistSummary>>>`, `spotifyImport: StateFlow<SpotifyImportUiState?>`.
- `fetchSpotifyPlaylists(force=false)` collects `getMyPlaylists()`. `importSelectedPlaylists(list)` runs `importPlaylist(id)` for each playlist **sequentially**, with `delay(600)` between playlists to avoid rate limiting, aggregating into `SpotifyImportUiState` (totalPlaylists, currentIndex, phase FETCHING/MATCHING, importedCount, totalMatched, firstLocalPlaylistId, finished). `resetSpotifyImport()` cancels.
- Bottom sheet error keys (`LocalResource.Error.message`): `NOT_LOGGED_IN` → login CTA; `RATE_LIMITED`/`NETWORK` → friendly headlines; any other message shown verbatim (red).

`SpotifyImportUiState` (`viewModel/SpotifyImportUiState.kt`):
```kotlin
data class SpotifyImportUiState(totalPlaylists, currentIndex, currentPlaylistName, phase: Phase,
    processed, total, matched, finished=false, importedCount=0, totalMatched=0, firstLocalPlaylistId: Long?=null) {
    enum class Phase { FETCHING, MATCHING }
}
```

### 8.4 Navigation (`graph/LoginScreenGraph.kt`)
`composable<SpotifyLoginDestination>` → `SpotifyLoginScreen`; `composable<SpotifyImportDestination>` → `SpotifyImportScreen`. `SpotifyImportDestination` is a `@Serializable data object`.

### 8.5 DI wiring
- `:data` `DatabaseModule.kt`: `single(createdAtStart = true) { Spotify() }`.
- `:data` `RepositoryModule.kt`: `single<SpotifyImportRepository>(createdAtStart = true) { SpotifyImportRepositoryImpl(get(), get(), get(), get()) }` (spotify, dataStoreManager, youTube, localDataSource). `LyricsCanvasRepositoryImpl` similarly receives `Spotify`.
- `composeApp` `ViewModelModule.kt`: `viewModel { SpotifyImportViewModel(get()) }`. (`LibraryViewModel` also receives `SpotifyImportRepository`.)

---

## 9. Data models / DTOs (all in `:spotify`)

**Bodies** (`model/body/`):
- `CanvasBody(tracks: List<Track>)`, `Track(track_uri: String)` — serialized as **protobuf**; `track_uri = "spotify:track:<id>"` (proto field 1).
- `SpotifyClientBody(client_data: ClientData = ClientData())`; `ClientData(client_version="1.2.62.476.g2ad6e7f3", client_id="d8a5ed958d274c2e8ee717e6a4b0971d", js_sdk_data=JsSdkData())`; `JsSdkData(device_brand="Apple", device_model="unknown", os="macos", os_version="10.15.7", device_id="4fd0c748-b282-4927-9658-6d51a24e58b7", device_type="computer")`.

**Responses** (`model/response/spotify/`):
- `PersonalTokenResponse(accessToken="", accessTokenExpirationTimestampMs=0L, isAnonymous=false, clientId: String?)` — `@SerialName` on each.
- `ClientTokenResponse(responseType, grantedToken: GrantedToken)`; `GrantedToken(token, expiresAfterSeconds, refreshAfterSeconds, domains: List<Domain>)`; `Domain(domain)`.
- `TokenResponse(...)` — protobuf variant of granted-token (with `@ProtoNumber`); defined but the JSON `PersonalTokenResponse` is what's actually consumed.
- `CanvasResponse(@ProtoNumber(1) canvases: List<Canvas>)`; `Canvas(@1 id, @2 canvas_url, @5 track_uri, @6 artist: Artist, @9 other_id?, @11 canvas_uri, @13 thumbsOfCanva: List<ThumbOfCanva>?)`; `Artist(@1 artist_uri, @2 artist_name, @3 artist_img_url)`; `ThumbOfCanva(@1 height?, @2 width?, @3 url?)`. **Protobuf with `@ProtoNumber` field tags.**
- `SpotifyLyricsResponse(lyrics: Lyrics)`; `Lyrics(syncType: String, lines: List<Line>)`; `Line(startTimeMs: String, endTimeMs: String, words: String)`.
- `SpotifySearchResponse(data: Data?)` → `Data(searchV2)` → `Search(query?, tracksV2?)` → `TracksV2(items?, pagingInfo?, totalCount?)` → `Items(item?)` → `Item(data: DataX?)` → `DataX(id?, name?, artists?, duration?{totalMilliseconds})`; artists → `Artists(items: List<ItemX{profile{name}, uri}>)`. (GraphQL pathfinder shape.)
- `SearchResponse(...)` — older REST search shape (`tracks.items[*]{artists, external_urls, id, name, duration_ms}`); legacy, retained.

**Playlist** (`model/response/spotify/playlist/`):
- `SpotifyEmbedResponse` — `props.pageProps.state.data.entity` where `Entity(name?, title?, coverArt{sources:[{url}]}?, trackList: List<EmbedTrack>?)`; `EmbedTrack(uri?, title?, subtitle? /* comma-separated artists, may use NBSP */, duration: Long? /* ms */, isExplicit?)`.
- `SpotifyPlaylistResponse(id?, name?, description?, images: List<SpotifyImageObject>?, owner: SpotifyOwnerObject?, tracks: SpotifyTracksPage?)`.
- `SpotifyTracksPage(items: List<SpotifyPlaylistItem>?, next: String?, total: Int?, offset?, limit?)`.
- `SpotifyPlaylistItem(track: SpotifyTrackObject?, @SerialName("is_local") isLocal?)`.
- `SpotifyTrackObject(id?, name?, @SerialName("duration_ms") durationMs: Long?, explicit?, artists: List<SpotifyTrackArtist>?, album: SpotifyTrackAlbum?, @SerialName("is_playable") isPlayable?, type?)`.
- `SpotifyTrackArtist(id?, name?)`, `SpotifyTrackAlbum(id?, name?, images?)`, `SpotifyImageObject(url?, height?, width?)`, `SpotifyOwnerObject(@SerialName("display_name") displayName?, id?)`.
- `SpotifyUserPlaylistsResponse(items: List<SpotifySimplifiedPlaylist>?, next?, total?)`.
- `SpotifySimplifiedPlaylist(id?, name?, images?, items: SpotifyTracksPage?, tracks: SpotifyTracksPage?, owner?)` — prefer `items.total`, fall back to deprecated `tracks.total`.

---

## 10. Persistence keys (`DataStoreManager`, in `:domain`)

```
spdc: Flow<String>                         setSpdc(spdc)           // bare sp_dc cookie value
spotifyLyrics / spotifyCanvas: Flow<String> + toggles             // feature enable flags
spotifyClientToken / spotifyClientTokenExpires (Long)
spotifyPersonalToken / spotifyPersonalTokenExpires (Long, ms)
```
Token caching everywhere compares `*Expires` to `Clock.System.now().toEpochMilliseconds()` (with a +60_000 ms skew in the import repo).

---

## 11. Dependencies summary

- **Uses:** `:ktorExt` (`getEngine()`, `brotli()`), Ktor (client, content-negotiation, encoding, logging, cookies, cache, HttpSend, kotlinx json + **protobuf**), kotlinx.serialization, `dev.turingcomplete:kotlin-onetimepassword` (android/jvm only), `:common`, logging.
- **Used by:** `:data` only — `SpotifyImportRepositoryImpl`, `LyricsCanvasRepositoryImpl`, `Mapping.kt` (`toCanvasResult`, `toLyrics`). `:data` exposes the `Spotify()` singleton (Koin). `composeApp` and `:domain` never import `:spotify`.

---

## 12. Gotchas / do-not-forget

1. **No official API.** Everything hinges on a valid `sp_dc` cookie captured via the in-app WebView. Stored `spdc` is the bare value.
2. **374-char token check** is the success signal for the TOTP token; on mismatch, retry with `reason="init"`.
3. **TOTP secret rotates.** Fetch from the GitHub `secretDict.json`; fall back to hardcoded `TOTP_SECRET_V22 = 22 to [99,101,...]`. Use **Spotify server time** (not local time) for the OTP.
4. **Canvas is protobuf** — request/response both `application/protobuf`, with `@ProtoNumber` tags and the iOS Spotify app User-Agent. Must register `protobuf(ProtoBuf{encodeDefaults=true})` in ContentNegotiation.
5. **Client-Token + App-platform headers** must accompany Web API calls or Spotify throttles web tokens with HTTP 429 (`webApiHeaders`).
6. **`requireSuccess()`** throws `SpotifyApiException` (status, Retry-After, 180-char body) so 401/403/404/429 map to real errors. 401/403 → NOT_LOGGED_IN.
7. **Public embed import** parses `__NEXT_DATA__` via regex; subtitle artists may use non-breaking spaces and commas (replace NBSP, take substring before first comma).
8. **iOS cannot mint the personal token** (`generateTotp` is `TODO()`), so Canvas/Lyrics/authenticated import are android/jvm only; public import works on iOS.
9. Hard caps: 1000 tracks/playlist, 200 user playlists; page sizes 100 (tracks) / 50 (playlists); duration tolerance 5s; 600 ms delay between sequential playlist imports.
10. `LyricsCanvasRepositoryImpl.getSpotifyLyrics` uses `runBlocking` for token fetch and is **not** dispatched to IO (legacy quirk).

---

## 13. Reconstruction checklist (ordered)

1. **Create module** `core/service/spotify` with KMP targets `android, jvm, iosArm64, iosSimulatorArm64` (XCFramework `spotifyKit`), namespace `com.maxrave.spotify`, `compileSdk 37 / minSdk 26`; apply `kotlin.serialization`. Add deps from §2; put `kotlin-onetimepassword` on android+jvm only. Disable `CompileArtProfileTask`.
2. **DTOs** (§9): bodies `CanvasBody`, `SpotifyClientBody`; responses `PersonalTokenResponse`, `ClientTokenResponse`, `CanvasResponse` (protobuf `@ProtoNumber`), `SpotifyLyricsResponse`, `SpotifySearchResponse`, and the `playlist/` set (`SpotifyEmbedResponse`, `SpotifyPlaylistResponse`/`SpotifyTracksPage`/`SpotifyTrackObject`/…, `SpotifyUserPlaylistsResponse`/`SpotifySimplifiedPlaylist`).
3. **`SpotifyTotp`** object + `expect fun generateTotp`; android/jvm actuals via `GoogleAuthenticator(secret.toByteArray()).generate(Date(ms))`; iOS `TODO()`. Implement `generateSecret` (XOR `(i%33)+9` → decimal-join → hex → base64 → base32 trimEnd '=') and custom `base32Encode`. Hardcode `TOTP_SECRET_V22`.
4. **`SpotifyClient`**: two Ktor clients (full + jsonOnly), HttpCache/Logging/HttpSend(100)/HttpCookies/ContentNegotiation(json+protobuf+text)/ContentEncoding(brotli/gzip/deflate), `defaultRequest` base `api.spotify.com`, proxy setter recreates client. Implement every endpoint in the §3.3 table with exact URLs/headers/params + `webApiHeaders` + `USER_AGENT`.
5. **`SpotifyAuth`**: `getTotpSecret()` (fetch `secretDict.json`, take last) and `refreshToken(spDc)` state machine (§4): server-time → OTP → transport token → 374-char check → init retry → validate.
6. **`Spotify` facade**: wire `SpotifyClient` + `SpotifyAuth`; `runCatching` wrappers; `requireSuccess()` + `SpotifyApiException`; `getPublicPlaylist` (regex-extract `__NEXT_DATA__`, lenient `Json`, return `Entity`); `setProxy/removeProxy`.
7. **Domain (`:domain`)**: `SpotifyImportRepository`, `SpotifyImportProgress`/`SpotifyImportError`, `SpotifyPlaylistSummary`; add `LyricsCanvasRepository` canvas/lyrics signatures; add DataStore keys `spdc`, `spotify{Personal,Client}Token{,Expires}`, `spotifyLyrics`, `spotifyCanvas`.
8. **Data (`:data`)**: `SpotifyImportRepositoryImpl` (§7.2 — token resolution with 60s skew, paging, YouTube matching, dedupe, `createLocalPlaylist`, `parsePlaylistId`, `fetchErrorMessage`); add `CanvasResponse.toCanvasResult()` and `SpotifyLyricsResponse.toLyrics()` to `Mapping.kt`; canvas/lyrics in `LyricsCanvasRepositoryImpl`. Register Koin: `single { Spotify() }` and `single<SpotifyImportRepository> { SpotifyImportRepositoryImpl(get(),get(),get(),get()) }`.
9. **composeApp**: `LogInViewModel.saveSpotifySpdc/setFullSpotifyCookies` + `SpotifyLoginScreen` (WebView, `Config.SPOTIFY_LOG_IN_URL`, capture `sp_dc`); `SpotifyImportViewModel` + `SpotifyImportScreen` (public import); `SpotifyImportUiState` + `SpotifyImportBottomSheet` + `LibraryViewModel` import region (sequential, 600 ms delay); nav destinations + `loginScreenGraph`; `viewModel { SpotifyImportViewModel(get()) }`.
10. **Verify** via JetBrains MCP diagnostics (per CLAUDE.md — do not build). Manually test: login captures `sp_dc`; lyrics/canvas resolve tokens; public import parses an embed playlist; authenticated import lists `me/playlists` and creates a local playlist.
