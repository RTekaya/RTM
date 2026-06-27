# 19 — Platform Abstraction (`expect`/`actual`)

KMP capability seams declared in `composeApp/src/commonMain/.../expect/**` (+ a few in `Platform.kt`, `viewModel/`, `extension/UIExt.kt`, `ui/component/`, `ui/screen/player/`), implemented per platform in `androidMain/`, `jvmMain/`, `iosMain/`. This is the **complete map of everything that must be implemented per platform** when porting.

Runtime check pattern (for small branches, not whole impls):
```kotlin
enum class Platform { Android, Desktop, iOS }
expect fun getPlatform(): Platform
// actuals: Android → Platform.Android, jvm → Platform.Desktop, ios → Platform.iOS
if (getPlatform() == Platform.Desktop) { /* desktop-only */ }
```
Beyond this enum, anything that genuinely differs per platform is an `expect`/`actual` (compile-time), and platform-only files use the `.android.kt`/`.jvm.kt`/`.ios.kt` suffix.

---

## 1. Full `expect` inventory

### Core platform (`Platform.kt`)
- `expect fun getPlatform(): Platform` — Android / Desktop / iOS.

### `expect/` (non-UI)
| Declaration | Purpose | Android actual | Desktop actual |
|---|---|---|---|
| `fun openUrl(url)` / `fun shareUrl(...)` (`OpenUrl.kt`) | open/share a link | `Intent.ACTION_VIEW`/`ACTION_SEND` | `Desktop.browse` / native share |
| `fun copyToClipboard(...)` (`CopyToClipboard.kt`) | clipboard write | `ClipboardManager` | AWT `Toolkit` clipboard |
| `fun currentOrientation(): Orientation` (`Orientation.kt`) | portrait/landscape | `Configuration` | window size |
| `fun toggleMiniPlayer()` (`ToggleMiniPlayer.kt`) | show/hide mini player | Android impl | desktop window impl |
| `fun getDownloadFolderPath(): String` (`FolderPath.kt`) | downloads dir | `Environment` dir | user home / Downloads |

### `expect/ui/`
| Declaration | Purpose | Notes |
|---|---|---|
| `fun MediaPlayerView(...)` / `fun MediaPlayerViewWithSubtitle(...)` (`MediaPlayerView.kt`) | the video surface | Android → media3 `PlayerView` (`:media3-ui`); Desktop → VLC Swing panel (`:media-jvm-ui`); see `12`/`13` |
| `fun createWebViewCookieManager()` + `fun PlatformWebView(...)` + `fun DiscordWebView(...)` (`Cookies.kt`) | login WebViews + cookie capture | Android → `androidx.webkit`; Desktop → KCEF/JCEF-style webview; used by YouTube/Spotify/Discord login (`14`, `08`, `11`) |
| `fun filePickerResult(...)` / `fun fileSaverResult(...)` (`FilePicker.kt`) | open/save files (backup, lyrics) | Calf file-picker / platform dialogs |
| `fun photoPickerResult(...)` (`PhotoPicker.kt`) | pick an image (playlist thumbnail) | Android photo picker / desktop chooser |
| `class PlatformBackdrop` + `Modifier.layerBackdrop(...)` + `Modifier.drawBackdropCustomShape(...)` + `fun rememberBackdrop()` (`LiquidGlass.kt`) | the "liquid glass" effect | Android → `io.github.kyant0:backdrop`; Desktop → fallback (`15-ui-components-and-theme.md`) |
| `fun openEqResult(audioSessionId): OpenEqLauncher` (`OpenEq.kt`) | system equalizer | Android → `ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` intent; Desktop → no-op/none |
| `fun HorizontalScrollBar(...)` (`Scrollbar.kt`) | desktop scrollbars | Desktop draws a real scrollbar; Android no-op |
| `fun ImageBitmap.toByteArray()` / `fun Image.toImageBitmap()` (`Bitmap.kt`) | bitmap interop (palette/artwork/share) | platform bitmap codecs |

