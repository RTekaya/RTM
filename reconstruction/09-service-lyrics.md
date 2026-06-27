# 09 — Service: Lyrics (LRCLIB, SimpMusic Lyrics, parsing)

> Reconstruction-grade documentation for the **`:lyricsService`** Gradle module
> (`core/service/lyricsService`, package `org.simpmusic.lyrics`) and the lyrics-related
> plumbing that crosses into `:domain` and `:data`. This subsystem is the source of
> all synced/plain song lyrics in SimpMusic, plus crowd-sourced lyric submission,
> voting, and the multi-provider fallback chain shown in NowPlaying.

Cross-references:
- **08 — Service: Spotify** (Spotify lyrics + Canvas; consumed in the fallback chain)
- **10 — Service: AI** (`:aiService` `AiClient.translateLyrics`, the AI translation hook)
- **04 — ktorExt** (`getEngine()`, `Hmac`, `brotli` content-encoding — direct deps of this module)
- **YouTube scraper** doc (`YouTube.getYouTubeCaption` — the YouTube Transcript source)

---

## 1. Purpose & responsibility

The lyrics subsystem answers one question: *"what are the time-aligned lyrics for this song?"*
It does so from **four external sources**, normalizes all of them into a single domain
`Lyrics` model, and additionally lets users **contribute** lyrics/translations to the
SimpMusic Lyrics community database (with HMAC-signed writes and up/down-voting).

The four lyric sources:

| Source | Transport | Synced? | Where the network call lives |
|---|---|---|---|
| **SimpMusic Lyrics** (primary, community DB) | `https://api-lyrics.simpmusic.org/v1/` | plain / LINE_SYNCED / RICH_SYNCED | `:lyricsService` (`SimpMusicLyrics`) |
| **LRCLIB** (alternative) | `https://lrclib.net/api/search` | plain or LINE_SYNCED LRC | `:lyricsService` (`SimpMusicLyrics`) |
| **BetterLyrics** (boidu.dev, TTML) | `https://lyrics-api.boidu.dev/getLyrics` | LINE_SYNCED / word-by-word (RICH) | `:lyricsService` (`SimpMusicLyrics`) |
| **YouTube Transcript** (captions) | YouTube `player` + `timedtext` | LINE_SYNCED | `:kotlinYtmusicScraper` (`YouTube.getYouTubeCaption`) |
| **Spotify Lyrics** (Musixmatch-backed) | Spotify internal API | LINE_SYNCED | `:spotify` (cross-ref 08) |

### Clean-architecture placement

```
composeApp (SharedViewModel orchestrates the fallback chain)
   │  depends only on domain interfaces
   ▼
domain  : LyricsCanvasRepository (interface), Lyrics / Line / SimpMusicLyrics models,
          LyricsEntity / TranslatedLyricsEntity (Room), LRC string utils (ModelToEntity.kt)
   ▼
data    : LyricsCanvasRepositoryImpl  ← the glue: calls all services, maps DTOs → domain
   ▼
service : :lyricsService (SimpMusicLyrics, SimpMusicLyricsClient, parsers, DTOs)
          :spotify, :kotlinYtmusicScraper, :aiService
   ▼
common / ktorExt : getEngine(), Hmac, brotli, Logger
```

`:lyricsService` itself depends **only** on `:domain`, `:common`, `:ktorExt` (see §10). It does
**not** know about Room, ViewModels, or the other services. The *orchestration* (which source to
try, and in what order) lives one layer up in `:data` (`LyricsCanvasRepositoryImpl`) and two
layers up in `composeApp` (`SharedViewModel`). The service module is a thin, stateless-ish HTTP
client + parser library.

> **Naming note:** the module's Gradle name is `:lyricsService` but its Kotlin package and Android
> namespace are `org.simpmusic.lyrics` (not `com.maxrave.*`). It is published as an XCFramework
> `lyricsServiceKit` for iOS.

---

## 2. Module layout

```
core/service/lyricsService/
  build.gradle.kts
  src/commonMain/kotlin/org/simpmusic/lyrics/
    SimpMusicLyrics.kt            ← raw HTTP client (Ktor), one fn per endpoint
    SimpMusicLyricsClient.kt      ← high-level facade: Result<>, HMAC, error unwrapping, duration match
    domain/
      Lyrics.kt                   ← the parser output model (Lyrics → LyricsX → Line)
    models/
      request/
        LyricsBody.kt             ← POST body for inserting lyrics
        TranslatedLyricsBody.kt   ← POST body for inserting a translation
        VoteBody.kt               ← POST body for voting
      response/
        BaseResponse.kt           ← generic { success, error, data } envelope
        ErrorResponse.kt          ← { error, code, reason }
        LyricsResponse.kt         ← SimpMusic Lyrics DTO
        TranslatedLyricsResponse.kt
        LrclibObject.kt           ← LRCLIB search result DTO
        BetterLyricsResponse.kt   ← { ttml }
    parser/
      LrcTextParser.kt            ← parseSyncedLyrics / parseRichSyncLyrics / parseTtmlLyrics /
                                     parseUnsyncedLyrics (+ private TTML time helpers)
```

There are **no** `androidMain` / `jvmMain` / `iosMain` source files in this module — it is 100%
`commonMain`. All platform variance is delegated to `:ktorExt` via `expect/actual`
(`getEngine()`, `Hmac`, `createBrotliEncoder()`).

---

## 3. Public API surface

### 3.1 `SimpMusicLyrics` — low-level HTTP client

`org.simpmusic.lyrics.SimpMusicLyrics` is a thin wrapper around a single Ktor `HttpClient`.
It owns the client lifecycle and exposes one suspend function per remote operation, returning the
raw `HttpResponse`. **No deserialization, no error handling** happens here — that is the facade's job.

