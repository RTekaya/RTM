# 20 — Android App (entry, manifest, widget, Android Auto, Wear bridge, backup)

Module: `:androidApp` (`androidApp/`, package `com.maxrave.simpmusic`). The Android entry point; depends on `:composeApp` + `:data` + `:media3`. Plain Android (`src/main/java`, `com.android.application`).

---

## 1. `SimpMusicApplication` (Application)
`onCreate`:
1. **`startKoin { androidLogger(DEBUG); androidContext(this); loadAllModules(); loadKoinModules(viewModelModule) }`** — brings up the whole graph (`18-di-koin.md`).
2. **WorkManager** manual init: `Configuration.Builder()…`, `WorkManager.initialize(this, workConfig)`.
3. **AutoBackupScheduler** created with the (Koin) `DataStoreManager` and started (schedules periodic backup work).
4. **Crashlytics**: `configCrashlytics(...)` — real Sentry in **Full** builds (`:crashlytics`), no-op in **FOSS** (`:crashlytics-empty`). Build-variant-selected (`04-build-and-tooling.md`).

---

## 2. `MainActivity` (`AppCompatActivity`)
- `enableEdgeToEdge(...)` + `setContent { App(...) }` (the shared `commonMain` root).
- **Koin VM reload**: `unloadKoinModules(viewModelModule)` → `loadKoinModules(viewModelModule)` on create, and unloads on destroy — VMs are activity-scoped, the rest is process-wide.
- **Media service binding**: binds `SimpleMediaService` via a `ServiceConnection` (`bindService`/`unbindService`) to get the `MusicBinder` (sets the session’s `PendingIntent` to this activity).
- **Intent handling**: `onNewIntent` + initial intent → resolve share/deep-link/search intents (`VIEW`, `MEDIA_PLAY_FROM_SEARCH`, NFC `NDEF_DISCOVERED`) → `SharedViewModel.intent` → navigate (`17-navigation.md`).
- **Permissions**: `EasyPermissions.requestPermissions(...)` for `POST_NOTIFICATIONS` / media access.
- Splash screen, immersive/PiP hooks (the `expect` actuals in `19-platform-abstraction.md`).

---

## 3. AndroidManifest highlights (must reproduce)
**Permissions**: `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `READ_MEDIA_AUDIO`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `WRITE_EXTERNAL_STORAGE`.

**`<queries>`**: `android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` (equalizer), `androidx.media3.session.MediaSessionService`, self-package.

**`MainActivity`** intent-filters: `MAIN`/`LAUNCHER` (+ `APP_MUSIC`, `MUSIC_PLAYER`), plus several `VIEW`/`MEDIA_PLAY_FROM_SEARCH`/NFC `autoVerify` filters for deep links (YouTube/Spotify/SimpMusic URLs).

**Services / receivers**:
```xml
<service android:name="com.maxrave.media3.service.SimpleMediaService"
         android:foregroundServiceType="mediaPlayback" android:exported="true">
  <intent-filter>
    <action android:name="androidx.media3.session.MediaSessionService"/>
    <action android:name="androidx.media3.session.MediaLibraryService"/>
    <action android:name="android.media.browse.MediaBrowserService"/>   <!-- Android Auto -->
  </intent-filter>
</service>
<service android:name="com.maxrave.media3.service.download.MusicDownloadService" .../>
<service android:name=".wear.WearCommandListenerService" .../>          <!-- Wear messages -->
<receiver android:name=".ui.widget.AppWidgetReceiver">
  <intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter>
  <meta-data android:name="android.appwidget.provider" android:resource="@xml/..."/>
