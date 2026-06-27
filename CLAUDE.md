# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

This is the **SimpMusic reconstruction project** — an in-progress rebuild of [SimpMusic](https://github.com/maxrave-dev/SimpMusic), a FOSS YouTube Music client for Android + Desktop + Wear OS, built with Compose Multiplatform.

**Current state:** The repo contains only a thin Android project skeleton (`app/` module, package `com.zenithai.rtm`). The full 21-module KMP project is being rebuilt using the `reconstruction/` docs as the spec. Start there: read `reconstruction/README.md` → `reconstruction/RECONSTRUCTION-ROADMAP.md` before writing any code.

**Final package name / applicationId:** `com.maxrave.simpmusic`. The current `com.zenithai.rtm` placeholder gets replaced during the reconstruction.

---

## Build commands

```bash
# Android
./gradlew :androidApp:assembleDebug                             # FOSS debug
./gradlew :androidApp:assembleRelease                          # FOSS release
./gradlew :androidApp:assembleRelease -PisFullBuild=true       # Full (Sentry; needs SENTRY_* in local.properties)

# Desktop
./gradlew :desktopApp:run --no-configuration-cache
./gradlew :composeApp:vlcSetup --no-configuration-cache        # populate vlc-natives/ first
./gradlew :composeApp:vlcSetupAll --no-configuration-cache     # all-OS VLC natives (CI)
./gradlew :desktopApp:writeConveyorConfig --no-configuration-cache  # required before conveyor CLI

# Wear OS
./gradlew :wearApp:assembleRelease

# Tests
./gradlew test
./gradlew :androidApp:connectedAndroidTest

# Tooling
./gradlew exportLibraryDefinitions                             # regenerate aboutlibraries.json
./gradlew Clean                                                # capital C
./gradlew assembleRelease -PenableComposeCompilerReports=true  # → build/compose_metrics/
```

**Verify with IDE diagnostics first, not full builds.** Use JetBrains MCP `getDiagnostics` / `get_file_problems` while coding; only run Gradle when explicitly required.

---

## Architecture

### The 21-module KMP graph

```
Apps:    :androidApp  :wearApp  :composeApp (KMP shared UI)  :desktopApp
Core:    :common  :domain  :data              (core/ is a git submodule)
Service: :ktorExt  :kotlinYtmusicScraper  :spotify  :aiService  :lyricsService  :kizzy
Media:   :media3  :media3-ui (Android/ExoPlayer)  :media-jvm  :media-jvm-ui (Desktop/VLCJ)
Crash:   :crashlytics (Sentry, Full build)  :crashlytics-empty (no-op, FOSS default)
```

`core/` is a **git submodule** (`github.com/maxrave-dev/core`). After cloning, always run `git submodule update --init --recursive`.

### Strict dependency rule

```
:composeApp → :domain → :data → :service/* → :common
```

Higher layers depend on lower; never the reverse. `:composeApp` reaches `:data` via `implementation(projects.data)` **only for Koin graph resolution** — UI code must only compile against `:domain` interfaces. Concrete classes from `:data` must never be imported in `:composeApp`.

### DI bootstrap (invariant for every platform)

Both Android and Desktop entry points must call:
```kotlin
startKoin { loadAllModules(); loadKoinModules(viewModelModule) }
```
`loadAllModules()` comes from `:data` (`com.maxrave.data.di.loader`). `viewModelModule` comes from `:composeApp/commonMain/.../di/ViewModelModule.kt`. DI is **Koin** (`koin-bom = "4.2.1"`) — not Hilt.

### Shared UI entry point

All shared UI lives in `:composeApp`. The root composable is:
```kotlin
// composeApp/src/commonMain/kotlin/com/maxrave/simpmusic/App.kt
@Composable
fun App(viewModel: SharedViewModel = koinInject()) { ... }
```
Platform entry points (`SimpMusicApplication`/`MainActivity` on Android, `runDesktopApp()` on Desktop) boot Koin then compose `App()`.

### Platform abstraction

`expect`/`actual` declarations live under `composeApp/src/commonMain/.../expect/`. File-suffix convention: `Foo.android.kt` / `Foo.jvm.kt` / `Foo.ios.kt`. The media engine is swapped per-platform via `expect fun loadMediaService()` in `:data`.

---

## Key versions (single source of truth: `gradle/libs.versions.toml`)

| Dependency | Version |
|---|---|
| Kotlin | 2.3.21 |
| AGP | 9.1.1 |
| Compose Multiplatform | 1.11.0 |
| Koin BOM | 4.2.1 |
| Room | 2.8.4 |
| Ktor | 3.5.0 |
| Media3 (ExoPlayer) | 1.10.1 |
| VLCJ | 4.12.1 |
| BuildKonfig | 0.21.2 |
| Gradle wrapper | 9.3.1 |

---

## Build variants

- **FOSS (default):** No Sentry, `:crashlytics-empty`, empty `BuildKonfig.sentryDsn`. Required for F-Droid and the privacy promise.
- **Full:** `-PisFullBuild=true`; uses `:crashlytics` (real Sentry); reads `SENTRY_DSN`/`SENTRY_AUTH_TOKEN` from `local.properties`.

`isFullBuild` is read defensively (`try { extra["isFullBuild"] == "true" } catch { false }`), so absence means FOSS.

---

## Critical invariants ("do not forget")

1. **`core/` is a git submodule** — clone with `git submodule update --init --recursive` or settings evaluation fails.
2. **`enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`** must stay in `settings.gradle.kts` — all modules use `projects.xxx` accessors.
3. **nanojson force** in root `build.gradle.kts` `subprojects {}` — pins `com.github.TeamNewPipe:nanojson:c7a6c1c0...`. Removing it causes `NoSuchMethodError` at runtime (PipePipe vs Brave extractor fork conflict).
4. **protobuf-java exclude** in `:kotlinYtmusicScraper` — `configurations.all { exclude(group="com.google.protobuf", module="protobuf-java") }`. Removing it causes DEX duplicate-class failures.
5. **`vlc.setup` plugin belongs in `:composeApp`, NOT `:desktopApp`** — Conveyor's lazy `writeConveyorConfig` races with vlc-setup's eager task iteration.
6. **Plugin order in `:desktopApp`** — must be: `compose.multiplatform` → `conveyor` → `compose.compiler` → `kotlin.multiplatform`. Reordering breaks Conveyor.
7. **Config cache opt-out** — pass `--no-configuration-cache` for Conveyor tasks, `vlcSetup`/`vlcSetupAll`, and jpackage tasks.
8. **Four Kotlin experimental flags** are load-bearing in `:composeApp`: `-Xwhen-guards`, `-Xcontext-parameters`, `-Xmulti-dollar-interpolation`, `-Xexpect-actual-classes`.
9. **`CompileArtProfileTask { enabled = false }`** must appear in every KMP module (conflicts with AGP KMP library plugin).
10. **Room KSP** must be registered per-target in `:data`: `kspAndroid`, `kspJvm`, `kspIosArm64`, `kspIosSimulatorArm64`.
11. **Version is single-sourced** in `gradle/libs.versions.toml` (`version-name` / `version-code`). Android, Wear, Desktop, and `BuildKonfig` all read it — change in one place.
12. **`CleanSentryMetaTask`** in `:androidApp` deletes stray `sentry-debug-meta.properties` from FOSS builds — required for F-Droid compliance.
13. **Wear + phone share WearConstants** — `"/simpmusic/media/state"` path/key strings must be byte-identical between `wearApp` and `androidApp` or the DataLayer bridge silently no-ops.
14. **iOS targets are commented out** in `:composeApp` — the shared layer (`:common`/`:domain`/`:data`/services) ships iOS frameworks, but the app itself doesn't yet.
15. **`kotlin.jvm.target.validation.mode=IGNORE`** in `gradle.properties` — required because modules intentionally mix `JVM_17` and `JVM_21`.

---

## Reconstruction reference docs

All subsystem specs live in `reconstruction/`. Key files:

| File | What it covers |
|---|---|
| `RECONSTRUCTION-ROADMAP.md` | Phased build plan (milestones + acceptance criteria) |
| `BOOTSTRAP-PROMPT.md` | Paste into a fresh Claude session to begin the rebuild |
| `00-overview.md` | Vision, four app surfaces, boot sequences |
| `03-architecture.md` | Full 21-module graph, KMP targets, expect/actual layout |
| `04-build-and-tooling.md` | Version catalog, all build.gradle.kts details, CI, Conveyor, VLC bundling |
| `05-domain-layer.md` | 16 repository interfaces, domain models, player contracts |
| `06-data-layer.md` | Room DB + DAO, repository impls, DataStore, paging |
| `07-service-ytmusic.md` | YouTube Music InnerTube scraper + stream extraction |
| `16-viewmodels-and-state.md` | SharedViewModel, all feature VMs, StateFlow conventions |
| `17-navigation.md` | Type-safe navigation destinations + deep links |
| `18-di-koin.md` | Full Koin module graph + startup wiring |
