# 15 — UI: Reusable Components, Theme & Visual Libraries

Location: `composeApp/src/commonMain/.../ui/component/**`, `ui/theme/**`, plus `extension/`, `utils/`, `pagination/`. All `commonMain` (shared Android+Desktop), with a few `.jvm.kt`/`.android.kt` variants.

---

## 1. Theme (`ui/theme/`)

### `Theme.kt`
```kotlin
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(           // Material 3 *Expressive* (material3-expressive 1.5.0-alpha)
        colorScheme = AppColorScheme,  // darkColorScheme(...) — app is dark-first
        typography = typo(),
        content = content,
    )
}
```
- Uses **Material 3 Expressive** (`androidx.compose.material3.MaterialExpressiveTheme`) — the app is **dark-first** (`darkColorScheme(...)` in `Color.kt`).
- Per-screen **dynamic color** is layered on top via **kmpalette** (artwork → dominant/palette colors) in the player and detail screens (not via Android `dynamicColorScheme`, so it works on Desktop too).

### `Color.kt`
The static dark palette (brand colors, surfaces, accents) as a `ColorScheme`.

### `Typo.kt`
```kotlin
fun fontFamily(): FontFamily = FontFamily(Font(Res.font.poppins_medium, FontWeight.Normal, ...), ...)
fun typo(): Typography { val fontFamily = fontFamily(); return Typography(...) }
```
- **Poppins** font family (bundled in `composeResources/font/`), applied across all type scales.

---

## 2. Visual libraries (where each is used)

| Library | Catalog alias | Usage (files) | Purpose |
|---|---|---|---|
| **Coil 3** | `coil-compose`, `coil-network-okhttp` | ~24 | All async image loading (artwork, thumbnails); shares the OkHttp stack |
| **Haze** | `haze`, `haze-material` | ~16 | Blur / frosted-glass backgrounds (top bars, sheets, now-playing) |
| **kmpalette** | `kmpalette-core`, `kmpalette-network` | ~9 | Extract dominant/palette color from artwork → dynamic theming |
| **Liquid Glass** (`io.github.kyant0:backdrop` + `shapes`) | `liquid-glass`, `liquid-glass-shape` | ~7 | iOS-style "liquid glass" effect on the bottom nav / mini-player (Android); has an `expect/actual` wrapper |
| **Compottie** | `compottie*` | ~4 | Lottie animations (loading/empty states) |
| **cmptoast** | `cmptoast` | ~2 | Cross-platform toasts |
| Markdown | `markdown` (multiplatform-markdown-renderer-m3) | — | Rendered descriptions/blog/changelog |
| AboutLibraries | `aboutlibraries-compose-m3` | — | OSS license list in `CreditScreen` |

`LiquidGlass` is abstracted as `expect/ui/LiquidGlass.kt` (+ `.jvm`) because the backdrop lib is Android-leaning; Desktop gets a graceful fallback (`19-platform-abstraction.md`). `LiquidGlassAppBottomNavigationBar.kt` (+ `.jvm.kt`) is the glassy bottom bar; `AppBottomNavigationBar.kt` is the plain fallback (toggled by a setting in `SharedViewModel`/`SettingsViewModel`).

---

## 3. Reusable components (catalog)

### Navigation / chrome
- `AppBottomNavigationBar` / `LiquidGlassAppBottomNavigationBar` — the bottom nav (Home / Search / Library), plain vs liquid-glass.
- `NormalAppBar`, `CollapsingToolbar` — top bars; collapsing parallax header for detail screens.
- `AppBottomNavigationBar` toggles with the mini-player.

### List items / rows
- `AdapterItems`, `FullWidthItems`, `LibraryItem`, `LibraryTilingBox`, `GridLibraryPlaylist`, `PlaylistThumbnail`, `FiveImagesComponent` (4-up collage thumbnail for auto playlists), `PodcastEpisodeItem`, `SettingItem` (one settings row), `ChipGroup`, `DropdownButton`, `RippleIconButton`, `Badge`.

### Player components
- `PlayerControlLayout` — the transport controls cluster (play/pause/next/prev/shuffle/repeat/seek) reused by NowPlaying.
- `LyricsView` — synced LRC renderer (auto-scroll, active-line highlight, tap-to-seek; word/line sync). Pairs with `RichSyncParser`/`StringMatcher` in `extension/`.
- `SimpMusicChart` — the SimpMusic Chart visualization on Home.