### Settings/host seams (outside `expect/`)
- `viewModel/SettingsViewModel.kt`: `expect fun getPackageName(): String`, `expect fun getFileDir(): String`, `expect fun changeLanguageNative(code: String)` (Android per-app language vs desktop locale).
- `ui/component/LiquidGlassAppBottomNavigationBar.kt`: `expect fun LiquidGlassAppBottomNavigationBar(...)` (+ `.jvm`).
- `ui/screen/player/FullscreenPlayer.kt`: `expect fun FullScreenRotationImmersive(...)` (Android immersive + rotation; desktop fullscreen window).
- `extension/UIExt.kt`: `expect fun getScreenSizeInfo(): ScreenSizeInfo`, `expect fun KeepScreenOn()`, `expect fun rememberIsInPipMode(): Boolean` (Android Picture-in-Picture; desktop false).

---

## 2. Where the actuals live
- **`composeApp/src/androidMain/`** (~18 kt) — Android actuals: WebView (androidx.webkit), media3 `PlayerView`, intents (open/share/eq), PiP, photo/file pickers, language, liquid-glass backdrop.
- **`composeApp/src/jvmMain/`** (~27 kt) — Desktop actuals: VLC video panel, desktop webview + cookie capture, AWT clipboard, file dialogs, native scrollbars, tray/window, fullscreen.
- **`composeApp/src/iosMain/`** — iOS actuals (the app targets iOS at the shared level; e.g. `Platform.ios.kt`), even without a shipping iOS app.

Lower modules have their own expect/actual seams too (not in `composeApp`): `:ktorExt` `getEngine()`/`Hmac`/`brotli` (`11`), `:data` `MusicDatabase`/`DataStore`/`createMediaServiceHandler`/`loadMediaService` (`06`/`18`), services’ platform clients.

---

## 3. Gotchas
- **WebView is the trickiest seam.** Login (YouTube cookies, Spotify `sp_dc`, Discord token) depends entirely on `PlatformWebView`/`DiscordWebView`/`createWebViewCookieManager`. Desktop needs a real embedded browser (CEF); if absent, login can’t capture cookies.
- **`MediaPlayerView`** must match the engine: ExoPlayer surface on Android, VLC Swing panel on Desktop (`12`/`13`).
- **Liquid glass** is Android-real / Desktop-fallback — never import `backdrop` in `commonMain`; go through `expect PlatformBackdrop`.
- **PiP / immersive / equalizer / per-app language** are Android-only; provide no-op desktop actuals so `commonMain` compiles.
- Keep `getPlatform()` for tiny runtime branches only; prefer `expect`/`actual` for anything substantial (testability + no runtime cost).

---

## 4. Reconstruction checklist
1. Define `Platform` enum + `expect fun getPlatform()` (+ 3 actuals).
2. Create every `expect` in §1 in `commonMain` with matching `actual`s in `androidMain` + `jvmMain` (+ `iosMain` stubs).
3. Prioritize the **WebView** seam (login) and **`MediaPlayerView`** (video) — features break without them.
4. Provide no-op desktop actuals for Android-only seams (PiP, equalizer, immersive rotation, per-app language).
5. Route the liquid-glass effect through `expect PlatformBackdrop` with a desktop fallback.
6. **Verify** via diagnostics that every `expect` has an `actual` on each target (a missing actual fails the metadata compile).

### Cross-references
- `03-architecture.md` — KMP source-set layout + `.android/.jvm/.ios` suffix convention.
- `12`/`13` — `MediaPlayerView` actuals (ExoPlayer / VLC).
- `08`/`11`/`14` — WebView login flows (Spotify/Discord/YouTube).
- `15-ui-components-and-theme.md` — liquid-glass usage.
- `20-android-app.md` / `21-desktop-app.md` — the platform hosts wiring these actuals.
