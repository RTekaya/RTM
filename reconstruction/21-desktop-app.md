# 21 — Desktop App (JVM entry, tray, Conveyor packaging, VLC bundling)

Module: `:desktopApp` (`desktopApp/`) — the JVM launcher + Conveyor packaging config. The actual desktop UI/entry lives in **`composeApp/src/jvmMain`** (`DesktopApp.kt`); `:desktopApp` is a thin `Main.kt` (18 LOC) plus the packaging build script. Run: `./gradlew :desktopApp:run --no-configuration-cache`.

`mainClass = "com.maxrave.simpmusic.MainKt"`.

---

## 1. Entry — `composeApp/jvmMain/DesktopApp.kt`
`fun main(args)`:
1. **URI handling**: Windows/Linux receive a `simpmusic://…` URI as a command-line arg; parse it for deep-link/open-on-launch (macOS uses the Apple-event open-URL handler).
2. **`startKoin { loadAllModules(); loadKoinModules(viewModelModule) }`** — once, before the Compose `application {}` (no `androidContext`; JVM DB/DataStore/file actuals). (`18-di-koin.md`.)
3. **`WindowsProtocolRegistrar.register()`** — registers the `simpmusic://` protocol handler in HKCU on Windows (no admin) so deep links work.
4. **`application { … }`** (Compose Desktop):
   - Main `Window` (`rememberWindowState(...)`, `onCloseRequest`), hosting the shared `App()` composable.
   - **System tray** via `Tray(...)` (`io.github.kdroidfilter:composenativetray`) — play/pause/next/prev + show/quit from the OS tray; reflects now-playing.
   - **`MiniPlayerWindow`** — a separate small always-on-top mini-player window (desktop-only).
   - VLC discovery/init happens through `:media-jvm` (`vlc.bundled.path` system property → `DefaultVlcDiscoverer`/`MacOsVlcDiscoverer`, `13-media-desktop.md`).
   - On macOS, hooks the dock/now-playing via `:data` jvmMain `MacOSMediaIntegration`.

`Main.kt` in `:desktopApp` just calls into this.

---

## 2. Packaging — two pipelines

### 2.1 Compose `jpackage` (`compose.desktop.application { nativeDistributions { … } }`)
- `mainClass = com.maxrave.simpmusic.MainKt`, `packageName = "SimpMusic"`.
- `appResourcesRootDir = rootDir/vlc-natives/` — bundles VLC natives into the package.
- Per-OS `TargetFormat`s (Dmg/Msi/AppImage depending on host).
- `./gradlew :desktopApp:package --no-configuration-cache`.
- `run` sets `systemProperty("vlc.bundled.path", rootDir/vlc-natives/<osSubDir>)` and `dependsOn(":composeApp:vlcSetup")`.

### 2.2 Conveyor (`dev.hydraulic.conveyor` plugin + `conveyor.conf`) — the shipping pipeline
- **Plugin ordering is critical**: `conveyor` must be applied **before** `kotlin.multiplatform` (else it clashes with `jvmJar`). (Documented in the build script.)
- `conveyor.conf`:
  - `app.vcs-url = https://github.com/maxrave-dev/SimpMusic` (enables free OSS Conveyor + GitHub-releases update URL; `updates = none` — users re-download).
  - `app.icons = composeApp/icon/circle_app_icon.png`.
  - **`machines`**: `windows.amd64`, `mac.amd64`, `mac.aarch64`, `linux.amd64.glibc`. **Explicitly dropped**: `linux.aarch64.glibc` (no prebuilt VLC / amd64-only plugin artifact) and `windows.aarch64` (no `sqlite-bundled` arm64 JNI). ARM users use the x64 build.
  - **Per-machine VLC slice** (each installer carries only its arch’s natives):
    ```
    windows.amd64.inputs += { from = "vlc-natives/windows-x64", to = "vlc" }
    mac.amd64.inputs     += { from = "vlc-natives/macos-x64",   to = "vlc" }
    mac.aarch64.inputs   += { from = "vlc-natives/macos-arm64", to = "vlc" }
    linux.amd64.inputs   += { from = "vlc-natives/linux-x64",   to = "vlc" }
    ```
  - Linux produces the relocatable `linux-app` tree → repackaged to **AppImage**; Windows ships **.msix** (+ `scripts/windows/install.bat` for offline install); macOS **.dmg**.