### Sheets / dialogs
- `ModalBottomSheet` — the generic now-playing "more" sheet (also Discord controls).
- `SpotifyImportBottomSheet` — Spotify playlist import picker (`08-service-spotify.md`).
- `LoadingDialog`, `BlogPromoDialog`, `ReviewDialog` (in-app review prompt), `ShareSavedLyricsDialog`, `VoteLyricsDialog` (upvote/downvote community lyrics → SimpMusic Lyrics, `09-service-lyrics.md`), `DescriptionView`/`ExpandableText` (collapsible descriptions).

### States / feedback
- `CenterLoadingBox`, `Shimmer` (skeleton placeholders), `EndOfPage` (paging footer), `OfflineErrorState`, `AnimationComponents` (Lottie/Compottie wrappers).

### Interaction helpers
- `RememberDragDropState` — reorderable list state (queue / local playlist drag-to-reorder, drives `MediaPlayerHandler.swap`).

---

## 4. Extensions & utils (`extension/`, `utils/`)
- `AllExt.kt` — broad Kotlin/Compose extension helpers (formatting durations, null-safety, conversions).
- `UIExt.kt` — Compose UI helpers (modifiers, shimmer, conditional modifiers).
- `RichSyncParser.kt` — parse rich/word-level synced lyrics.
- `StringMatcher.kt` — fuzzy match a lyrics result to the current track (the "wrong lyrics" mitigation from the README FAQ; combined with duration matching).
- `ComposeResUtils.kt` — `composeResources` string/image/font access helpers.
- `VersionManager.kt` — app version + update-check helpers (consumes `UpdateRepository`).

---

## 5. Pagination (`pagination/`)
- `RecentPagingSource.kt` — a `PagingSource` for recently-played/history.
- `PagingActions.kt` — helpers around `androidx.paging` (`paging-compose`/`paging-common`) used by `PlaylistScreen`, `SearchScreen`, `ArtistScreen` for lazy YouTube Music lists. (Repository-side paging sources live in `:data` `paging/` — `06-data-layer.md`.)

---

## 6. Gotchas
- **Dark-first**: there is essentially one color scheme; "dynamic color" is per-screen palette extraction, not a second static theme. Keep palette work off the main thread (kmpalette is suspend-friendly).
- **Liquid glass is Android-real / Desktop-fallback** — always go through the `expect LiquidGlass` wrapper; don’t import `backdrop` directly in `commonMain`.
- **Coil shares OkHttp** (`coil-network-okhttp`) so artwork requests carry the same headers/cache as the scraper.
- **Haze blur** is expensive — gate it behind the "blur effects" setting on low-end devices.
- Reuse `PlayerControlLayout`/`LyricsView` in both `MiniPlayer` and `NowPlayingScreen`; don’t fork.

---

## 7. Reconstruction checklist
1. Add `composeResources` (Poppins fonts, strings, drawables, Lottie json).
2. Implement `Color.kt` (dark scheme), `Typo.kt` (Poppins typography), `Theme.kt` (`MaterialExpressiveTheme`).
3. Add the visual libs (Coil3, Haze, kmpalette, liquid-glass backdrop, Compottie, cmptoast, markdown, aboutlibraries) to `composeApp` deps.
4. Build the chrome: bottom nav (plain + liquid-glass via `expect LiquidGlass`), top bars, collapsing toolbar.
5. Build list-item + thumbnail components, then player components (`PlayerControlLayout`, `LyricsView`), then sheets/dialogs, then state/feedback components.
6. Add `RememberDragDropState` for reorderable queue/playlist.
7. Implement `extension/`+`utils/` (esp. `StringMatcher`/`RichSyncParser` for lyrics, `VersionManager` for updates) and `pagination/` sources.
8. **Verify** via diagnostics; manually confirm theming, artwork loading, blur, dynamic color, shimmer, toasts, drag-reorder.

### Cross-references
- `14-ui-screens.md` — the screens that compose these.
- `09-service-lyrics.md` / `10-service-ai.md` — `LyricsView` + Vote/Share lyrics dialogs + translation.
- `08-service-spotify.md` — `SpotifyImportBottomSheet`.
- `19-platform-abstraction.md` — `LiquidGlass`, clipboard, WebView, `MediaPlayerView` expect/actuals.
- `06-data-layer.md` — repository-side paging sources behind `pagination/`.
