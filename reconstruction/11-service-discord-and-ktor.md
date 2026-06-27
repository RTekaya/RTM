# 11 — Service: Discord Rich Presence (Kizzy) + Ktor Extensions

Two small but load-bearing service modules:

| Module | Path | Package | Role |
|---|---|---|---|
| `:kizzy` | `core/service/kizzy` | `com.my.kizzy` | Discord Rich Presence over the Discord Gateway WebSocket |
| `:ktorExt` | `core/service/ktorExt` | `com.maxrave.ktorext` | Shared HTTP engine + HMAC signing + Brotli encoding (expect/actual) used by other services |

`:kizzy` depends on `:common`, `:domain`, `:ktorExt`, and Ktor (websockets, content-negotiation, json + protobuf, encoding, logging). `:ktorExt` depends only on Ktor (`api ktor-client-core` + `api ktor-client-cio`) and per-platform engines.

---

## PART A — `:kizzy` (Discord Rich Presence)

### A1. Purpose
Show "Listening to … on SimpMusic" rich presence on the user’s Discord profile. The user logs in once (captures a Discord **user token**), and the player handler pushes the now-playing song to Discord as a presence activity. Adapted from the open-source **Kizzy** project (and Zion Huang’s modifications).

### A2. Public API (top to bottom)

#### `DiscordRPC(token)` — the SimpMusic-facing facade (extends `KizzyRPC`)
```kotlin
class DiscordRPC(token: String) : KizzyRPC(token) {
    suspend fun updateSong(
        currentPlaybackTimeMillis: Long,
        durationMillis: Long,
        playbackSpeed: Float = 1.0f,
        song: SongEntity,
    ): Result<Unit>
}
```
`updateSong` computes elapsed/remaining from `currentPlaybackTime`, `duration`, and `playbackSpeed`, then calls `setActivity` with:
- `name = "SimpMusic"`, `type = LISTENING`, `details = song.title`, `state = song.artistName.joinToString(", ")`.
- `largeImage = RpcImage.ExternalImage(song.thumbnails)`, `smallImage = ExternalImage(APP_ICON)`, `largeText = albumName`, `smallText = first artist`.
- Two buttons: **"Listen on SimpMusic"** → `https://simpmusic.org/app/watch?v=<videoId>`, **"Visit SimpMusic"** → the GitHub repo.
- `startTime = now - elapsed/speed`, `endTime = now + remaining/speed` (progress bar in Discord).
- Constants: `APPLICATION_ID = "1271273225120125040"`, `APP_ICON` = an Appwrite-hosted PNG URL.

#### `KizzyRPC(token, os, browser, device, userAgent, superPropertiesBase64?)`
- `setActivity(name, state, stateUrl?, details, detailsUrl?, largeImage?, smallImage?, largeText?, smallText?, buttons?, startTime?, endTime?, type=LISTENING, statusDisplayType=NAME, streamUrl?, applicationId?, status="online", since?)` — builds a `Presence(activities=[Activity(...)], afk=true, since, status)` and sends it. Resolves external (non-Discord) image URLs via `fetchExternalAsset(...)` when `applicationId` is present. Buttons are split into `Activity.buttons` (labels) + `Metadata.buttonUrls`.
- `close()` — sends an **empty** activity list (clears presence). `closeRPC()` — closes the socket. `isRpcRunning()`.
- `enum Type { PLAYING(0), STREAMING(1), LISTENING(2), WATCHING(3), COMPETING(5) }`
- `enum StatusDisplayType { NAME(0), STATE(1), DETAILS(2) }`
- `companion getUserInfo(token): Result<UserInfo>` — GETs `https://discord.com/api/v9/users/@me` with `Authorization: token`, decodes `MeResponse` → `UserInfo(username, username, globalName ?: username, avatar)`. Used by the login screen to confirm the token & show the avatar.

#### `RpcImage` (sealed) + `ExternalAssets`
- `RpcImage.ExternalImage(url)` and Discord-asset variants; `resolveImage(resolveExternal)` turns an arbitrary image URL into a Discord `mp:external/...` asset id via `fetchExternalAsset`.