```kotlin
class SimpMusicLyrics {
    var proxy: ProxyConfig?            // setting it closes & recreates the HttpClient
    private val baseUrl = "https://api-lyrics.simpmusic.org/v1/"

    // --- Reads (SimpMusic community DB) ---
    suspend fun findLyricsByVideoId(videoId: String): HttpResponse        // GET v1/{videoId}
    suspend fun findTranslatedLyrics(videoId: String, language: String): HttpResponse
                                                                          // GET v1/translated/{videoId}/{language}

    // --- Writes (HMAC-signed) ---
    suspend fun insertLyrics(lyricsBody: LyricsBody, hmacTimestamp: Pair<String,String>): HttpResponse
                                                                          // POST (defaultRequest url = v1)
    suspend fun insertTranslatedLyrics(body: TranslatedLyricsBody, hmacTimestamp: Pair<String,String>): HttpResponse
                                                                          // POST v1/translated
    suspend fun voteLyrics(id: String, upvote: Boolean, hmacTimestamp: Pair<String,String>): HttpResponse
                                                                          // POST v1/vote      body=VoteBody
    suspend fun voteTranslatedLyrics(id: String, upvote: Boolean, hmacTimestamp): HttpResponse
                                                                          // POST v1/translated/vote

    // --- Alternative providers (NOT the SimpMusic API) ---
    suspend fun searchLrclibLyrics(q_track: String, q_artist: String): HttpResponse
                                                                          // GET https://lrclib.net/api/search?q=…
    suspend fun searchBetterLyrics(q_track: String, q_artist: String, durationSeconds: Int?): HttpResponse
                                                                          // GET https://lyrics-api.boidu.dev/getLyrics
}
```

**Key wiring details (reproduce exactly):**

- `hmacTimestamp` is a `Pair<hmac, timestamp>` — note the **order**: `.first` = HMAC, `.second` = timestamp.
- `vote` is encoded as `Int`: `1` for upvote, `0` for downvote (`VoteBody(id, vote = if (upvote) 1 else 0)`).
- LRCLIB query is built as a single `q` param: `"$q_artist $q_track"` (artist first, space-joined).
- BetterLyrics query uses three params: `s` = track, `a` = artist, `d` = durationSeconds (optional).
- The proxy setter (`set(value)`) **closes the old client and recreates it** so the proxy takes effect
  on the engine config — do not just mutate the field.

#### The HttpClient configuration (`createClient()`)

```kotlin
HttpClient(getEngine()) {                       // ktorExt: OkHttp on Android/JVM, Darwin on iOS
    expectSuccess = false                       // we inspect status manually (429 handling)
    followRedirects = true
    install(HttpCache)                          // on-disk/in-memory HTTP caching
    install(HttpSend) { maxSendCount = 100 }    // allow many internal re-sends (redirects/retries)
    install(HttpCookies) { storage = AcceptAllCookiesStorage() }
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            isLenient = true
            ignoreUnknownKeys = true            // tolerate extra server fields
            explicitNulls = false               // omit nulls on encode; treat missing as null
            encodeDefaults = true               // send default values in request bodies
        })
    }
    install(ContentEncoding) {                  // ktorExt.brotli — accept compressed responses
        brotli(1.0F); gzip(0.9F); deflate(0.8F)
    }
    defaultRequest { url("https://api-lyrics.simpmusic.org/v1") }  // base for the bare POST insertLyrics
    if (proxy != null) { engine { proxy = this@SimpMusicLyrics.proxy } }
}
```

Default headers applied to every request via `buildDefaultHeaders(timestamp?, hmac?)`:
```
Accept: application/json
User-Agent: SimpMusicLyrics/1.0
Content-Type: application/json
X-Timestamp: <epoch ms>     (writes only)
X-HMAC: <base64 hmac>       (writes only)
```

> **Gotcha:** `insertLyrics` posts to the bare `defaultRequest` URL (`…/v1`) — there is no path suffix in
> the `httpClient.post { … }` call. `insertTranslatedLyrics`, `voteLyrics`, `voteTranslatedLyrics` post to
> `baseUrl + "translated"`, `baseUrl + "vote"`, `baseUrl + "translated/vote"` respectively. `baseUrl`
> ends with a trailing slash (`…/v1/`).

### 3.2 `SimpMusicLyricsClient` — high-level facade

`org.simpmusic.lyrics.SimpMusicLyricsClient` is the type that the data layer actually injects and
calls. It wraps `SimpMusicLyrics`, adds HMAC signing, `Result<>` semantics, the `BaseResponse`
envelope unwrap, 429 back-off state, an "already inserting" guard, and the LRCLIB duration-matching
+ parser-dispatch logic.

```kotlin
class SimpMusicLyricsClient {
    private val hmacService = Hmac("HmacSHA256", "simpmusic-lyrics")   // ktorExt.crypto.Hmac
    private val lyricsService = SimpMusicLyrics()
    private var tooManyRequest: Boolean = false                       // set true on HTTP 429

    suspend fun getLyrics(videoId: String): Result<List<LyricsResponse>>
    suspend fun getTranslatedLyrics(videoId: String, language: String): Result<TranslatedLyricsResponse>
                                                                       // throws if language.length != 2

    suspend fun insertLyrics(lyricsBody: LyricsBody): Result<LyricsResponse>
    suspend fun insertTranslatedLyrics(body: TranslatedLyricsBody): Result<TranslatedLyricsResponse>

    suspend fun voteLyrics(lyricsId: String, upvote: Boolean): Result<LyricsResponse>
    suspend fun voteTranslatedLyrics(translatedLyricsId: String, upvote: Boolean): Result<TranslatedLyricsResponse>

    // Alternative providers — return the *parsed* domain Lyrics (org.simpmusic.lyrics.domain.Lyrics)
    suspend fun searchLrclibLyrics(q_track: String, q_artist: String, duration: Int?): Result<Lyrics?>
    suspend fun searchBetterLyrics(q_track: String, q_artist: String, durationSeconds: Int?): Result<String>  // returns raw TTML
}
```

**Important per-method behaviors:**

- **`getLyrics`** returns a `List<LyricsResponse>` — the SimpMusic API can return multiple candidate
  lyric entries for one videoId. The caller (`LyricsCanvasRepositoryImpl.getSimpMusicLyrics`) takes
  `firstOrNull()`.
