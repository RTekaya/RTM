# 17 — Navigation Graph & Destinations

Location: `composeApp/src/commonMain/.../ui/navigation/` — `destination/**` (typed routes) + `graph/**` (graph builders). Uses **Navigation Compose Multiplatform** (`org.jetbrains.androidx.navigation:navigation-compose`, catalog `navigation = "2.9.2"`) with **type-safe routes** (`@Serializable` destination classes, `composable<T>`).

---

## 1. Typed destinations (`destination/**`)
Each route is a `@Serializable` object/class. Argument-less routes are `data object`; parameterized routes are `data class` (args become path/query params automatically via kotlinx-serialization).

| Group / file | Destination | Args |
|---|---|---|
| home | `HomeDestination` | — |
| home | `SettingsDestination` | — |
| home | `NotificationDestination` | — |
| home | `RecentlySongsDestination` | — |
| home | `AnalyticsDestination` | — |
| home | `CreditDestination` | — |
| home | `MoodDestination` | `params: String` |
| search | `SearchDestination` | — |
| library | `LibraryDestination` | — |
| library | `LibraryDynamicPlaylistDestination` | (type/params) |
| list | `AlbumDestination` | `browseId: String` |
| list | `ArtistDestination` | `channelId: String` |
| list | `PlaylistDestination` | `id: String` (…) |
| list | `LocalPlaylistDestination` | `id: Long` |
| list | `PodcastDestination` | `id: String` |
| list | `MoreAlbumsDestination` | `(channelId/params)` |
| login | `LoginDestination` | — |
| login | `SpotifyLoginDestination` | — |
| login | `SpotifyImportDestination` | — |
| login | `DiscordLoginDestination` | — |
| player | `FullscreenDestination` | — |

Example:
```kotlin
@Serializable data object HomeDestination
@Serializable data class AlbumDestination(val browseId: String)
@Serializable data class MoodDestination(val params: String)
```

Navigate type-safely: `navController.navigate(AlbumDestination(browseId))`; read args: `entry.toRoute<AlbumDestination>()`.

---

## 2. Root host — `AppNavigationGraph`
```kotlin
@Composable
fun AppNavigationGraph(
    innerPadding: PaddingValues,
    navController: NavHostController,
    startDestination: Any = HomeDestination,
    hideNavBar: () -> Unit,
    showNavBar: (shouldShowNowPlayingSheet: Boolean) -> Unit,
    showNowPlayingSheet: () -> Unit,
    onScrolling: (onTop: Boolean) -> Unit,
)
```
- One `NavHost` with shared **fade + horizontal-slide** enter/exit (and pop) transitions.
- Directly hosts the three **bottom-bar** destinations (`HomeDestination`, `SearchDestination`, `LibraryDestination`) + `FullscreenDestination`.
- Aggregates the four feature sub-graphs:
  - `homeScreenGraph(innerPadding, navController)` → Credit, Mood, Notification, RecentlySongs, Settings, Analytics.
  - `libraryScreenGraph(innerPadding, navController)` → LibraryDynamicPlaylist.
  - `listScreenGraph(innerPadding, navController)` → Album, Artist, LocalPlaylist, MoreAlbums, Playlist, Podcast.
  - `loginScreenGraph(innerPadding, navController, hideBottomBar, showBottomBar)` → Login, SpotifyLogin, SpotifyImport, DiscordLogin.
- The `hideNavBar`/`showNavBar`/`showNowPlayingSheet`/`onScrolling` callbacks let screens hide the bottom bar + mini-player (fullscreen video, login WebViews) and coordinate the now-playing sheet. `FullscreenPlayer` hides the nav bar on enter and restores it (+ re-shows the now-playing sheet) on exit.

### Sub-graph shape (each)
```kotlin
fun NavGraphBuilder.listScreenGraph(innerPadding: PaddingValues, navController: NavHostController) {
    composable<AlbumDestination>     { entry -> AlbumScreen(...) }
    composable<ArtistDestination>    { entry -> ArtistScreen(...) }
    composable<LocalPlaylistDestination> { entry -> LocalPlaylistScreen(...) }
    composable<MoreAlbumsDestination>{ entry -> MoreAlbumsScreen(...) }
    composable<PlaylistDestination>  { entry -> PlaylistScreen(...) }
    composable<PodcastDestination>   { entry -> PodcastScreen(...) }
}
```

---

## 3. Scaffold integration
The host lives inside the app scaffold (`App.kt`): bottom navigation bar (`AppBottomNavigationBar` / `LiquidGlassAppBottomNavigationBar`) + persistent `MiniPlayer` overlay + the `NowPlayingScreen` as a sheet/overlay. The bottom bar switches between the three root destinations; everything else is pushed onto the back stack. The now-playing sheet is **not** a nav destination — it’s an overlay driven by `SharedViewModel` (so the player survives navigation). `FullscreenDestination` *is* routed (it needs the back stack / system back).

`startDestination` is normally `HomeDestination` but can be overridden (e.g. deep-link / "open on library").

---

## 4. Deep links & intents
- Share/open intents (`simpmusic.org/app/watch?v=…`, album/playlist/artist links) are funneled through `SharedViewModel.intent` (`GenericIntent`) and resolved to the right destination on Android (`MainActivity` intent handling, `20-android-app.md`) and via URL handling on Desktop (`OpenUrl` expect/actual, `21-desktop-app.md`).
- Type-safe routes serialize to stable paths, enabling deep links to `AlbumDestination`/`PlaylistDestination`/etc.

---

## 5. Gotchas
- **Player is not a route.** Keep now-playing as a `SharedViewModel`-driven overlay; only fullscreen video is a destination. Routing the player would tear down playback on back.
- Hide the bottom bar + mini-player for fullscreen video and login WebViews via the `hideNavBar` callbacks; always restore on pop.
- Parameterized destinations must be `@Serializable`; complex args (lists) should be passed as ids and re-fetched in the VM, not serialized whole.
- Keep enter/exit transitions on the `NavHost` (consistent app-wide), not per-`composable`.

---

## 6. Reconstruction checklist
1. Add `navigation-compose` (multiplatform).
2. Create every `@Serializable` destination in `destination/{home,search,library,list,login,player}` (table §1).
3. Implement the four `NavGraphBuilder` extensions (`homeScreenGraph`, `libraryScreenGraph`, `listScreenGraph`, `loginScreenGraph`).
4. Implement `AppNavigationGraph` (one `NavHost`, shared transitions, bottom-bar destinations + `FullscreenDestination` + the four sub-graphs, the nav-bar/sheet callbacks).
5. Mount it in `App.kt` scaffold with bottom nav + `MiniPlayer` + now-playing overlay.
6. Wire intent/deep-link resolution through `SharedViewModel.intent` (+ `MainActivity` on Android, `OpenUrl` on Desktop).
7. **Verify** via diagnostics; manually: tab switching, push/pop with transitions, args reach screens (open an album), fullscreen hides the bar and restores it.

### Cross-references
- `14-ui-screens.md` — the screens each destination renders.
- `16-viewmodels-and-state.md` — `SharedViewModel.intent`/`reloadDestination`, the overlay player state.
- `20-android-app.md` / `21-desktop-app.md` — intent/URL deep-link handling per platform.
- `15-ui-components-and-theme.md` — bottom nav + mini-player chrome around the host.