### A3. The Gateway WebSocket protocol — `DiscordWebSocket`
This is the heart of the module; reproduce the state machine exactly.

```kotlin
open class DiscordWebSocket(token, os="Android", browser="Discord Android", device="Generic Android Device") : CoroutineScope
```
- Gateway URL: `wss://gateway.discord.gg/?v=9&encoding=json`. Ktor `HttpClient { install(WebSockets) }`. `Json { ignoreUnknownKeys=true; encodeDefaults=true }`.
- Connect headers: `User-Agent: Discord-Android/314013;RNA`, `Accept-Language: en-US`, `Cache-Control: no-cache`, `Pragma: no-cache`.
- **Opcodes** (`OpCode` enum, custom `OpCodesSerializer`): `DISPATCH`, `HEARTBEAT`, `RECONNECT`, `INVALID_SESSION`, `HELLO`, `IDENTIFY`, `PRESENCE_UPDATE`, `RESUME`.
- **Flow**:
  1. Connect → collect `incoming` frames → `onMessage(Payload)`.
  2. Track `sequence` from `payload.s`. Dispatch by `op`:
     - **HELLO** → if `sequence>0 && sessionId != null` send **RESUME** else send **IDENTIFY**; read `heartbeat_interval`; start heartbeat loop.
     - **DISPATCH**: on `"READY"` store `sessionId` + `resumeGatewayUrl (+ "/?v=9&encoding=json")`, mark connected; on `"RESUMED"` log.
     - **HEARTBEAT** (op 1 request) → send heartbeat immediately.
     - **RECONNECT** → close with code 4000 (triggers immediate resume).
     - **INVALID_SESSION** → wait 150 ms, re-IDENTIFY.
  3. **Heartbeat job**: `while(isActive){ send(HEARTBEAT, seq==0?"null":seq); delay(interval) }`.
  4. **IDENTIFY payload**: `token.toIdentifyPayload(os, browser, device)` (see `Identify.kt`).
  5. **RESUME payload**: `Resume(seq, sessionId, token)`.
  6. **PRESENCE_UPDATE**: `sendActivity(presence)` — busy-waits (`delay(10ms)`) until `isSocketConnectedToAccount()`, then sends.
- **Reconnection/backoff**: close code `4000` ⇒ reconnect after 200 ms (resume); otherwise exponential backoff `1s → ×2 → cap 60s` (`scheduleReconnection`). On error, schedule reconnection.
- IDENTIFY payloads are redacted in logs.

### A4. Gateway entity models (in `gateway/entities/**`)
- `Payload(op: OpCode, d: JsonElement?, s: Int?, t: String?)`, `Heartbeat(heartbeatInterval: Long)`, `Identify`, `Resume(seq, sessionId, token)`, `Ready(sessionId, resumeGatewayUrl, …)`, `MeResponse(username, globalName, avatar, …)`.
- `presence/`: `Presence(activities, afk, since, status)`, `Activity(name, state, stateUrl, details, detailsUrl, type, statusDisplayType, timestamps, assets, buttons, metadata, applicationId, url)`, `Assets(largeImage, smallImage, largeText, smallText)`, `Timestamps(start, end)`, `Metadata(buttonUrls)`.

### A5. Login & consumption
- **Login**: `DiscordLoginScreen.kt` (composeApp) — a WebView flow that captures the Discord user token. `KizzyRPC.getUserInfo` validates it and shows the username/avatar. Token persisted via `DataStoreManager.setDiscordToken` (key `discordToken`).
- **Settings**: `SettingsViewModel` + `ui/component/ModalBottomSheet.kt` expose enable/disable + login/logout.
- **Player push**: `DiscordRPC.updateSong(...)` is called from the media handlers — `MediaServiceHandlerImpl` (Android) and `JvmMediaPlayerHandlerImpl` (Desktop) — on track/position change. (See `12-media-android.md` / `13-media-desktop.md`.)