- **`getTranslatedLyrics` / `insertTranslatedLyrics`** validate `language.length == 2` and throw
  `IllegalArgumentException("Language code must be a 2-letter code")` otherwise. Translations are keyed
  by ISO-639-1 2-letter code.
- **`insertLyrics`** has three guards before signing/posting:
  1. if `tooManyRequest` → throw `IllegalStateException("Too many requests, please wait…")`.
  2. if currently inserting the *same* `videoId` → throw "Already inserting lyrics…".
  3. sets `insertingLyrics = videoId to true`, then signs with `HmacUri.BASE_HMAC_URI` (`"/v1"`).
- **`insertTranslatedLyrics`** has the same "already inserting" guard keyed on videoId, validates the
  2-letter language, then signs with `HmacUri.TRANSLATED_HMAC_URI` (`"/v1/translated"`).
- **`voteLyrics`** signs with `HmacUri.VOTE_HMAC_URI` (`"/v1/vote"`);
  **`voteTranslatedLyrics`** with `HmacUri.VOTE_TRANSLATED_HMAC_URI` (`"/v1/translated/vote"`).
- **`searchLrclibLyrics`** does the **duration matching + parser dispatch** (see §6.1).
- **`searchBetterLyrics`** returns the **raw TTML string** (`BetterLyricsResponse.ttml`); the TTML→Lyrics
  parse happens in the data layer (`LyricsCanvasRepositoryImpl.getBetterLyrics` calls `parseTtmlLyrics`).

#### The envelope unwrap: `bodyOrThrow<T>()`

All SimpMusic API responses are wrapped in `BaseResponse<T>`. The private helper does:

```kotlin
private suspend inline fun <reified T> HttpResponse.bodyOrThrow(): T {
    if (status.value == 429) { tooManyRequest = true; Logger.e(...) } else tooManyRequest = false
    val data = body<BaseResponse<T>>()
    if (data.error != null) throw Exception("Error response: ${error.reason} (code: ${error.code})")
    return data.data ?: throw Exception("Response data is null")
}
```

So the type parameter `T` in `getLyrics` is `List<LyricsResponse>` → it deserializes
`BaseResponse<List<LyricsResponse>>` and returns the `.data`. **429 sets a sticky `tooManyRequest`
flag** that blocks future `insertLyrics` calls until a non-429 response clears it.

> Note: `searchLrclibLyrics`/`searchBetterLyrics` use plain `.body<…>()` (LRCLIB & boidu.dev are **not**
> wrapped in `BaseResponse`), while all `api-lyrics.simpmusic.org` calls go through `bodyOrThrow`.

---

## 4. Data models / DTOs

### 4.1 Parser output model — `org.simpmusic.lyrics.domain.Lyrics`

This is the **module-internal** model that every parser produces. It is later mapped to the **domain**
`Lyrics` (`com.maxrave.domain.data.model.metadata.Lyrics`) in the data layer.

```kotlin
@Serializable
data class Lyrics(@SerialName("lyrics") val lyrics: LyricsX? = null) {
    @Serializable
    data class LyricsX(
        @SerialName("lines")    val lines: List<Line>?,
        @SerialName("syncType") val syncType: String?,   // "LINE_SYNCED" | "RICH_SYNCED" | "UNSYNCED"
    ) {
        @Serializable
        data class Line(
            @SerialName("endTimeMs")   val endTimeMs: String,    // millis as String, often "0"
            @SerialName("startTimeMs") val startTimeMs: String,  // millis as String
            @SerialName("syllables")   val syllables: List<String>? = null,
            @SerialName("words")       val words: String,        // line text (RICH carries <MM:SS.mm> tags)
        )
    }
}
```

> All time fields are **Strings holding integer milliseconds**, not numbers. This is intentional and
> matches the Spotify lyrics shape so a single domain model fits all providers.

### 4.2 Request DTOs (`models/request`)

```kotlin
@Serializable data class LyricsBody(
    val videoId: String,
    val songTitle: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Int,
    val plainLyric: String,
    val syncedLyrics: String? = null,     // LINE_SYNCED LRC text
    val richSyncLyrics: String? = null,   // RICH_SYNCED LRC text ([MM:SS.mm] <MM:SS.mm>word …)
    val trackType: String,                // "SONG" | "VIDEO"
    val contributor: String,
    val contributorEmail: String,
)

@Serializable data class TranslatedLyricsBody(
    val videoId: String,
    val translatedLyric: String,          // LRC format (LINE_SYNCED)
    val language: String,                 // 2-letter code
    val contributor: String,
    val contributorEmail: String,
)

@Serializable data class VoteBody(
    val id: String,
    val vote: Int,                        // 1 = upvote, 0 = downvote
)
```

### 4.3 Response DTOs (`models/response`)

```kotlin
@Serializable data class BaseResponse<T>(
    val success: Boolean,
    val error: ErrorResponse? = null,
    val data: T? = null,
)

@Serializable data class ErrorResponse(
    val error: Boolean,
    val code: Int,
    val reason: String,
)

@Serializable data class LyricsResponse(
    val id: String,                 // server-assigned lyric id (used for voting)
    val videoId: String,
    val songTitle: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Int,
    val plainLyric: String,
    val syncedLyrics: String?,      // LINE_SYNCED LRC
    val richSyncLyrics: String?,    // RICH_SYNCED LRC
    val trackType: String?,         // "SONG" | "VIDEO"
    val vote: Int,                  // net votes / score
    val contributor: String,
    val contributorEmail: String,
)

@Serializable data class TranslatedLyricsResponse(
    val id: String,
    val videoId: String,
    val translatedLyric: String,    // LRC format
    val language: String,
    val vote: Int,
    val contributor: String,
    val contributorEmail: String,
)

@Serializable data class LrclibObject(           // one search hit from lrclib.net/api/search
    val id: Int,
    val name: String,
    val trackName: String?,
    val artistName: String?,
    val albumName: String?,
    val duration: Float,                          // seconds
    val instrumental: Boolean,
    val plainLyrics: String?,
    val syncedLyrics: String?,                    // LRC text or null
)

@Serializable data class BetterLyricsResponse(val ttml: String)   // raw TTML markup
```