</receiver>
<service android:name="androidx.appcompat.app.AppLocalesMetadataHolderService" .../>  <!-- per-app language -->
<meta-data android:name="com.google.android.gms.car.application" android:resource="@xml/automotive_app_desc"/>  <!-- Android Auto -->
```
Also `<uses-feature>` for automotive/wifi/portrait/landscape (all `required="false"`).

---

## 4. Android Auto
Provided by `SimpleMediaService` (a `MediaLibraryService` → `MediaBrowserService`) + `SimpleMediaSessionCallback`’s browse tree (`12-media-android.md` §3) + the `com.google.android.gms.car.application` meta-data. The browse tree exposes Home/Library/playlists with **online content**.

---

## 5. App Widget (Glance) — `ui/widget/`
- `MainAppWidget.kt` (383) — a **Glance** `GlanceAppWidget` showing now-playing (artwork/title/artist) + play/pause/next/prev, driven by `MediaController`/`DataStore` state. Uses `glance`, `glance-appwidget`, `glance-material3`.
- `AppWidgetReceiver.kt` (7) — `GlanceAppWidgetReceiver` registered in the manifest.

---

## 6. Auto-backup — `service/backup/`
- `AutoBackupScheduler.kt` (84) — schedules a periodic `AutoBackupWorker` via WorkManager based on the backup-frequency setting; reads `DataStoreManager`.
- `AutoBackupWorker.kt` (248) — `CoroutineWorker` that exports the DB/settings/playlists to a backup file (the user can restore via the file-picker; backup/restore controls in Settings). Uses the file-picker `expect`/`actual` for the destination.

---

## 7. Artist notifications — `service/test/notification/`
- `NotificationHandler.kt` + `NotifyWork.kt` — a WorkManager job that polls **followed artists** for new releases and posts notifications (the `NotificationScreen` lists them). Backed by `ArtistRepository`/the scraper.

---

## 8. Wear bridge (phone side) — `wear/`
- `WearConstants.kt` — the shared message protocol (must match the watch’s copy):
  - Paths: `PATH_MEDIA_STATE = "/simpmusic/media/state"`, commands `CMD_TOGGLE/PLAY/PAUSE/NEXT/PREV/SEEK = "/simpmusic/cmd/*"`.
  - State keys: `KEY_TITLE, KEY_ARTIST, KEY_ARTWORK, KEY_IS_PLAYING, KEY_POSITION, KEY_DURATION, KEY_SHUFFLE, KEY_REPEAT, KEY_TS`.
- `WearBridgeManager.kt` (122) — pushes now-playing state to the watch via the **Wearable Data/Message API** (`play-services-wearable`) whenever playback changes; serializes the `KEY_*` fields + artwork.
- `WearCommandListenerService.kt` (48) — a `WearableListenerService` that receives `CMD_*` messages from the watch and applies them to the player (toggle/next/prev/seek).
(See `22-wear-app.md` for the watch side.)

---

## 9. Build (`androidApp/build.gradle.kts`)
- `com.android.application`, applies compose/serialization/parcelize/ksp/room as needed; `isFullBuild` flag selects `:crashlytics` vs `:crashlytics-empty` and Sentry; signing via env vars (`KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`) + `simpmusic.jks`; `proguard-rules.pro` for release. Depends on `:composeApp`, `:data`, `:media3`, wear (`play-services-wearable`). (`04-build-and-tooling.md`.)

---

## 10. Gotchas
- WorkManager is **manually initialized** (no default initializer) — keep the `Configuration`/`WorkManager.initialize` in `Application` and the `androidx.work.WorkManagerInitializer` removed from the manifest provider, or backup/notification workers won’t run.
- The media service must declare `foregroundServiceType="mediaPlayback"` + all three media intent-filters (session/library/browse) or Auto/lockscreen/Wear break.
- `WearConstants` paths/keys must be **identical** on phone and watch modules (they’re duplicated — `androidApp/.../wear/WearConstants.kt` ↔ `wearApp/.../wear/WearConstants.kt`).
- Glance widget state updates must come through `MediaController`/DataStore, not a direct player ref (widget runs out-of-process).
- Per-app language needs the `AppLocalesMetadataHolderService` + `changeLanguageNative` actual.

---

## 11. Reconstruction checklist
1. Create `:androidApp` (`com.android.application`) depending on `:composeApp`, `:data`, `:media3`, wearable.
2. `SimpMusicApplication`: `startKoin` + `loadAllModules()` + `viewModelModule`, manual WorkManager init, `AutoBackupScheduler`, `configCrashlytics`.
3. `MainActivity`: edge-to-edge `setContent { App() }`, VM module reload, bind `SimpleMediaService`, intent/deep-link → `SharedViewModel.intent`, EasyPermissions.
4. Author the manifest (permissions, queries, MainActivity deep-link filters, `SimpleMediaService` + `MusicDownloadService` + `WearCommandListenerService`, `AppWidgetReceiver`, Auto + language meta-data, uses-features).
5. Glance widget (`MainAppWidget` + `AppWidgetReceiver` + `@xml` provider).
6. Backup (`AutoBackupScheduler` + `AutoBackupWorker`) and artist-notification worker.
7. Wear bridge (`WearConstants`, `WearBridgeManager`, `WearCommandListenerService`) — keep the protocol in sync with `:wearApp`.
8. Signing config + proguard + `isFullBuild` crashlytics selection.
9. **Verify** via diagnostics; manually: app launches, plays, notification + lockscreen + Android Auto controls, widget updates, deep link opens an album, backup runs, watch mirrors playback.

### Cross-references
- `12-media-android.md` — `SimpleMediaService`/`MusicDownloadService`/Auto browse tree.
- `18-di-koin.md` — `startKoin` wiring.
- `22-wear-app.md` — the watch side of the bridge.
- `19-platform-abstraction.md` — Android actuals (WebView, PiP, equalizer, language, file picker).
- `04-build-and-tooling.md` — signing, variants, crashlytics.
- `17-navigation.md` — intent/deep-link resolution.
