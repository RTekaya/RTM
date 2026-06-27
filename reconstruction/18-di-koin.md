# 18 — Dependency Injection (Koin)

DI framework: **Koin** (`koin-bom 4.2.1`) — NOT Hilt. Modules are declared per layer and aggregated at app startup. `composeApp`/`:data`/`:domain`/services/media all contribute modules; the apps (`androidApp`, `desktopApp`) call `startKoin { … }`.

> Mental model: **`:data` owns the loader** (`loadAllModules()`), which pulls in DB + repositories + the media handler, and then `expect/actual loadMediaService()` plugs in the right player module (Media3 on Android, VLC on Desktop). The app adds `viewModelModule` on top.

---

## 1. The modules

| Module | Module file | Provides |
|---|---|---|
| `databaseModule` | `:data` `di/DatabaseModule.kt` | Room `MusicDatabase` + `DatabaseDao`, `DataStoreManager`, the shared `HttpClient`/OkHttp, the service clients (`YouTube`, `Spotify`, `AiClient`, lyrics clients), the named `SERVICE_SCOPE` `CoroutineScope` — all `single(createdAtStart = true)` |
| `repositoryModule` | `:data` `di/RepositoryModule.kt` | All 16 repository impls bound to their domain interfaces, `single<XRepository>(createdAtStart = true)` |
| `mediaHandlerModule` | `:data` `di/MediaHandlerModule.kt` | `single<MediaPlayerHandler> { createMediaServiceHandler(...) }` (expect/actual factory) |
| `mediaServiceModule` | `:media3` `di/Media3ServiceModule.kt` (Android) | `MediaPlayerInterface` (`CrossfadeExoPlayerAdapter`), `MediaLibrarySession.Callback`, `DownloadUtils`, `CoilBitmapLoader`, `CacheRepository`, the named service scope |
| `vlcModule` | `:media-jvm` `di/VlcModule.kt` (Desktop) | `VlcPlayerAdapter` as `MediaPlayerInterface`, no-op `CacheRepository`, jvm `DownloadHandler`, the single-thread VLC `CoroutineScope` |
| `viewModelModule` | `composeApp` `di/ViewModelModule.kt` | `single { SharedViewModel }` + `viewModel { … }` for all feature VMs |

> `createdAtStart = true` is used pervasively in `:data` so the DB, DataStore, service clients, repositories and the media handler are eagerly instantiated at launch (the `CommonRepositoryImpl` config-streaming jobs and DB must be live before the UI).

### `databaseModule` (eager singles)
Provides (all `single(createdAtStart=true)`): the platform `MusicDatabase` (+`databaseDao`), `DataStoreManager`, the shared Ktor/OkHttp `HttpClient`, the `YouTube` scraper client, the `Spotify` client, the lyrics clients (`SimpMusicLyricsClient` + `LRCLIBClient`), `AiClient()`, and the named `SERVICE_SCOPE` `CoroutineScope`. (See `06`, `07`, `08`, `09`, `10`.)

### `repositoryModule` (16 bindings)
```kotlin
single<AccountRepository>(createdAtStart=true)    { AccountRepositoryImpl(get(), …) }
single<AlbumRepository>(createdAtStart=true)      { AlbumRepositoryImpl(...) }
single<ArtistRepository>(createdAtStart=true)     { ... }
single<CommonRepository>(createdAtStart=true)     { CommonRepositoryImpl(...) }   // streams config → clients
single<HomeRepository>(createdAtStart=true)       { ... }
single<LocalPlaylistRepository> … <LyricsCanvasRepository> … <PlaylistRepository> …
single<PodcastRepository> … <SearchRepository> … <SongRepository> …
single<SpotifyImportRepository> … <StreamRepository> … <UpdateRepository> …
single<AnalyticsRepository>(createdAtStart=true)  { AnalyticsRepositoryImpl(...) }
```

### `mediaHandlerModule`
```kotlin
single<MediaPlayerHandler>(createdAtStart=true) {
    createMediaServiceHandler(                       // expect fun, actual per platform
        dataStoreManager = get(), songRepository = get(), streamRepository = get(),
        localPlaylistRepository = get(), analyticsRepository = get(),
        coroutineScope = get(named(Config.SERVICE_SCOPE)),
    )
}
```
`createMediaServiceHandler` → `MediaServiceHandlerImpl` (Android) / `JvmMediaPlayerHandlerImpl` (Desktop).

---