### 4.4 Domain-layer models this subsystem feeds into

Living in `:domain` (`com.maxrave.domain.data.model.metadata`):

```kotlin
@Serializable data class Lyrics(
    val error: Boolean = false,
    val lines: List<Line>?,
    val syncType: String?,                       // "LINE_SYNCED" | "RICH_SYNCED" | "UNSYNCED"
    val simpMusicLyrics: SimpMusicLyrics? = null,// non-null ⇒ came from SimpMusic DB (carries id+vote)
)
@Serializable data class SimpMusicLyrics(val id: String, val vote: Int)
@Serializable data class Line(
    val endTimeMs: String, val startTimeMs: String,
    val syllables: List<String>? = null, val words: String,
)
```

And the Room persistence entities (`:domain` `data/entities`):

```kotlin
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey(autoGenerate = false) val videoId: String,
    val error: Boolean, val lines: List<Line>?, val syncType: String?,
)
@Entity(tableName = "translated_lyrics")
data class TranslatedLyricsEntity(
    @PrimaryKey(autoGenerate = false) val videoId: String,
    val language: String = "en",
    val error: Boolean, val lines: List<Line>?, val syncType: String?,
)
```

> The `simpMusicLyrics` field is **not** persisted in `LyricsEntity` — it only lives on the in-memory
> domain `Lyrics`, populated by the repository so the UI can show the vote count / vote buttons for
> SimpMusic-sourced lyrics.

---

## 5. Sync types & the LRC formats

Three `syncType` values flow through the whole subsystem:

- **`UNSYNCED`** — plain text, every line `startTimeMs = "0"`, `endTimeMs = "0"`.
- **`LINE_SYNCED`** — standard LRC `[MM:SS.mm]text`, each line has a real `startTimeMs`.
- **`RICH_SYNCED`** — word-by-word: line still has `[MM:SS.mm]` line timing, and the `words` field
  holds inline `<MM:SS.mm>word <MM:SS.mm>word …` per-word timestamps.

LRC string shapes (produced by domain `ModelToEntity.kt` extensions on the round-trip back to LRC):

```
LINE_SYNCED  → "[MM:SS.mm] <line text>"          (Lyrics.toSyncedLrcString())
RICH_SYNCED  → "[MM:SS.mm] <MM:SS.mm>w <MM:SS.mm>w …"  (Lyrics.toRichSyncLrcString())
PLAIN        → join lines by "\n"                 (Lyrics.toPlainLrcString())
```

---

## 6. Key algorithms & flows

### 6.1 LRCLIB search → duration matching → parser dispatch (`SimpMusicLyricsClient.searchLrclibLyrics`)

```kotlin
val rs = lyricsService.searchLrclibLyrics(q_track, q_artist).body<List<LrclibObject>>()
val hit = if (duration != null)
              rs.find { abs(it.duration.toInt() - duration) <= 10 }   // within ±10 s of the song
          else rs.firstOrNull()
when {
    !hit?.syncedLyrics.isNullOrEmpty() -> parseSyncedLyrics(hit.syncedLyrics)   // prefer synced
    !hit?.plainLyrics.isNullOrEmpty()  -> parseUnsyncedLyrics(hit.plainLyrics)
    else -> null
}
```

**Duration matching rule:** pick the first hit whose `duration` (seconds, `Float`→`Int`) is within
**±10 seconds** of the requested duration; if `duration` is null, just take the first hit. This is the
"align lyrics to a videoId" heuristic — LRCLIB has no videoId, only artist/track/duration, so duration
is the disambiguator. **Prefer synced over plain.**

### 6.2 The LRC parsers (`parser/LrcTextParser.kt`)

All parsers are **top-level functions** returning `org.simpmusic.lyrics.domain.Lyrics`.

**`parseSyncedLyrics(data): Lyrics`** — standard LRC.
- Regex: `\[(\d{2}):(\d{2})\.(\d{2})\](.+)` (strict 2-digit minutes/seconds/centiseconds).
- `timeInMillis = min*60000 + sec*1000 + centi` (note: the 3rd group is treated as **milliseconds**
  directly here — i.e. `[01:02.50]` ⇒ `62050` ms; this is a known quirk, group3 is added raw).
- `content`: if the captured text is a single space `" "`, it becomes `" ♫"` (instrumental marker);
  then `removeRange(0,1)` strips the leading space LRC always has after the bracket. The result is
  passed through `decodeHtmlEntities` (domain extension).
- Output `syncType = "LINE_SYNCED"`, every `endTimeMs = "0"`, `syllables = emptyList()`.

**`parseRichSyncLyrics(data): Lyrics`** — RICH_SYNCED LRC (word-by-word).
- First **JSON-unescapes** the input (strips wrapping quotes, converts `\\`, `\n`, `\r`, `\t`).
- Filters out blank lines and any `[offset:` header line.
- Regex: `\[(\d{1,2}):(\d{2})\.(\d{2,3})\](.+)` (flexible: 1–2 digit minutes, 2–3 digit fractional).
- **Centi vs milli detection:** if the fractional group is 3 digits → milliseconds as-is;
  if 2 digits → `centiseconds * 10`. (`millisPart`).
- Keeps the per-word `<MM:SS.mm>` markup intact in `words` (trimStart only).
- Output `syncType = "RICH_SYNCED"`. Has `println` debug logging (first 3 failed matches + counts).

**`parseTtmlLyrics(data): Lyrics`** — BetterLyrics TTML.
- `pRegex = <p\s[^>]*begin="([^"]+)"[^>]*end="([^"]+)"[^>]*>([\s\S]*?)</p>` (uses `[\s\S]` instead of
  DOT_MATCHES_ALL to span newlines).
