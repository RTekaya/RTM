# 22 — Wear OS Companion App

Module: `:wearApp` (`wearApp/`, namespace `com.maxrave.simpmusic.wear`). A **standalone Android module** (`com.android.application`) that runs on the watch and acts as a **remote control** for the phone’s player. It is NOT the full app — it mirrors now-playing state and sends control commands back to the phone over the Wearable API. ~395 LOC total.

Deps: `wear-compose-material/foundation/navigation`, `wear`, `play-services-wearable`, `coroutines-play-services`, `activity-compose`, `coil-compose` (artwork), lifecycle-compose. Uses **Wear Compose** (not Material3-multiplatform — Wear has its own Material).

---

## 1. The phone↔watch protocol (`WearConstants.kt`)
Duplicated on both sides (phone copy in `androidApp/.../wear/WearConstants.kt`, `20-android-app.md`). Must be byte-identical.
```kotlin
object WearConstants {
    const val PATH_MEDIA_STATE = "/simpmusic/media/state"   // phone → watch (DataClient)
    const val CMD_TOGGLE = "/simpmusic/cmd/toggle"          // watch → phone (MessageClient)
    const val CMD_PLAY   = "/simpmusic/cmd/play"
    const val CMD_PAUSE  = "/simpmusic/cmd/pause"
    const val CMD_NEXT   = "/simpmusic/cmd/next"
    const val CMD_PREV   = "/simpmusic/cmd/prev"
    const val CMD_SEEK   = "/simpmusic/cmd/seek"
    // state keys:
    const val KEY_TITLE; KEY_ARTIST; KEY_ARTWORK; KEY_IS_PLAYING;
    const val KEY_POSITION; KEY_DURATION; KEY_SHUFFLE; KEY_REPEAT; KEY_TS
}
```
- **State** (title/artist/artwork/isPlaying/position/duration/shuffle/repeat/timestamp) flows **phone → watch** via the **DataClient** at path `PATH_MEDIA_STATE`.
- **Commands** flow **watch → phone** via the **MessageClient** at the `CMD_*` paths (`CMD_SEEK` carries the position as a `ByteArray`).

---

## 2. Components

### `WearApplication` (37) — `mediaState` holder
Holds the current `WearMediaState` as a `StateFlow` (the watch-side mirror of the phone’s now-playing). Updated by `WearListenerService`.

### `WearListenerService` (51) — receives state from phone
`: WearableListenerService`. `onDataChanged(DataEventBuffer)` → for the item whose `uri.path == PATH_MEDIA_STATE`, decode the `KEY_*` fields into a `WearMediaState` and push it into `WearApplication.mediaState`. Registered in the manifest with the Wearable data/message intent-filter.

### `WearMediaViewModel` (45) — sends commands to phone
`: AndroidViewModel`. Uses `Wearable.getMessageClient(application)`. Exposes `mediaState: StateFlow<WearMediaState>` (from the app) and:
```kotlin
fun togglePlayPause() = sendCommand(CMD_TOGGLE)
fun next()           = sendCommand(CMD_NEXT)
fun previous()       = sendCommand(CMD_PREV)
fun seekTo(ms)       = sendCommand(CMD_SEEK, ms-as-bytes)
private fun sendCommand(path, data) {
    // resolve connected nodes, then messageClient.sendMessage(node.id, path, data).await()
}
```

### `MediaControlScreen` / `WearApp` (222) — the Wear Compose UI
`WearApp(viewModel)` → `MediaControlScreen(...)`: a watch-shaped UI with **Wear Compose Material** — artwork (Coil), title/artist (marquee/ellipsize), a `CircularProgressIndicator` for position, and `Button`s for prev / play-pause / next (and seek). Renders from `mediaState`; taps call the VM commands.

### `WearMainActivity` (19)
`ComponentActivity` → `setContent { WearApp(viewModel) }`.

---

## 3. Manifest
- `<uses-feature android:name="android.hardware.type.watch"/>`.
- `WearMainActivity` with the launcher intent-filter.
- `WearListenerService` with the Wearable `DATA_CHANGED`/`MESSAGE_RECEIVED` intent-filter (so the OS routes phone messages to it).
- Standalone-capable (own app id suffix); pairs with the phone app via the same application id family.

---

## 4. End-to-end flow
1. Phone plays a song → `WearBridgeManager` (phone, `20-android-app.md`) serializes now-playing into a DataItem at `PATH_MEDIA_STATE` → DataClient syncs to watch.
2. Watch `WearListenerService.onDataChanged` decodes → `WearApplication.mediaState` updates → `MediaControlScreen` recomposes.
3. User taps **next** on the watch → `WearMediaViewModel.next()` → `MessageClient.sendMessage(node, CMD_NEXT)` → phone `WearCommandListenerService.onMessageReceived` (`20`) → applies to the player → new state pushed back (loop).

---

## 5. Gotchas
- `WearConstants` **must match** the phone copy exactly (paths + keys). Drift silently breaks sync.
- State = **DataClient** (latched, last-value), commands = **MessageClient** (fire-and-forget) — don’t swap them; commands shouldn’t persist, state should latch for late-joining watches.
- Resolve connected nodes before `sendMessage`; handle "no node"/phone-app-not-installed gracefully.
- Keep artwork small (watch bandwidth) — send a URL or a downscaled bitmap, not full-res.
- Wear uses its **own** Material (`androidx.wear.compose`), not the app’s Material3-expressive theme; the watch UI is a separate, minimal codebase.

---

## 6. Reconstruction checklist
1. Create `:wearApp` (`com.android.application`, watch namespace) with wear-compose + `play-services-wearable` + coroutines-play-services + coil.
2. Add `WearConstants` identical to the phone’s.
3. `WearApplication` (mediaState StateFlow) + `WearListenerService` (decode `PATH_MEDIA_STATE` → mediaState).
4. `WearMediaViewModel` (MessageClient send for `CMD_*`, node resolution).
5. `MediaControlScreen`/`WearApp` (Wear Compose Material UI: artwork, title/artist, progress, prev/play-pause/next/seek).
6. `WearMainActivity` + manifest (watch feature, launcher, listener-service intent-filter).
7. On the **phone** side ensure `WearBridgeManager` pushes state + `WearCommandListenerService` applies commands (`20-android-app.md`).
8. **Verify** via diagnostics; manually pair watch+phone: play on phone → watch mirrors; tap next on watch → phone skips.

### Cross-references
- `20-android-app.md` — phone-side bridge (`WearBridgeManager`, `WearCommandListenerService`, shared `WearConstants`).
- `12-media-android.md` — the player the commands ultimately drive.
- `04-build-and-tooling.md` — `:wearApp` build/packaging (separate APK).