- Custom gradle tasks: `buildLinuxAppImage`, `buildMacZipAmd64`, `buildMacZipAaarch64`, `buildWindowsMsix`, `conveyorMakeLinuxApp` (`Exec` calling the external `conveyor` CLI), `writeConveyorConfig`. All `--no-configuration-cache`.

---

## 3. VLC natives
`vlc-natives/{windows-x64,macos-x64,macos-arm64,linux-x64}/` are populated by the `vlc-setup` plugin task `:composeApp:vlcSetup` (run `--no-configuration-cache`, once or after clean). At runtime `vlc.bundled.path` points the discoverer at the right slice (`13-media-desktop.md` §3). VideoLAN doesn’t ship Linux-arm64 VLC, which is why that machine is dropped.

---

## 4. Desktop-specific actuals (`composeApp/jvmMain`, ~27 files)
The `expect` seams (`19-platform-abstraction.md`) resolved for Desktop: `MediaPlayerView` (VLC Swing panel), `PlatformWebView`/`DiscordWebView`/cookie manager (embedded browser for login — needed to capture YouTube/Spotify/Discord cookies), `openUrl`/`shareUrl` (`Desktop.browse`), clipboard (AWT), file/photo pickers (Calf/AWT dialogs), `HorizontalScrollBar` (real desktop scrollbar), `toggleMiniPlayer` (the mini window), liquid-glass fallback, `KeepScreenOn`/screen-size, fullscreen.

---

## 5. Login on Desktop
Different from Android: cookies are captured via the desktop embedded WebView (`Cookies.kt` actuals). The README links a separate "how to log in on desktop" guide; Discord login uses a token-paste flow. Keep `createWebViewCookieManager`/`PlatformWebView` working or desktop login fails.

---

## 6. Gotchas
- **Conveyor before kotlin-multiplatform** in the plugins block — non-negotiable.
- Always run VLC-touching gradle tasks with `--no-configuration-cache` (and `vlcSetup`).
- ARM64 Windows/Linux are intentionally unsupported (VLC + sqlite native gaps) — ship x64 there.
- Linux desktop has upstream JetBrains/VLC stability caveats (documented).
- The macOS now-playing/ObjC bridge and Windows SMTC are separate from the tray; both are optional but expected.
- `simpmusic://` protocol must be registered (Windows registrar / macOS Apple-event / Linux .desktop) for deep links.

---

## 7. Reconstruction checklist
1. Create `:desktopApp` with the `conveyor` plugin applied **before** `kotlin.multiplatform`; `Main.kt` → `com.maxrave.simpmusic.MainKt`.
2. Implement `composeApp/jvmMain/DesktopApp.kt`: URI parse, `startKoin { loadAllModules(); viewModelModule }`, `WindowsProtocolRegistrar`, Compose `application {}` with main `Window`, native `Tray`, `MiniPlayerWindow`.
3. Implement all `jvmMain` `expect` actuals (esp. WebView+cookies, `MediaPlayerView`, openUrl, clipboard, pickers, scrollbar, tray/mini-player).
4. Add the `vlc-setup` plugin + `vlcSetup` task; populate `vlc-natives/<slice>/`; set `vlc.bundled.path`.
5. Configure `compose.desktop.application.nativeDistributions` (jpackage) **and** `conveyor.conf` (machines, per-machine VLC inputs, icons, vcs-url) + the per-OS build tasks.
6. macOS `MacOSMediaIntegration` / Windows SMTC now-playing.
7. **Verify**: `./gradlew :desktopApp:run --no-configuration-cache` → plays audio (VLC), tray + mini-player work, login WebView captures cookies, 1080p video renders, a `simpmusic://` link opens.

### Cross-references
- `13-media-desktop.md` — VLCJ player, native discovery, macOS/Windows now-playing.
- `18-di-koin.md` — desktop `startKoin`.
- `19-platform-abstraction.md` — jvm actuals (WebView, MediaPlayerView, tray, pickers).
- `04-build-and-tooling.md` — Conveyor/jpackage/vlcSetup commands + config-cache caveats.