- `spanRegex = <span\s[^>]*begin="…"[^>]*end="…"[^>]*>(.*?)</span>`.
- For each `<p>`: if it contains timed `<span>`s → build `words` as `<MM:SS.mm>word <MM:SS.mm>word …`
  (rich), set `hasWordTiming = true`. If no spans → strip remaining tags, use plain text.
- Line timing comes from the `<p begin/end>`; word timing from each `<span begin>` via
  `formatMsToLrc(ms)` → `"MM:SS.cc"`.
- Final `syncType = if (hasWordTiming) "RICH_SYNCED" else "LINE_SYNCED"`.
- TTML time parsing (`parseTtmlTime`): supports `H:MM:SS.mmm`, `M:SS.mmm`, `SS.mmm`. Fractional digits
  normalized in `parseMillisPart` (1 digit → ×100, 2 → ×10, 3 → as-is).

**`parseUnsyncedLyrics(data): Lyrics`** — plain text.
- Splits on lines, every line `startTimeMs="0"`, `endTimeMs="0"`, `words = line` (no HTML decode),
  `syncType = "UNSYNCED"`.

> **Where each parser is invoked:**
> - `parseSyncedLyrics` / `parseUnsyncedLyrics`: inside `searchLrclibLyrics` **and** in
>   `Mapping.kt` (`LyricsResponse.toLyrics()`, `TranslatedLyricsResponse.toLyrics()`).
> - `parseRichSyncLyrics`: in `Mapping.kt` `LyricsResponse.toLyrics()` (when `richSyncLyrics` present).
> - `parseTtmlLyrics`: in `LyricsCanvasRepositoryImpl.getBetterLyrics` (TTML string → Lyrics).

### 6.3 SimpMusic `LyricsResponse` → domain `Lyrics` (`Mapping.kt`)

The DTO carries three lyric variants; the mapper picks the richest available:

```kotlin
internal fun LyricsResponse.toLyrics(): Lyrics? =
    ( richSyncLyrics?.takeIf { it.isNotEmpty() }?.let { parseRichSyncLyrics(it) }
        ?: syncedLyrics?.let { if (it.isNotBlank()) parseSyncedLyrics(it) else null }
        ?: plainLyric.takeIf { it.isNotBlank() }?.let { parseUnsyncedLyrics(it) }
    )?.toLyrics()    // org.simpmusic.lyrics.domain.Lyrics → domain Lyrics

internal fun TranslatedLyricsResponse.toLyrics(): Lyrics =
    parseSyncedLyrics(this.translatedLyric).toLyrics()
```

The inner `org.simpmusic.lyrics.domain.Lyrics.toLyrics()` (in `Mapping.kt`) copies `LyricsX.lines`
into domain `Line`s and sets `error`/`syncType`; if `.lyrics == null` it returns
`Lyrics(error = true, lines = null, syncType = null)`.

Then `LyricsCanvasRepositoryImpl.getSimpMusicLyrics` `.copy(simpMusicLyrics = SimpMusicLyrics(id, vote))`
to attach the votable id + score.

### 6.4 HMAC signing of writes (`:ktorExt` `Hmac` + `HmacUri`)

Writes (insert/vote) must be signed. The contract is in `:ktorExt`:

```kotlin
expect class Hmac(algorithm: String, secretKey: String) {
    fun getMacTimestampPair(uri: String): Pair<String, String>   // (hmac, timestamp)
    fun generateHmac(data: String): String
    fun validateHmac(data: String, hmac: String): Boolean
    fun isValidTimestamp(timestamp: String): Boolean
}
object HmacUri {
    const val BASE_HMAC_URI = "/v1"
    const val TRANSLATED_HMAC_URI = "/v1/translated"
    const val VOTE_HMAC_URI = "/v1/vote"
    const val VOTE_TRANSLATED_HMAC_URI = "/v1/translated/vote"
}
```

JVM/Android `actual` (`Hmac.jvm.kt`):
- Constructed with `Hmac("HmacSHA256", "simpmusic-lyrics")` (algorithm + shared secret key).
- `getMacTimestampPair(uri)`:
  - `timestamp = Instant.now().toEpochMilli().toString()`
  - `data = "$timestamp$uri"`  ← signs **timestamp concatenated with the path**, e.g. `"1718000000000/v1"`.
  - returns `generateHmac(data) to timestamp`.
- `generateHmac(data) = Base64.encode(Mac.doFinal(data.toByteArray()))` (HmacSHA256, Base64-standard).
- Server-side replay protection: `tokenTtl = 300000` (5 min); `isValidTimestamp` checks
  `(now - requestTime) < ttl`. The client sends `X-Timestamp` + `X-HMAC` headers (§3.1).

> **Critical:** the URI passed to `getMacTimestampPair` must match the endpoint path **without** the
> trailing-slash baseUrl semantics — it is `/v1`, `/v1/translated`, `/v1/vote`, `/v1/translated/vote`.
> The HMAC covers `timestamp + uri`, so any mismatch in the path string breaks signature validation.

### 6.5 Provider fallback chain (orchestration in `composeApp` `SharedViewModel`)

The *primary* provider is chosen by the user setting `DataStoreManager.lyricsProvider` (values:
`"simpmusic"`, `"lrclib"`, `"youtube"`, `"better_lyrics"`). `getLyricsFromFormat()` dispatches, and
each path falls back on failure:

```
lyricsProvider == SIMPMUSIC:
    getSimpMusicLyrics(videoId)
        success → updateLyrics + insertLyrics + getSimpMusicTranslatedLyrics
        fail & spotifyLyrics==TRUE → getSpotifyLyrics(query)
        fail otherwise → getLrclibLyrics → (on fail) getSavedLyrics (DB / AI)

lyricsProvider == LRCLIB:
    getLrclibLyrics → success → updateLyrics + insertLyrics + getAITranslationLyrics
                    → fail → getSavedLyrics

lyricsProvider == YOUTUBE:
    getYouTubeCaption(videoId, youtubeSubtitleLanguage)
        success → updateLyrics(base) (+ updateLyrics(translated) if YT supplied one,
                  else getAITranslationLyrics)
        fail → getSimpMusicLyrics(...)          ← falls back to SimpMusic

lyricsProvider == BETTER_LYRICS:
    getBetterLyrics → success → updateLyrics + insertLyrics + getAITranslationLyrics
                    → fail → getSimpMusicLyrics(...)
```