## 2. Aggregation — `:data` `di/loader/Loader.kt`
```kotlin
fun loadAllModules() {
    loadKoinModules(listOf(databaseModule, repositoryModule))
    loadKoinModules(mediaHandlerModule)
    loadMediaService()                 // expect — platform plugs in the player module
}
expect fun loadMediaService()
```
Platform actuals:
```kotlin
// androidMain Loader.android.kt
actual fun loadMediaService() = com.maxrave.media3.di.loadMediaService()   // loads mediaServiceModule
// jvmMain Loader.jvm.kt
actual fun loadMediaService() = com.simpmusic.media_jvm.di.loadVlcModule() // loads vlcModule
```
This `expect/actual loadMediaService()` is the key seam that swaps ExoPlayer ↔ VLC without `:data` depending on either media module directly.

---

## 3. Startup wiring

### Android — `SimpMusicApplication.onCreate`
```kotlin
startKoin {
    androidLogger(Level.DEBUG)
    androidContext(this@SimpMusicApplication)
    loadAllModules()              // db + repos + handler + media3
    loadKoinModules(viewModelModule)
}
```
`MainActivity` reloads `viewModelModule` (`unloadKoinModules` → `loadKoinModules`) on (re)create — VMs are scoped to the activity lifecycle; the rest of the graph is process-wide.

### Desktop — `composeApp/jvmMain/DesktopApp.kt`
```kotlin
startKoin {
    loadAllModules()              // db + repos + handler + vlc
    loadKoinModules(viewModelModule)
}
```
(No `androidContext`; the JVM `MusicDatabase`/`DataStore`/file paths come from desktop actuals.)

---

## 4. Named qualifiers & special bindings
- `named(Config.SERVICE_SCOPE)` — the playback `CoroutineScope`. On Android it’s a normal scope; on Desktop it’s the **single-thread VLC dispatcher** scope (libVLC isn’t thread-safe — `13-media-desktop.md`).
- `MediaPlayerInterface` is bound in the platform media module (`CrossfadeExoPlayerAdapter` / `VlcPlayerAdapter`), so `:data`/`composeApp` only ever resolve the interface.
- `CacheRepository` is real on Android (media3 cache) and a no-op on Desktop.
- `SharedViewModel` is a Koin **`single`** (one app-wide instance); all other VMs are `viewModel` factories.

---

## 5. Gotchas
- **Module order / eagerness**: `databaseModule` and `repositoryModule` must load before `mediaHandlerModule` and the media module (handler needs repos; `CommonRepositoryImpl` streams config into the service clients at start). `createdAtStart = true` enforces this at `startKoin` time.
- Don’t bind `MediaPlayerInterface` in `commonMain` — it must come from the platform media module via `loadMediaService()`.
- On Android, `viewModelModule` is reloaded per `MainActivity` create; don’t make `SharedViewModel` an activity-scoped `viewModel` or the persistent player breaks.
- iOS has its own `Loader.ios*.kt` actuals (the project targets iOS in `:data`/services even though there’s no iOS app yet).

---

## 6. Reconstruction checklist
1. Add `koin-bom`, `koin-core`/`koin-android`/`koin-compose`/`koin-compose-viewmodel` per module.
2. In `:data`, write `databaseModule` (DB, DataStore, HTTP, service clients, `SERVICE_SCOPE`), `repositoryModule` (16 interface bindings), `mediaHandlerModule` (`MediaPlayerHandler` via `createMediaServiceHandler`). Use `createdAtStart = true`.
3. Write `Loader.kt` (`loadAllModules()` + `expect fun loadMediaService()`) and the platform actuals (`loadMediaService` → media3 / vlc module).
4. In `:media3` write `mediaServiceModule` (+`loadMediaService()`); in `:media-jvm` write `vlcModule` (+`loadVlcModule()`).
5. In `composeApp` write `viewModelModule` (`single { SharedViewModel }` + `viewModel { … }`).
6. In `SimpMusicApplication` (Android) and `DesktopApp` (JVM) call `startKoin { … loadAllModules(); loadKoinModules(viewModelModule) }` (+ `androidContext`/`androidLogger` on Android).
7. **Verify** via diagnostics: resolve `MediaPlayerHandler` and a repository at startup with no missing-binding errors (a "DI smoke test" is the first reconstruction milestone — see `RECONSTRUCTION-ROADMAP.md`).

### Cross-references
- `06-data-layer.md` — what `databaseModule`/`repositoryModule` construct.
- `12`/`13` — `mediaServiceModule` / `vlcModule` contents.
- `16-viewmodels-and-state.md` — `viewModelModule`.
- `20-android-app.md` / `21-desktop-app.md` — `startKoin` call sites.
- `03-architecture.md` — dependency rule the DI graph realizes.