### A6. Gotchas
- It uses a **user token**, not a bot token (against Discord ToS technically — it’s a power-user feature; keep it opt-in and clearly labeled).
- Must busy-wait for `READY` before the first presence send.
- `applicationId` is only attached when buttons are present (Discord requirement for button rendering).
- Heartbeat must keep running or Discord drops the socket; cancel it on every reconnect to avoid duplicates.

---

## PART B — `:ktorExt` (shared HTTP / crypto / encoding)

A `kotlin-multiplatform` library with `commonMain` + `androidMain` + `jvmMain` + `iosMain`/`iosArm64`/`iosX64`/`iosSimulatorArm64` actuals. It exists so every service shares one engine + Brotli + HMAC implementation.

### B1. `getEngine()` — platform HTTP engine (`Engine.kt`)
```kotlin
expect fun getEngine(): HttpClientEngineFactory<HttpClientEngineConfig>
```
Actuals: **android** → OkHttp, **jvm** → OkHttp (`Engine.jvm.kt`), **ios** → Darwin (`Engine.ios.kt` + arch variants). Services build their `HttpClient(getEngine()) { … }` from this so the engine is uniform.

### B2. `Hmac` — request signing (`crypto/Hmac.kt`)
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
- Actuals use `commons-codec` (JVM/Android) / platform crypto (iOS) — algorithm typically `HmacSHA256`. `getMacTimestampPair` produces a timestamped signature for a URI path.
- **Sole consumer:** `SimpMusicLyricsClient` (`:lyricsService`) signs its insert/vote calls to `api-lyrics.simpmusic.org` so only the official app can write lyrics. See `09-service-lyrics.md`.

### B3. Brotli encoding (`encoding/BrotliEncoder.kt`)
```kotlin
expect fun createBrotliEncoder(): ContentEncoder
fun ContentEncodingConfig.brotli(quality: Float? = null) { customEncoder(createBrotliEncoder(), quality) }
```
- Adds a `br` content-encoder to Ktor’s `ContentEncoding` plugin. Actuals use `org.brotli:dec` (JVM/Android). Used by the YTMusic scraper / others to accept Brotli-compressed responses (YouTube serves `br`).

### B4. Reconstruction checklist (both modules)

**`:ktorExt`**
1. Create KMP lib `com.maxrave.ktorext` with `api ktor-client-core` + `api ktor-client-cio`, `implementation ktor-client-encoding`; per-target engines (okhttp android/jvm, darwin ios) + `brotli.dec` on jvm/android.
2. `expect fun getEngine()` + actuals (OkHttp / Darwin).
3. `expect class Hmac(...)` with the four methods + `HmacUri` constants; actuals via `commons-codec`/platform crypto.
4. `createBrotliEncoder()` + the `ContentEncodingConfig.brotli` extension.

**`:kizzy`**
5. Create `com.my.kizzy` KMP lib depending on `:common`, `:domain`, `:ktorExt`, Ktor websockets/content-negotiation/json/protobuf/logging/encoding.
6. Implement `OpCode` (+ serializer), all `gateway/entities/**` + `presence/**` models.
7. Implement `DiscordWebSocket` exactly per A3 (connect/identify/resume/heartbeat/reconnect state machine, opcode dispatch).
8. Implement `KizzyRPC` (`setActivity`, `close`, `getUserInfo`) + `RpcImage`/`ExternalAssets` (`fetchExternalAsset`).
9. Implement `DiscordRPC.updateSong` with the SimpMusic constants/buttons and progress timestamps.
10. composeApp: `DiscordLoginScreen` (token capture + `getUserInfo`), `DataStoreManager.discordToken`, Settings toggle; call `DiscordRPC.updateSong` from the media handlers.
11. **Verify** via diagnostics (no build). Manual: log in with a token → start playback → presence appears in Discord with artwork, buttons, and a progress bar.

### Cross-references
- `09-service-lyrics.md` — the only `Hmac` consumer (`SimpMusicLyricsClient`).
- `12-media-android.md` / `13-media-desktop.md` — where `DiscordRPC.updateSong` is called.
- `07-service-ytmusic.md` — uses `getEngine()` + Brotli.
- `02-settings-and-preferences.md` — `discordToken` key + Discord settings.