`LyricsProvider` enum (UI-side, `SharedViewModel`): `SIMPMUSIC, YOUTUBE, LRCLIB, BETTER_LYRICS,
SPOTIFY, AI, …`. The provider tag is stored alongside the lyrics (`LyricsData(lyrics, lyricsProvider)`)
so the UI knows whether to show SimpMusic vote buttons (only when `lyricsProvider == SIMPMUSIC` and the
`simpMusicLyrics.id` is present).

### 6.6 AI translation hook (cross-ref 10)

`LyricsCanvasRepository.getAITranslationLyrics(lyrics, targetLanguage)` → `aiClient.translateLyrics`:

```kotlin
suspend fun AiClient.translateLyrics(inputLyrics: Lyrics, targetLanguage: String): Result<Lyrics>
```

`AiClient` validates the result: it rejects the translation if **>80%** of translatable lines are
unchanged (`unchangedCount / translatableCount > 0.8`), where translatable = non-blank lines that are
not the `"♫"` instrumental marker. This guards against "same language / no-op" translations. The
repository wraps it in a `Flow<Resource<Lyrics>>` on `Dispatchers.IO`. See doc 10 for the AI service.

### 6.7 YouTube Transcript source (cross-ref scraper doc)

`YouTube.getYouTubeCaption(videoId, preferLang)` (in `:kotlinYtmusicScraper`):
1. `player(WEB, videoId)` → `YouTubeInitialPage`, read
   `captions.playerCaptionsTracklistRenderer.captionTracks.first().baseUrl` (strip `&fmt=srv3`).
2. Fetch base caption `Transcript`, and a translated one by appending `&tlang=$preferLang`
   (best-effort, null on failure).
3. Returns `Pair<Transcript, Transcript?>` (base, translated).

In `Mapping.kt`, `Transcript.toLyrics()`:
- Each cue → `Line(startTimeMs = (start * 1000).toInt(), words = content stripped of <…> tags)`.
- Sorted by `startTimeMs`, `syncType = "LINE_SYNCED"`.

### 6.8 Contribution / insert flow (`LyricsCanvasRepositoryImpl.insertSimpMusicLyrics`)

Builds a `LyricsBody` from the playing `Track`:
- `syncedLyrics`: if `syncType == "LINE_SYNCED"` → `lyrics.toSyncedLrcString()`; if `"RICH_SYNCED"` →
  `lyrics.toSyncedLyrics().toSyncedLrcString()` (strip word timing first); else null.
- `richSyncLyrics`: only if `"RICH_SYNCED"` → `lyrics.toRichSyncLrcString()`.
- `plainLyric = lyrics.toPlainLrcString() ?: ""`.
- `trackType`: `"SONG"` if the first thumbnail is square (`width == height && width > 0`) else `"VIDEO"`.
- `contributor`/`contributorEmail` read from `DataStoreManager`.
- Emits `Resource.Error("Lyrics are empty")` if `lyrics.lines.isNullOrEmpty()`.

Translated insert (`insertSimpMusicTranslatedLyrics`) requires non-empty lines, a non-null
`toSyncedLrcString()`, and `language.length == 2`.

---

## 7. The `LyricsCanvasRepository` interface (domain) — full surface

`com.maxrave.domain.repository.LyricsCanvasRepository` is the only seam `composeApp` sees. (It also
covers Spotify Canvas — out of scope here, see 08.) Lyrics-relevant methods:

```kotlin
fun getSavedLyrics(videoId): Flow<LyricsEntity?>
suspend fun insertLyrics(lyricsEntity)
suspend fun insertTranslatedLyrics(translatedLyrics)
fun getSavedTranslatedLyrics(videoId, language): Flow<TranslatedLyricsEntity?>
suspend fun removeTranslatedLyrics(videoId, language)

fun getYouTubeCaption(preferLang, videoId): Flow<Resource<Pair<Lyrics, Lyrics?>>>
fun getSpotifyLyrics(dataStoreManager, query, duration): Flow<Resource<Lyrics>>
fun getLrclibLyricsData(sartist, strack, duration): Flow<Resource<Lyrics>>
fun getBetterLyrics(artist, track, duration): Flow<Resource<Lyrics>>
fun getAITranslationLyrics(lyrics, targetLanguage): Flow<Resource<Lyrics>>

fun getSimpMusicLyrics(videoId): Flow<Resource<Lyrics>>
fun getSimpMusicTranslatedLyrics(videoId, language): Flow<Resource<Lyrics>>
fun voteSimpMusicLyrics(lyricsId, upvote): Flow<Resource<String>>            // emits the lyric id
fun voteSimpMusicTranslatedLyrics(translatedLyricsId, upvote): Flow<Resource<String>>
fun insertSimpMusicLyrics(dataStoreManager, track, duration, lyrics): Flow<Resource<String>>
fun insertSimpMusicTranslatedLyrics(dataStoreManager, track, translatedLyrics, language): Flow<Resource<String>>
```

All implementations wrap calls in `flow { … }.flowOn(Dispatchers.IO)` and emit
`Resource.Success`/`Resource.Error`. The query-cleanup regex (applied to artist/track before LRCLIB /
BetterLyrics / Spotify search) strips feat./ft./localized "with" tokens and connector words
(` và | & | и | e | und |, |和| dan`), parentheses, and dots — to maximize match rate.

---

## 8. Query normalization (the string matcher)

Before hitting LRCLIB / BetterLyrics / Spotify, the data layer scrubs artist & track strings with a
fixed regex pipeline (multilingual feat/connector stripping):

```kotlin
str.replace(Regex("\\((feat\\.|ft.|cùng với|con|mukana|com|avec|合作音乐人: ) "), " ")
   .replace(Regex("( và | & | и | e | und |, |和| dan)"), " ")
   .replace("  ", " ")
   .replace(Regex("([()])"), "")
   .replace(".", " ")
   .replace("  ", " ")          // (Canvas/Spotify variant also collapses doubles again)
```

This is the "string-matcher" the prompt refers to; combined with the **±10 s duration window** in
LRCLIB and Spotify's `< 1 ms` duration find (Spotify path), it aligns provider results to the
currently-playing videoId.

---

## 9. Platform variations

The module is `commonMain`-only; platform variance is **inherited** from `:ktorExt`:

| Concern | Android / JVM | iOS |
|---|---|---|
| HTTP engine (`getEngine()`) | `OkHttp` | `Darwin` |
| `Hmac` actual | `javax.crypto.Mac` + `java.util.Base64` (`Hmac.jvm.kt`/`.android.kt`) | `Hmac.ios.kt` (CryptoKit/CommonCrypto) |
| Brotli encoder (`createBrotliEncoder()`) | JVM/Android brotli impl | iOS impl |

iOS targets are declared (`iosArm64`, `iosSimulatorArm64`, framework `lyricsServiceKit`) but the app
ships Android + Desktop; iOS is build-target-only.

---

## 10. Build wiring (`core/service/lyricsService/build.gradle.kts`)

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)                       // org.jetbrains.kotlin.multiplatform
    alias(libs.plugins.android.kotlin.multiplatform.library)       // com.android.kotlin.multiplatform.library
    alias(libs.plugins.android.lint)                               // com.android.lint
    alias(libs.plugins.kotlin.serialization)                       // kotlin.plugin.serialization
}
kotlin {
    android { namespace = "org.simpmusic.lyrics"; compileSdk = 37; minSdk = 26 }
    iosArm64 { binaries.framework { baseName = "lyricsServiceKit" } }
    iosSimulatorArm64 { binaries.framework { baseName = "lyricsServiceKit" } }
    jvm {}
    sourceSets.commonMain.dependencies {
        implementation(libs.kotlin.stdlib)
        implementation(projects.domain)        // domain Lyrics? (actually only for shared types) 
        implementation(projects.common)        // Logger
        implementation(projects.ktorExt)       // getEngine, Hmac, brotli
        implementation(libs.kotlinx.datetime)
        implementation(libs.ktor.client.encoding)
        implementation(libs.ktor.client.content.negotiation)
        implementation(libs.ktor.serialization.kotlinx.json)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.kotlin.reflect)
    }
}
tasks.withType<CompileArtProfileTask> { enabled = false }          // disable baseline art profile
```

- No KSP, no Room here (Room entities live in `:domain`).
- `decodeHtmlEntities` is a **`:domain` extension** (`com.maxrave.domain.extension.decodeHtmlEntities`)
  used by `parseSyncedLyrics` — hence the `projects.domain` dependency.
- `Logger` is `com.maxrave.logger.Logger` from `:common`.

### DI (Koin) — `:data` `DatabaseModule.kt`

```kotlin
single(createdAtStart = true) { AiClient() }
single(createdAtStart = true) { SimpMusicLyricsClient() }
// LyricsCanvasRepositoryImpl(localDataSource, youTube, spotify, simpMusicLyrics, aiClient)
```

`SimpMusicLyricsClient` is a Koin singleton with **no constructor args** (it self-constructs
`SimpMusicLyrics()` + `Hmac`). The repository impl is bound to the `LyricsCanvasRepository` interface.

---

## 11. Gotchas & "do not forget"

1. **`getLyrics` returns a `List`** — the SimpMusic API can return multiple candidate lyrics per
   videoId. Callers take `firstOrNull()` and treat empty list as "no lyrics found".
2. **HMAC pair order is `(hmac, timestamp)`** — `.first` is the HMAC, `.second` is the timestamp.
   Swapping them sends a valid-looking but wrong `X-HMAC`/`X-Timestamp`.
3. **HMAC signs `"$timestamp$uri"`** with `uri ∈ {"/v1","/v1/translated","/v1/vote","/v1/translated/vote"}`.
   The secret is `"simpmusic-lyrics"`, algorithm `HmacSHA256`, Base64 standard encoding. Server TTL 5 min.
4. **429 is sticky** — a 429 sets `tooManyRequest = true` and blocks future `insertLyrics`. Only a
   subsequent non-429 response clears it. There is no timer/auto-reset in the client.
5. **"Already inserting" guard is per-videoId** — concurrent inserts for the same videoId are rejected,
   but the flag is never reset to `false` after completion in the read code (it stays `videoId to true`);
   a *different* videoId resets it on the next insert. Reproduce as-is unless intentionally fixing.
6. **`parseSyncedLyrics` adds the centisecond group as raw milliseconds** (`milliseconds` variable),
   while `parseRichSyncLyrics`/`parseTtmlLyrics` correctly scale 2-digit → ×10. This is an existing
   inconsistency in the standard LRC path — replicate exactly to match behavior.
7. **`removeRange(0,1)` in `parseSyncedLyrics`** assumes LRC always has a leading space after `]`.
   The `" "`→`" ♫"` substitution exists so a blank instrumental line survives the strip and renders as ♫.
8. **BetterLyrics returns TTML, not parsed lyrics** — `searchBetterLyrics` returns the raw `ttml`
   string; the parse (`parseTtmlLyrics`) happens in the data layer. An empty/blank TTML must be treated
   as "no lyrics".
9. **LRCLIB/boidu.dev responses are NOT `BaseResponse`-wrapped** — only `api-lyrics.simpmusic.org`
   calls go through `bodyOrThrow`. Don't accidentally unwrap LRCLIB through the envelope.
10. **`syncedLyrics` for inserts derives from `syncType`** — RICH must be down-converted via
    `toSyncedLyrics()` before `toSyncedLrcString()`, otherwise the word-timing tags leak into the
    LINE_SYNCED field.
11. **Translations require 2-letter language codes** — enforced at both `getTranslatedLyrics` and
    `insertTranslatedLyrics`; also at `insertSimpMusicTranslatedLyrics`.
12. **AI translation rejects >80% unchanged lines** — guards against same-language no-ops.
13. **`simpMusicLyrics` (id+vote) is in-memory only**, attached by the repository via `.copy(...)`; it
    is NOT a column on `LyricsEntity`. Vote UI depends on it being non-null + provider == SIMPMUSIC.
14. Setting `SimpMusicLyrics.proxy` **recreates the whole HttpClient** (closes old one). Don't expect
    the proxy to apply to in-flight requests.

---

## 12. Reconstruction checklist (ordered)

1. **Create the Gradle module** `core/service/lyricsService` with the 4 plugins
   (kotlin.multiplatform, android.kotlin.multiplatform.library, android.lint, kotlin.serialization),
   namespace `org.simpmusic.lyrics`, `compileSdk=37`, `minSdk=26`, targets `android/jvm/iosArm64/
   iosSimulatorArm64` (framework `lyricsServiceKit`), and the deps in §10. Add `:lyricsService` to
   `settings.gradle.kts` and as a dependency of `:data`.
2. **Define the parser output model** `org.simpmusic.lyrics.domain.Lyrics` (Lyrics → LyricsX → Line,
   all `@Serializable`, time fields as Strings).
3. **Define the DTOs** (`models/request`: LyricsBody, TranslatedLyricsBody, VoteBody;
   `models/response`: BaseResponse<T>, ErrorResponse, LyricsResponse, TranslatedLyricsResponse,
   LrclibObject, BetterLyricsResponse) exactly per §4.
4. **Write the parsers** (`parser/LrcTextParser.kt`): `parseSyncedLyrics`, `parseRichSyncLyrics`,
   `parseTtmlLyrics` (+ private `parseTtmlTime`, `parseMillisPart`, `formatMsToLrc`),
   `parseUnsyncedLyrics`. Match the regexes and millisecond-scaling rules in §6.2 precisely.
   `parseSyncedLyrics` uses `decodeHtmlEntities` from `:domain`.
5. **Implement `SimpMusicLyrics`** (the raw client) with the exact `HttpClient` config (§3.1):
   `getEngine()`, no expectSuccess, HttpCache, HttpSend(100), AcceptAllCookiesStorage,
   ContentNegotiation(lenient/ignoreUnknownKeys/explicitNulls=false/encodeDefaults=true),
   ContentEncoding(brotli 1.0/gzip 0.9/deflate 0.8), defaultRequest url `…/v1`, proxy setter recreate.
   Add the 8 endpoint functions (reads, signed writes, LRCLIB, BetterLyrics) with the correct paths,
   headers (`buildDefaultHeaders`), and query params (LRCLIB `q="$artist $track"`; BetterLyrics
   `s/a/d`).
6. **Ensure `:ktorExt` provides** `Hmac(algorithm, secretKey)` + `HmacUri` constants (`/v1`,
   `/v1/translated`, `/v1/vote`, `/v1/translated/vote`) and `getMacTimestampPair` returning
   `(hmac, timestamp)` signing `"$timestamp$uri"` with HmacSHA256/Base64; plus `getEngine()` and
   `brotli()`.
7. **Implement `SimpMusicLyricsClient`** (facade): construct `Hmac("HmacSHA256","simpmusic-lyrics")`
   and `SimpMusicLyrics()`. Add `getLyrics`/`getTranslatedLyrics`/`insertLyrics`/
   `insertTranslatedLyrics`/`voteLyrics`/`voteTranslatedLyrics`/`searchLrclibLyrics`/
   `searchBetterLyrics` with the guards (429 sticky, already-inserting, 2-letter language),
   `bodyOrThrow<T>()` envelope unwrap, and the LRCLIB ±10 s duration match + parser dispatch (§6.1).
8. **In `:domain`** add models `Lyrics`/`Line`/`SimpMusicLyrics`, Room `LyricsEntity`/
   `TranslatedLyricsEntity`, the `LyricsCanvasRepository` interface (§7), and the LRC string utils
   (`toSyncedLrcString`, `toRichSyncLrcString`, `toSyncedLyrics`, `toPlainLrcString`) in
   `utils/ModelToEntity.kt`.
9. **In `:data`** write the mappers in `Mapping.kt`
   (`org.simpmusic.lyrics.domain.Lyrics.toLyrics`, `LyricsResponse.toLyrics`,
   `TranslatedLyricsResponse.toLyrics`, `Transcript.toLyrics`) and implement
   `LyricsCanvasRepositoryImpl(localDataSource, youTube, spotify, simpMusicLyrics, aiClient)` —
   every method wrapped in `flow{…}.flowOn(IO)` emitting `Resource`; `getBetterLyrics` calls
   `parseTtmlLyrics`; `getSimpMusicLyrics` attaches `simpMusicLyrics=SimpMusicLyrics(id,vote)`; the
   query-normalization regex pipeline (§8) applied before LRCLIB/BetterLyrics/Spotify.
10. **Wire Koin** in `:data` `DatabaseModule.kt`: `single { SimpMusicLyricsClient() }`,
    `single { AiClient() }`, and bind `LyricsCanvasRepositoryImpl` → `LyricsCanvasRepository`.
11. **In `composeApp` `SharedViewModel`** implement the provider dispatch `getLyricsFromFormat` +
    per-provider fallback chain (§6.5), the `LyricsProvider` enum, vote state, and the AI translation
    fan-out (`getAITranslationLyrics`). Read the active provider from
    `DataStoreManager.lyricsProvider` (values `simpmusic/lrclib/youtube/better_lyrics`).
12. **Verify** against the SimpMusic API (`api-lyrics.simpmusic.org/v1/{videoId}`): a successful read
    returns `BaseResponse<List<LyricsResponse>>`; a signed insert returns
    `BaseResponse<LyricsResponse>` with a real `id` usable for voting.
