# 03 — Architecture, Modules & KMP Targets

> Reconstruction-grade reference for SimpMusic's build topology: the 21-module
> Gradle graph, the clean-architecture dependency rule, the Kotlin Multiplatform
> target setup per module, the `expect`/`actual` platform-abstraction layer, and
> the `core/` git-submodule arrangement. A reader should be able to recreate
> `settings.gradle.kts`, every module's `build.gradle.kts`, and the source-set
> layout from this document alone.

---

## 1. Purpose & Responsibility

SimpMusic is a **FOSS YouTube Music client** built with **Compose Multiplatform**.
The build is a **multi-module Kotlin Multiplatform (KMP)** project that targets:

- **Android** (`androidApp`, primary product)
- **Desktop / JVM** (`desktopApp`, packaged via Conveyor + jpackage)
- **iOS** (declared on most KMP modules via `iosArm64` + `iosSimulatorArm64`
  frameworks; the *app* layer `composeApp` has iOS targets **commented out** —
  iOS is wired at the library level but not yet shipped as an app)
- **Wear OS** (`wearApp`, a pure-Android companion app, **not** KMP)

The architecture is **Clean Architecture + MVVM**:

```
composeApp (UI + ViewModels)  →  domain (interfaces, models, use cases)
                              →  data (repository impls, Room, DataStore)
                              →  service/* (network scrapers, AI, lyrics, RPC)
                              →  common (utilities, logger, constants)
```

**Strict dependency rule:** higher layers depend only on lower layers, never the
reverse. `composeApp` talks to `data` **only through `domain` interfaces** — it
does `implementation(projects.data)` purely so Koin can resolve the
implementations at runtime, but compile-time it codes against `domain`.

- Package root: `com.maxrave.simpmusic`
- Version: `version-name = "1.4.5"`, `version-code = "57"` (single source of
  truth: `gradle/libs.versions.toml`).
- DI framework: **Koin** (BOM `4.2.1`) — **not Hilt**.
- Build: **Gradle Kotlin DSL** + **version catalog** at `gradle/libs.versions.toml`.

---

## 2. The 21-Module Graph

### 2.1 `settings.gradle.kts` — module wiring

All 19 `include(...)` entries plus 2 app modules already at root level give the
21 modules. The critical trick: **`core/` is a git submodule**, and its
sub-paths are *remapped* via `project(":x").projectDir = File(...)`.

```kotlin
// settings.gradle.kts (verbatim structure)
rootProject.name = "SimpMusic"
include(
    ":androidApp", ":wearApp", ":composeApp", ":desktopApp",
    ":common", ":data", ":domain",
    ":ktorExt", ":kotlinYtmusicScraper", ":spotify",
    ":aiService", ":lyricsService",
    ":media-jvm", ":media-jvm-ui", ":media3", ":media3-ui",
    ":crashlytics", ":crashlytics-empty",
    ":kizzy",
)

// core/ is a submodule. settings.gradle.kts resolves the dir defensively:
// if rootDir/../core exists use it, else rootDir/./core. Same for service/ and media/.
val coreDir    = if (File(rootDir, "../core").exists())         File(rootDir, "../core")         else File(rootDir, "./core")
val serviceDir = if (File(rootDir, "../core/service").exists()) File(rootDir, "../core/service") else File(rootDir, "./core/service")
val mediaDir   = if (File(rootDir, "../core/media").exists())   File(rootDir, "../core/media")   else File(rootDir, "./core/media")

// core modules
project(":common").projectDir = File(coreDir, "common")
project(":data").projectDir   = File(coreDir, "data")
project(":domain").projectDir = File(coreDir, "domain")

// service modules
project(":ktorExt").projectDir             = File(serviceDir, "ktorExt")
project(":aiService").projectDir           = File(serviceDir, "aiService")
project(":lyricsService").projectDir       = File(serviceDir, "lyricsService")
project(":kotlinYtmusicScraper").projectDir = File(serviceDir, "kotlinYtmusicScraper")
project(":spotify").projectDir             = File(serviceDir, "spotify")
project(":kizzy").projectDir               = File(serviceDir, "kizzy")

// media modules
project(":media-jvm").projectDir    = File(mediaDir, "media-jvm")
project(":media-jvm-ui").projectDir = File(mediaDir, "media-jvm-ui")
project(":media3").projectDir       = File(mediaDir, "media3")
project(":media3-ui").projectDir    = File(mediaDir, "media3-ui")

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
```

`enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")` is **mandatory** — every
module uses `projects.xxx` (e.g. `projects.media3Ui`, `projects.mediaJvm`) in its
dependency block. Without it, those accessors don't exist and the build fails.

**`pluginManagement` + `dependencyResolutionManagement` repositories** (both
blocks in `settings.gradle.kts`) include, in order:

```
google()  mavenCentral()  gradlePluginPortal()
maven("https://jitpack.io")
maven("https://oss.sonatype.org/content/repositories/snapshots/")
maven("https://jogamp.org/deployment/maven")
// dependencyResolutionManagement ALSO adds:
maven("https://raw.githubusercontent.com/bravepipeproject/maven-repo/master/repository")
```

`repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)` — modules must NOT
declare their own repositories. The Brave maven repo is required for the
`brave-newpipe` extractor used by the YT scraper. The `jogamp` repo is for VLCJ
native bindings (desktop media). The `foojay-resolver-convention` plugin
(`1.0.0`) provides JDK toolchain auto-provisioning.

### 2.2 Module → include-name → path table

| Gradle name | Filesystem path | Type | KMP targets |
|---|---|---|---|
| `:androidApp` | `androidApp/` | Android application | Android only |
| `:wearApp` | `wearApp/` | Android application | Android (Wear) only |
| `:composeApp` | `composeApp/` | **KMP library** (shared UI) | android + jvm (+ ios commented) |
| `:desktopApp` | `desktopApp/` | KMP app (single jvm target) | jvm |
| `:common` | `core/common/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:domain` | `core/domain/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:data` | `core/data/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:ktorExt` | `core/service/ktorExt/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:kotlinYtmusicScraper` | `core/service/kotlinYtmusicScraper/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:spotify` | `core/service/spotify/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:aiService` | `core/service/aiService/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:lyricsService` | `core/service/lyricsService/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:kizzy` | `core/service/kizzy/` | KMP library | android + jvm + iosArm64 + iosSimulatorArm64 |
| `:media3` | `core/media/media3/` | **Android library** (pure) | Android only |
| `:media3-ui` | `core/media/media3-ui/` | **Android library** (Compose) | Android only |
| `:media-jvm` | `core/media/media-jvm/` | **JVM `java-library`** | JVM only |
| `:media-jvm-ui` | `core/media/media-jvm-ui/` | **JVM `java-library`** (Compose) | JVM only |
| `:crashlytics` | `crashlytics/` | Android library (Sentry) | Android only |
| `:crashlytics-empty` | `crashlytics-empty/` | Android library (no-op) | Android only |

That's **21 modules total** (3 are "in repo root": androidApp, wearApp,
composeApp, desktopApp; the rest live under `core/` via the submodule, plus the
two crashlytics modules at root).

### 2.3 ASCII dependency diagram

```
                         ┌──────────────┐      ┌──────────────┐
                         │  :androidApp │      │   :wearApp   │   (pure Android,
                         │  (Android)   │      │ (Android/Wear)│    no KMP, isolated)
                         └──────┬───────┘      └──────────────┘
                                │ implementation
            ┌───────────────────┼─────────────────────────┐
            │                   │                          │
   ┌────────▼─────────┐   ┌─────▼──────┐         ┌──────────▼──────────┐
   │   :composeApp    │   │   :data    │         │ :crashlytics  OR    │
   │  (KMP shared UI) │   │ (runtime DI│         │ :crashlytics-empty  │
   │  android + jvm   │   │  resolve)  │         │ (FOSS vs Full)      │
   └───┬────┬────┬────┘   └────────────┘         └─────────────────────┘
       │    │    │ api(common), api(domain), implementation(data)
       │    │    └────────────────────────────────┐
       │    │  androidMain: api(:media3),          │
       │    │  api(:media3-ui)                     │
       │    │  jvmMain: implementation(:media-jvm-ui)
       │    │                                      │
   ┌───▼─────────┐                          ┌──────▼──────────────────────┐
   │  :desktopApp │ implementation(:composeApp,│ :composeApp also pulls     │
   │ (jvm only)   │  :media-jvm-ui)            │ Coil, Koin, Navigation,   │
   └──────────────┘                          │ Lottie(compottie), Haze... │
                                             └────────────────────────────┘

        ╔══════════════════ CLEAN ARCHITECTURE CORE (core/ submodule) ═══════════╗
        ║                                                                        ║
        ║   :composeApp ─▶ :domain ─▶ :data ─▶ service/* ─▶ :common               ║
        ║                                                                        ║
        ║   :data implementation:                                                ║
        ║      :common  :domain                                                  ║
        ║      :aiService  :lyricsService  :spotify  :kotlinYtmusicScraper :kizzy ║
        ║      androidMain → :media3 ;  jvmMain → :media-jvm                      ║
        ║                                                                        ║
        ║   :kotlinYtmusicScraper → :domain :common :ktorExt                      ║
        ║   :spotify              → :ktorExt           (+ libs.common)            ║
        ║   :aiService            → :domain                                       ║
        ║   :lyricsService        → :domain :common :ktorExt                      ║
        ║   :kizzy                → :common :domain :ktorExt                       ║
        ║   :ktorExt              → (no internal deps — leaf above :common)        ║
        ║   :domain               → :common                                       ║
        ║   :common               → (leaf)                                        ║
        ╚════════════════════════════════════════════════════════════════════════╝

        ┌──── ANDROID MEDIA ────┐        ┌──── JVM/DESKTOP MEDIA ────┐
        │ :media3   → :common    │        │ :media-jvm    → :common    │
        │            :domain     │        │               :domain      │
        │ :media3-ui→ :common    │        │ :media-jvm-ui → :common     │
        │            :domain     │        │               :domain       │
        │            (Compose)   │        │               :media-jvm    │
        └────────────────────────┘        └────────────────────────────┘
```

**Key edges to remember:**
- `:androidApp` depends on `:composeApp`, `:data`, and **conditionally**
  `:crashlytics` (Full) or `:crashlytics-empty` (FOSS).
- `:desktopApp` depends on `:composeApp` + `:media-jvm-ui`.
- `:composeApp` `androidMain` adds `api(:media3)` + `api(:media3-ui)`;
  `jvmMain` adds `implementation(:media-jvm-ui)`.
- `:data` is the convergence hub: it pulls **all** service modules and both
  media backends (per source set) so Koin can wire concrete repositories.
- `:wearApp` is a fully standalone Android app — **no** dependency on any KMP or
  core module. It talks to the phone app via Google Play Services Wearable
  DataLayer (`libs.play.services.wearable`).

---

## 3. The `core/` Git Submodule

`core/` is a **git submodule** pointing at a separate repo:

```ini
# .gitmodules
[submodule "core"]
    path = core
    url = https://github.com/maxrave-dev/core
```

```ini
# core/.git
gitdir: ../.git/modules/core
```

**Consequences for reconstruction:**
1. After cloning the parent repo you MUST run `git submodule update --init
   --recursive`, otherwise `core/` is empty and the build fails at settings
   evaluation (the `File(coreDir, ...)` paths won't exist).
2. The settings script's `if (File(rootDir, "../core").exists())` fallback
   exists so that `core` can be developed *either* nested (`./core`) *or* as a
   sibling checkout (`../core`) of the parent — used when working on the core
   repo standalone with the app as a sibling.
3. `common`, `domain`, `data`, all `service/*`, and all `media/*` modules
   physically live in the submodule. Only `androidApp`, `wearApp`, `composeApp`,
   `desktopApp`, `crashlytics`, `crashlytics-empty`, `gradle/`, and root build
   files live in the parent repo.

---

## 4. Root Build & Plugin Management

### 4.1 `build.gradle.kts` (root)

Declares every plugin with `apply false` (catalog aliases), then two global
`subprojects {}` configurations:

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.aboutlibraries.multiplatform) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.sentry.gradle) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.jetbrains.kotlin.jvm) apply false
    alias(libs.plugins.build.config) apply false
    alias(libs.plugins.osdetector) apply false
    alias(libs.plugins.conveyor) apply false
}

tasks.register<Delete>("Clean") { delete(rootProject.layout.buildDirectory) }
```

Two global `subprojects {}` behaviors that every reconstruction must preserve:

1. **Compose compiler reports** — when `-PenableComposeCompilerReports=true`,
   adds `reportsDestination`/`metricsDestination` compiler args writing to
   `build/compose_metrics`.

2. **nanojson version force** (resolution strategy, applied to *all*
   configurations of *all* subprojects):
   ```kotlin
   configurations.all {
       resolutionStrategy {
           force("com.github.TeamNewPipe:nanojson:c7a6c1c08d16b6d5ecded34758e6415e07be2166")
       }
   }
   ```
   **Why:** PipePipe and Brave NewPipe extractors depend on different nanojson
   commits; Gradle would pick the older one (missing
   `JsonArray.streamAsJsonObjects()`), causing a runtime `NoSuchMethodError`.
   The force pins a commit newer than both. **Do not remove this.**

### 4.2 Version catalog — plugin aliases (`gradle/libs.versions.toml`)

Key versions (single source of truth):

```toml
version-name = "1.4.5"   ;  version-code = "57"
android  = "9.1.1"        # AGP 9.x
kotlin   = "2.3.21"
ksp      = "2.3.6"
composeMultiplatform = "1.11.0"
compose-bom = "2026.05.01"
koin-bom = "4.2.1"
room     = "2.8.4"
ktor     = "3.5.0"
media3   = "1.10.1"       # Android ExoPlayer
vlcj     = "4.12.1"       # Desktop VLC bindings
vlc      = "3.0.23"       # bundled VLC native version
buildkonfig = "0.21.2"
conveyor = "2.0"
sentry-jvm = "8.42.0" ; sentry-android = "8.42.0"
wear-compose = "1.4.0"
```

Plugin aliases:

```toml
[plugins]
android-application = "com.android.application"          @ android (9.1.1)
android-library     = "com.android.library"              @ android
compose-compiler    = "org.jetbrains.kotlin.plugin.compose" @ kotlin
kotlin-serialization = "org.jetbrains.kotlin.plugin.serialization" @ serialization
kotlin-parcelize    = "org.jetbrains.kotlin.plugin.parcelize" @ kotlin
ksp                 = "com.google.devtools.ksp"          @ ksp
aboutlibraries      = "com.mikepenz.aboutlibraries.plugin.android" @ aboutlibraries
aboutlibraries-multiplatform = "com.mikepenz.aboutlibraries.plugin" @ aboutlibraries
room                = "androidx.room"                    @ room
sentry-gradle       = "io.sentry.android.gradle"         @ sentry-gradle-android
android-lint        = "com.android.lint"                 @ android
compose-multiplatform = "org.jetbrains.compose"          @ composeMultiplatform
kotlin-multiplatform  = "org.jetbrains.kotlin.multiplatform" @ kotlin
android-kotlin-multiplatform-library = "com.android.kotlin.multiplatform.library" @ android
jetbrains-kotlin-jvm = "org.jetbrains.kotlin.jvm"        @ kotlin
build-config        = "com.codingfeline.buildkonfig"     @ buildkonfig
packagedeps         = "io.github.kdroidfilter.compose.linux.packagedeps"
osdetector          = "com.google.osdetector"
vlc-setup           = "ir.mahozad.vlc-setup" version "0.1.0"
conveyor            = "dev.hydraulic.conveyor"           @ conveyor
```

Note `com.android.kotlin.multiplatform.library` — this is **AGP 9's KMP Android
library plugin** (the modern replacement for `com.android.library` inside a KMP
module). Every KMP module that targets Android uses *this*, not the legacy
`com.android.library` (which is only used by the Android-only modules `media3`,
`media3-ui`, `crashlytics`, `crashlytics-empty`).

---

## 5. Per-Module KMP Target Setup

### 5.1 The KMP-library pattern (common / domain / data / services)

Every KMP module that targets Android uses the **AGP 9 KMP Android plugin** and
declares the Android target *inside* the `kotlin {}` block (not a top-level
`android {}` block). Canonical shape:

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)  // AGP 9 KMP variant
    alias(libs.plugins.android.lint)
    // + ksp / serialization / parcelize / room as needed
}

kotlin {
    jvmToolchain(21)
    android {
        namespace = "com.maxrave.<module>"   // unique per module
        compileSdk = 37
        minSdk = 26
    }

    val xcfName = "<module>Kit"
    iosArm64          { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm {}

    sourceSets {
        commonMain { dependencies { /* shared */ } }
        commonTest { dependencies { implementation(libs.kotlin.test) } }
        androidMain { dependencies { /* android-only */ } }
        iosMain     { dependencies { /* ios-only */ } }
        jvmMain     { dependencies { /* jvm-only */ } }
    }
}

tasks.withType<CompileArtProfileTask> { enabled = false }   // present in every KMP module
```

**`tasks.withType<CompileArtProfileTask> { enabled = false }`** appears in
*every* core/service KMP module — disables AGP's baseline-profile compilation
task (it conflicts with the KMP Android library plugin / isn't needed for
libraries). The import is
`com.android.build.gradle.internal.tasks.CompileArtProfileTask`.

**Per-module Android namespaces** (must be unique; reconstruct exactly):

| Module | namespace |
|---|---|
| `:common` | `com.maxrave.common` |
| `:domain` | `com.maxrave.domain` |
| `:data` | `com.maxrave.data` |
| `:ktorExt` | `com.maxrave.ktorext` |
| `:kotlinYtmusicScraper` | `com.maxrave.kotlinytmusicscraper` |
| `:spotify` | `com.maxrave.spotify` |
| `:aiService` | `org.simpmusic.aiservice` |
| `:lyricsService` | `org.simpmusic.lyrics` |
| `:kizzy` | `com.my.kizzy` |
| `:media3` | `com.maxrave.media3` |
| `:media3-ui` | `com.maxrave.media3.ui` |
| `:crashlytics` / `:crashlytics-empty` | `org.simpmusic.crashlytics` (same — they're mutually exclusive) |
| `:composeApp` (android target) | `com.maxrave.simpmusic.composeapp` |
| `:androidApp` | `com.maxrave.simpmusic` |
| `:wearApp` | `com.maxrave.simpmusic.wear` |

All KMP/Android modules use `compileSdk = 37`, `minSdk = 26` (except `wearApp`
which uses `minSdk = 30`). The two app modules use `targetSdk = 36`.

### 5.2 Per-module dependency blocks (concrete)

**`:common`** (leaf, no internal deps):
```kotlin
commonMain: kotlin.stdlib, kermit.logging, api(kotlinx.datetime), api(uri)
// iosArm64/iosSimulatorArm64/jvm/android targets; xcfName = "commonKit"
```

**`:domain`** — plugins add `ksp`, `kotlin.parcelize`, `kotlin.serialization`:
```kotlin
commonMain: kotlin.stdlib, room.runtime, kotlinx.serialization.json,
            implementation(projects.common), api(androidx.paging.common)
// xcfName = "domainKit"
```
Note `:domain` depends on Room runtime + Paging — domain entities are Room
`@Entity` classes and `PagingSource` types live here.

**`:data`** — the hub. Plugins: `kotlin.multiplatform`,
`android.kotlin.multiplatform.library`, `android.lint`, `kotlin.serialization`,
`room`, `ksp`. Targets include full iOS (`iosArm64()` + `iosSimulatorArm64()`
with `isStatic = true` and `linkerOpts.add("-lsqlite3")` for the native SQLite
driver).
```kotlin
room { schemaDirectory("$projectDir/schemas") }

commonMain:
  implementation(projects.common, projects.domain,
                 projects.aiService, projects.lyricsService, projects.spotify,
                 projects.kotlinYtmusicScraper, projects.kizzy)
  kotlin.stdlib, kotlinx.serialization.json, datastore.preferences,
  room.runtime, androidx.sqlite.bundled, androidx.room.migration, koin.core
androidMain: koin.android, projects.media3, room.ktx
jvmMain:     projects.mediaJvm, nowplaying, jna, jna.platform
iosMain:     (none extra)

// Top-level KSP wiring for Room across all targets:
dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
}
// compilerOptions: -Xmulti-dollar-interpolation, -Xwhen-guards
```
`:data` is the only module pulling **all five** service modules + **both** media
backends (android→media3, jvm→media-jvm). This is where Koin binds domain
interfaces to concrete repositories.

**`:ktorExt`** (shared HTTP client base):
```kotlin
commonMain: api(ktor.client.core), api(ktor.client.cio), ktor.client.encoding
androidMain & jvmMain: ktor.client.okhttp, brotli.dec
iosMain: ktor.client.darwin
// compilerOptions: -Xexpect-actual-classes ; xcfName = "ktorExtKit"
```
Different Ktor engines per platform: OkHttp on Android/JVM, Darwin on iOS, CIO in
common. Brotli decoder added on JVM/Android.

**`:kotlinYtmusicScraper`** (the YT Music hidden-API scraper):
```kotlin
commonMain: projects.domain, projects.common, projects.ktorExt,
            okio, kotlinx.datetime, ktor.client.encoding/content.negotiation,
            ktor.serialization.kotlinx.json/xml/protobuf, kotlin.reflect,
            ktor.client.logging, ksoup.html, ksoup.entities
androidMain & jvmMain: pipepipe.extractor, brave.extractor, okhttp3.okhttp
                       (android also: koin.android, ffmpeg.kit.audio, gson)
// compilerOptions: -Xexpect-actual-classes
// configurations.all { exclude(group="com.google.protobuf", module="protobuf-java") }
```
**Gotcha:** excludes `protobuf-java` (full) globally so Brave's `protobuf-javalite`
wins — PipePipe brings the full variant and the two collide in the same
namespace → DEX duplicate-class failure.

**`:spotify`** (Spotify Canvas + lyrics + TOTP auth):
```kotlin
commonMain: projects.ktorExt, ktor.* (encoding, json, content.negotiation,
            protobuf, logging), kotlin.reflect, kotlin.test, libs.common,
            libs.logging
androidMain & jvmMain: kotlin.onetimepassword   // TOTP for Spotify token auth
```

**`:aiService`** (OpenAI / Gemini):
```kotlin
commonMain: projects.domain, ktor.client.core, gemini.kotlin
androidMain & jvmMain: ktor.client.okhttp ; iosMain: ktor.client.darwin
jvmToolchain(21)
```

**`:lyricsService`** (LRCLIB / SimpMusic Lyrics / BetterLyrics):
```kotlin
commonMain: projects.domain, projects.common, projects.ktorExt,
            kotlinx.datetime, ktor.* , kotlinx.serialization.json, kotlin.reflect
```

**`:kizzy`** (Discord Rich Presence):
```kotlin
commonMain: projects.common, projects.domain, projects.ktorExt,
            ktor.* (encoding/json/content.negotiation/protobuf/logging),
            kotlin.reflect, kotlin.test, libs.common, libs.logging, okio
```

### 5.3 Android-only media modules (legacy `com.android.library`)

`:media3` and `:media3-ui` are **NOT KMP** — they use `alias(libs.plugins.android.library)`
with a top-level `android {}` block and `jvmToolchain(21)`:

```kotlin
// :media3
plugins { alias(libs.plugins.android.library) }
android { namespace = "com.maxrave.media3"; compileSdk = 37; defaultConfig { minSdk = 26 } }
dependencies {
    implementation(projects.common, projects.domain)
    platform(libs.koin.bom), koin.core, koin.android
    coil.compose, coil.network.okhttp
    media3.exoplayer + ui + api(session) + dash + hls + rtsp + smoothstreaming
        + workmanager + datasource.okhttp
    okhttp3.logging.interceptor, coroutines.guava
}
// compilerOptions: -Xmulti-dollar-interpolation, -Xwhen-guards

// :media3-ui  — adds compose-compiler plugin + buildFeatures { compose = true }
// deps: compose BOM, material3.lib, compose.ui, media3.compose, + same media3 set
//       uses project(":common")/project(":domain") (string form, not typesafe accessor)
```

### 5.4 JVM-only media modules (`java-library`)

`:media-jvm` and `:media-jvm-ui` are plain **JVM `java-library`** modules (no
android, no KMP). They use `JvmTarget.JVM_17` despite `sourceCompatibility = 21`:

```kotlin
// :media-jvm (VLCJ player adapter)
plugins {
    id("java-library")
    alias(libs.plugins.jetbrains.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
java { sourceCompatibility = VERSION_21; targetCompatibility = VERSION_21 }
kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17; freeCompilerArgs.add("-Xwhen-guards") }
    dependencies {
        implementation(projects.common, projects.domain)
        platform(libs.koin.bom), koin.jvm, kotlinx.serialization.json, kotlinx.coroutinesSwing
        implementation(libs.vlcj)   // VLC Java bindings
    }
}

// :media-jvm-ui — adds compose-compiler plugin; deps add:
//   projects.mediaJvm, compose.ui, compose.material3, coil.compose,
//   coil.network.okhttp, koin.compose, vlcj
```
**Gotcha:** `media-jvm` uses `id("java-library")` + Kotlin JVM and puts its deps
inside `kotlin { dependencies { } }` — source root is `src/main/java/...` (e.g.
`com/simpmusic/media_jvm/di`), **not** `commonMain`. These are not KMP modules.

### 5.5 Crashlytics swap (FOSS vs Full)

Two Android-library modules with the **same namespace** `org.simpmusic.crashlytics`
and the same public API surface (one real, one no-op). `:androidApp` picks one at
configuration time:

```kotlin
// androidApp/build.gradle.kts
if (isFullBuild) implementation(projects.crashlytics)        // Sentry (libs.sentry.android)
else            implementation(projects.crashlyticsEmpty)    // no-op
```
`:crashlytics` deps: `projects.domain`, core.ktx, appcompat, material,
`libs.sentry.android`. `:crashlytics-empty` deps: `projects.common`,
`projects.domain`, core.ktx, appcompat, material (no Sentry). Both compile to
JVM 17.

---

## 6. The App Modules

### 6.1 `:composeApp` — shared KMP UI library

This is the **largest** module: all shared UI, ViewModels, navigation, DI
wiring. Plugins:

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.aboutlibraries.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.build.config)        // BuildKonfig
    alias(libs.plugins.osdetector)
    alias(libs.plugins.packagedeps)
    alias(libs.plugins.vlc.setup)           // VLC native downloader lives HERE
}
```

**Kotlin experimental compiler flags** (the whole module relies on these):
```kotlin
kotlin { compilerOptions {
    freeCompilerArgs.add("-Xwhen-guards")
    freeCompilerArgs.add("-Xcontext-parameters")
    freeCompilerArgs.add("-Xmulti-dollar-interpolation")
    freeCompilerArgs.add("-Xexpect-actual-classes")
} }
```

**Targets:** `android { namespace = "com.maxrave.simpmusic.composeapp"; compileSdk = 37; minSdk = 26; withJava(); androidResources { enable = true }; compilerOptions { jvmTarget = JVM_17 } }` and `jvm()`. The iOS targets
(`iosArm64()`, `iosSimulatorArm64()` with `ComposeApp` static framework) are
present but **commented out** — iOS app is not yet shipped.

**Dependency highlights by source set:**
```kotlin
// shared (sourceSets.dependencies): platform(compose.bom), platform(koin.bom), commons.io
androidMain:
  api(platform(koin.bom)), api(koin.android), koin.androidx.compose,
  jetbrains.ui.tooling.preview, constraintlayout.compose,
  api(work.runtime.ktx), api(startup.runtime),
  api(projects.media3), api(projects.media3Ui)
commonMain:
  runtime, foundation, compose.material3, compose.ui, components.resources,
  androidx.lifecycle.viewmodelCompose/runtimeCompose,
  compose.material3.adaptive, material.ripple, material.icons.core/extended,
  api(projects.common), api(projects.domain), implementation(projects.data),
  navigation.compose, kotlinx.serialization.json,
  api(coil.compose), api(coil.network.okhttp), api(kmpalette.core/network),
  ktor.client.cio, datastore.preferences,
  compottie (+ dot/network/resources)  // Lottie
  androidx.paging.common, paging.compose,
  aboutlibraries + compose.m3,
  koin.core/compose/compose.viewmodel,
  api(markdown), haze + haze.material, api(cmptoast), file.picker,
  liquid.glass + liquid.glass.shape
jvmMain:
  compose.desktop.currentOs, kotlinx.coroutinesSwing, sentry.jvm,
  native.tray, projects.mediaJvmUi
```
**Note:** `composeApp` exposes `:common`, `:domain`, `:media3`, `:media3-ui` as
`api(...)` so downstream `:androidApp`/`:desktopApp` see them transitively;
`:data` is `implementation(...)` (runtime-only, enforces the clean-arch rule —
UI must not compile against `data` types directly).

**BuildKonfig** generates `com.maxrave.simpmusic.BuildKonfig` with:
- `versionName: String` (from `libs.versions.version.name`)
- `versionCode: Int`
- `sentryDsn: String` — populated from `local.properties` `SENTRY_DSN` only when
  `isFullBuild`, else `""`.

`isFullBuild` is read from `extra["isFullBuild"] == "true"` (passed via
`-PisFullBuild=true`).

**aboutLibraries** exports license data to
`src/commonMain/composeResources/files/aboutlibraries.json` with
`collect.configPath = ../config`, `DuplicateMode.MERGE`, `DuplicateRule.SIMPLE`.

**Gradle 9 wiring fix:** an `afterEvaluate {}` block forces
`prepare*ArtProfile` AGP tasks to `dependsOn("generateBuildKonfig")` (BuildKonfig
0.21 doesn't auto-wire its output into AGP 9's strict task-dependency
validation).

**VLC native bundling lives in `:composeApp`** (the `vlcSetup {}` block + a large
set of custom cross-OS download tasks `vlcSetupLinuxCi`, `vlcSetupMacArmCi`,
`vlcSetupMacX64Ci`, `vlcSetupWindowsX64Ci`, `vlcSetupWindowsArmCi`, and the
aggregate `vlcSetupAll`). It populates
`vlc-natives/{linux-x64,macos-arm64,macos-x64,windows-x64,windows-arm64}/`.
It is deliberately **not** in `:desktopApp` because `vlc.setup` eagerly iterates
tasks at apply time, which force-realizes Conveyor's lazily-registered
`writeConveyorConfig` before `kotlin.multiplatform` creates `jvmJar` →
"Task with name 'jar' not found". Run via
`./gradlew :composeApp:vlcSetup --no-configuration-cache`.

### 6.2 `:androidApp` — Android entry point

`alias(libs.plugins.android.application)` + `sentry.gradle` + `compose.compiler`.
`compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`, `applicationId =
"com.maxrave.simpmusic"`, Java 21, `multiDexEnabled = true`,
`isCoreLibraryDesugaringEnabled = true`.

Build types:
- `release`: signed (`signingConfigs["release"]` from `local.properties` /
  env vars `KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`), `isMinifyEnabled =
  true`, `isShrinkResources = true`, ABI splits (`armeabi-v7a`, `arm64-v8a`,
  `x86_64`, `isUniversalApk = true`), proguard.
- `debug`: `applicationIdSuffix = ".dev"`, `versionNameSuffix = "-dev"`, no minify.

`buildFeatures { viewBinding = true; compose = true; buildConfig = true }`.
`localeFilters` enumerates ~28 supported locales. `ndk.abiFilters` = the 3 ABIs.

Dependencies: `coreLibraryDesugaring(libs.desugaring)`, activity.compose,
customactivityoncrash, easypermissions, legacy.support.v4, coroutines.android,
coroutines.play.services, glance (+ appwidget + material3), play.services.wearable,
media3.session, `projects.composeApp`, `projects.data`, and the conditional
crashlytics module. The `sentry {}` block: `ignoredFlavors = ["foss"]`,
`ignoredBuildTypes = ["debug"]`, ProGuard mapping upload only on Full builds.
A `CleanSentryMetaTask` deletes `sentry-debug-meta.properties` for FOSS release
builds.

### 6.3 `:desktopApp` — Desktop JVM app

Plugins **in this exact order** (order is load-bearing):
```kotlin
alias(libs.plugins.compose.multiplatform)   // 1 — provides `jar`
alias(libs.plugins.conveyor)                // 2 — must apply AFTER a `jar` exists
alias(libs.plugins.compose.compiler)        // 3
alias(libs.plugins.kotlin.multiplatform)    // 4 — would override `jar`→`jvmJar` if before conveyor
// vlc.setup deliberately NOT here (see §6.1)
```
`kotlin { jvmToolchain(21); jvm { ... JvmTarget.JVM_21 } }`. Single `jvmMain`
source set:
```kotlin
jvmMain: project(":composeApp"), compose.desktop.currentOs,
         kotlinx.coroutinesSwing, sentry.jvm, native.tray,
         projects.mediaJvmUi, commons.io
```
`mainClass = "com.maxrave.simpmusic.MainKt"` (entry:
`desktopApp/src/jvmMain/kotlin/com/maxrave/simpmusic/Main.kt`).

Packaging: dual path — `compose.desktop.application` (jpackage: Dmg/Msi/AppImage,
ProGuard with `optimize/obfuscate` + `proguard-desktop-rules.pro`) **and**
Conveyor 2.0 (`writeConveyorConfig` appends `app.fsname`, `app.display-name`,
`app.rdns-name = com.maxrave.simpmusic`, and overrides `app.inputs` with the
ProGuard'd jar directory). Per-arch Conveyor configs feed
`linuxAarch64/linuxAmd64/macAarch64/macAmd64/windowsAarch64/windowsAmd64` with
`libs.compose.<os>.<arch>` native binaries. Custom tasks:
`buildLinuxAppImage`, `buildMacZipAmd64`, `buildMacZipAarch64`,
`buildWindowsMsix`, `packageConveyorAppImage`. macOS Info.plist registers the
`simpmusic://` URL scheme + `audio`/`fetch`/`processing` background modes.
`appResourcesRootDir = rootDir.resolve("vlc-natives/")` bundles VLC natives.
`version = libs.versions.version.name.get().removeSuffix("-hf")`.

### 6.4 `:wearApp` — Wear OS companion (standalone Android)

`alias(libs.plugins.android.application)` + `compose.compiler`. `minSdk = 30`,
`targetSdk = 36`, same `applicationId = "com.maxrave.simpmusic"`,
`namespace = "com.maxrave.simpmusic.wear"`. Java 21, `buildFeatures { compose =
true }`. Signed release with minify. Deps: wear.compose.material/foundation/
navigation, wear, play.services.wearable, coroutines.play.services,
activity.compose, core.ktx, coroutines.android, lifecycle.runtimeCompose/
viewmodelCompose, coil.compose/network.okhttp. **No core/KMP module
dependencies** — fully isolated; communicates with the phone app over the Play
Services Wearable DataLayer.

---

## 7. Source-Set Layout & `expect`/`actual` Convention

### 7.1 Directory convention

Each KMP module uses standard Kotlin source-set directories:
```
src/
  commonMain/kotlin/...   ← shared code (the bulk)
  commonTest/kotlin/...
  androidMain/kotlin/...  ← Android actuals & Android-only code
  jvmMain/kotlin/...      ← Desktop/JVM actuals
  iosMain/kotlin/...      ← shared iOS actuals
  iosArm64Main/...        ← device-specific (rare; e.g. data's Room driver loader)
  iosSimulatorArm64Main/...
  iosX64Main/...
  composeResources/...    ← Compose MP resources (strings, files) — composeApp
  schemas/                ← Room exported schemas — data module only
```

**File-suffix convention** for platform implementations of an `expect`:
- `Foo.kt` in `commonMain` declares `expect`.
- `Foo.android.kt` in `androidMain`, `Foo.jvm.kt` in `jvmMain`, `Foo.ios.kt` in
  `iosMain` declare the matching `actual`.

The same `.android.kt` / `.jvm.kt` suffix is also used for platform **overrides
of whole files** that aren't strictly `expect`/`actual` (e.g.
`Platform.android.kt`, `Loader.android.kt`).

### 7.2 The `expect`/`actual` surface in `:composeApp`

`expect` declarations live under
`composeApp/src/commonMain/kotlin/com/maxrave/simpmusic/expect/`:

| File | `expect` declaration | Android actual | Desktop (jvm) actual | iOS actual |
|---|---|---|---|---|
| `OpenUrl.kt` | `fun openUrl(url)` / `fun shareUrl(title, url)` | Intent ACTION_VIEW / ACTION_SEND (Koin gets `AppCompatActivity`) | `java.awt.Desktop.browse` / clipboard copy + toast | — |
| `CopyToClipboard.kt` | clipboard ops | Android clipboard | AWT clipboard | — |
| `FolderPath.kt` | folder path resolution | Android | JVM | — |
| `Orientation.kt` | screen orientation lock | Android | JVM no-op | — |
| `ToggleMiniPlayer.kt` | `fun toggleMiniPlayer()` | no-op | toggles `MiniPlayerManager.isOpen` | no-op |
| `ui/MediaPlayerView.kt` | video surface composable | ExoPlayer `PlayerView` | VLCJ surface | — |
| `ui/LiquidGlass.kt` | liquid-glass blur effect | Android impl | JVM impl | — |
| `ui/Cookies.kt` | WebView cookie access | Android WebView | JVM | — |
| `ui/FilePicker.kt`, `ui/PhotoPicker.kt`, `ui/Bitmap.kt`, `ui/Scrollbar.kt`, `ui/OpenEq.kt` | various | Android | JVM | — |

Top-level `Platform.kt`:
```kotlin
sealed class Platform {
    object Android : Platform()
    object iOS : Platform()
    object Desktop : Platform()
    fun osName(): String = when (this) {
        Android -> "android"; iOS -> "iOS"
        Desktop -> System.getProperty("os.name") ?: "jvm"
    }
}
expect fun getPlatform(): Platform
```
Actuals: `Platform.android.kt` → `Platform.Android`, `Platform.jvm.kt` →
`Platform.Desktop`, `Platform.ios.kt` → `Platform.iOS`. Runtime checks use
`if (getPlatform() == Platform.Desktop) { … }`.

Example actual (Android `openUrl` resolves the Activity via Koin, not a passed
context):
```kotlin
actual fun openUrl(url: String) {
    val context: AppCompatActivity = getKoin().get()
    val browserIntent = Intent(Intent.ACTION_VIEW, url.toUri())
    browserIntent.setFlags(FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(browserIntent)
}
```
The JVM `toggleMiniPlayer` flips a desktop-only singleton:
```kotlin
actual fun toggleMiniPlayer() {
    MiniPlayerManager.isOpen = !MiniPlayerManager.isOpen
}
```

### 7.3 `:ktorExt` and `:kotlinYtmusicScraper` use `-Xexpect-actual-classes`

These modules declare `expect class` (not just functions) for the HTTP engine /
platform pieces, hence `freeCompilerArgs.add("-Xexpect-actual-classes")` in their
`kotlin { compilerOptions { } }`. `:data` and `:composeApp` add it too.

### 7.4 `:data` per-target driver loaders

`:data` has a `di/loader/Loader.kt` `expect` with five actuals
(`Loader.android.kt`, `Loader.jvm.kt`, `Loader.ios.kt`,
`Loader.iosArm64.kt`, `Loader.iosSimulatorArm64.kt`, `Loader.iosX64.kt`) — these
provide the platform Room/SQLite driver + DataStore path. This is why `:data`
declares full iOS targets with `linkerOpts.add("-lsqlite3")`.

---

## 8. Dependency Injection (Koin) — Where Modules Live

Koin module definitions (`module { }`):
- `:composeApp` → `commonMain/.../di/ViewModelModule.kt` (binds all ViewModels).
  There is **no** `androidMain` ViewModelModule despite older CLAUDE.md notes —
  the single `ViewModelModule.kt` in `commonMain` is authoritative.
- `:data` → `commonMain/.../di/DatabaseModule.kt`, `MediaHandlerModule.kt`,
  `RepositoryModule.kt` (binds Room DB, media handler, and all repository impls
  to `domain` interfaces).
- `:media3` → `src/main/java/com/maxrave/media3/di/` (Android media DI).
- `:media-jvm` → `src/main/java/com/simpmusic/media_jvm/di/` (desktop media DI).

Koin BOM `4.2.1` is supplied via `platform(libs.koin.bom)` everywhere. Android
uses `koin.android` / `koin.androidx.compose`; JVM uses `koin.jvm` /
`koin.compose`; common uses `koin.core` / `koin.compose` /
`koin.compose.viewmodel`.

---

## 9. Configuration / Build Wiring Cheatsheet

`gradle.properties` (KMP-relevant):
```properties
org.gradle.jvmargs=-Xmx5120m -XX:+UseParallelGC
org.gradle.unsafe.configuration-cache=true     # most tasks OK; vlc-setup & Conveyor opt out
kotlin.code.style=official
kotlin.jvm.target.validation.mode=IGNORE       # JVM_17 vs source 21 mismatch is intentional
android.useAndroidX=true
android.enableJetifier=true
android.nonTransitiveRClass=true
android.dependency.useConstraints=true
```
`kotlin.jvm.target.validation.mode=IGNORE` is **required** because `media-jvm`/
`media-jvm-ui`/`composeApp.android`/`crashlytics` compile to JVM_17 while their
`sourceCompatibility`/toolchain is 21.

Plugins requiring `--no-configuration-cache`: anything VLC (`vlcExtract`,
`vlcFilterPlugins`, `vlcSetup`), Conveyor tasks, and Compose Desktop jpackage
(`AbstractJPackageTask`). These are individually marked
`notCompatibleWithConfigurationCache(...)` in `:desktopApp`.

KSP wiring: `:domain` and `:data` apply the `ksp` plugin; `:data` also applies
`room` and registers `room.compiler` for `kspAndroid`/`kspJvm`/`kspIosArm64`/
`kspIosSimulatorArm64`. `:data` sets `room { schemaDirectory("$projectDir/schemas") }`.

---

## 10. Gotchas & "Do Not Forget"

1. **Submodule first.** `git submodule update --init --recursive` before any
   build, or settings evaluation fails (empty `core/`).
2. **`TYPESAFE_PROJECT_ACCESSORS`** preview must be enabled in
   `settings.gradle.kts` — all modules use `projects.xxx`.
3. **nanojson force** in root `build.gradle.kts` `subprojects {}` — removing it
   reintroduces a runtime `NoSuchMethodError`.
4. **protobuf-java exclude** in `:kotlinYtmusicScraper` — removing it causes DEX
   duplicate-class failures (PipePipe full vs Brave javalite).
5. **Plugin order in `:desktopApp`** — `compose.multiplatform` → `conveyor` →
   `compose.compiler` → `kotlin.multiplatform`. Conveyor needs a `jar` task to
   exist when it applies.
6. **`vlc.setup` belongs in `:composeApp`, not `:desktopApp`** — eager task
   iteration vs Conveyor's lazy `writeConveyorConfig` → "Task with name 'jar' not
   found".
7. **AGP 9 KMP plugin** (`com.android.kotlin.multiplatform.library`) for KMP
   modules; legacy `com.android.library` only for the 4 Android-only modules
   (`media3`, `media3-ui`, `crashlytics`, `crashlytics-empty`).
8. **`composeApp` iOS targets are commented out** — iOS is wired at lib level
   (`common`/`domain`/`data`/services produce `*Kit` frameworks) but the app
   itself doesn't ship iOS yet.
9. **`CompileArtProfileTask` disabled** in every KMP core/service module.
10. **`:data` uses `implementation` (not `api`) from `composeApp`** — keeps the
    clean-arch rule enforced: UI compiles against `domain`, gets `data` at
    runtime only.
11. **`withJava()`** is set on `composeApp`'s android target (needed because the
    module also feeds the desktop jar pipeline / has Java interop).
12. **Crashlytics modules share a namespace** (`org.simpmusic.crashlytics`) — they
    are never both on the classpath at once.

---

## 11. Reconstruction Checklist (ordered)

1. **Create the parent repo** with `androidApp/`, `wearApp/`, `composeApp/`,
   `desktopApp/`, `crashlytics/`, `crashlytics-empty/`, `gradle/`, root build
   files, `gradle.properties`.
2. **Add `core/` as a git submodule** → `github.com/maxrave-dev/core`
   (path `core`, gitdir `../.git/modules/core`). Inside it: `common`, `data`,
   `domain`, `service/{ktorExt,kotlinYtmusicScraper,spotify,aiService,
   lyricsService,kizzy}`, `media/{media3,media3-ui,media-jvm,media-jvm-ui}`.
3. **Write `gradle/libs.versions.toml`** with the versions in §4.2 and all
   plugin aliases (note AGP `9.1.1`, Kotlin `2.3.21`, Compose MP `1.11.0`,
   Koin `4.2.1`, Room `2.8.4`, Ktor `3.5.0`).
4. **Write `settings.gradle.kts`**: pluginManagement + DRM repositories
   (incl. jitpack, sonatype-snapshots, jogamp, brave maven), the `coreDir/
   serviceDir/mediaDir` fallback logic, `include(...)` of all 19 names + the
   `project(":x").projectDir = ...` remaps, `foojay-resolver-convention 1.0.0`,
   and `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`.
5. **Write root `build.gradle.kts`**: all plugins `apply false`, the `Clean`
   task, the `subprojects {}` compose-reports block, and the nanojson
   `resolutionStrategy.force(...)`.
6. **Build `:common`** (leaf KMP lib, namespace `com.maxrave.common`, targets
   android+jvm+iosArm64+iosSimulatorArm64, `xcfName="commonKit"`,
   deps: kermit, datetime, uri).
7. **Build `:domain`** (KMP + ksp + parcelize + serialization; deps:
   `projects.common`, room.runtime, paging.common api).
8. **Build the service modules** in any order, each depending only on
   `common`/`domain`/`ktorExt` as listed in §5.2 (`ktorExt` first since others
   need it). Apply the protobuf-java exclude in `kotlinYtmusicScraper`.
9. **Build `:data`** (KMP + room + ksp; full iOS targets with `-lsqlite3`; pulls
   all 5 services; `androidMain→media3`, `jvmMain→media-jvm`; KSP room.compiler
   for all 4 targets; Koin DI modules in `commonMain/di/`).
10. **Build the media modules**: `:media3`/`:media3-ui` as
    `com.android.library` (Android-only, ExoPlayer), `:media-jvm`/`:media-jvm-ui`
    as `java-library` + kotlin-jvm (VLCJ, JVM_17).
11. **Build `:crashlytics` + `:crashlytics-empty`** (same namespace, Sentry vs
    no-op).
12. **Build `:composeApp`**: KMP (android+jvm, iOS commented), experimental
    compiler flags, BuildKonfig (versionName/Code/sentryDsn), aboutLibraries
    export, the VLC native download tasks, `api(common/domain/media3/media3-ui)`
    + `implementation(data)`, the full Compose/Koin/Coil/Navigation/Lottie/Haze
    dependency set, and the `generateBuildKonfig` → `prepare*ArtProfile`
    afterEvaluate wiring. Put `expect` decls under
    `commonMain/.../expect/` with `.android.kt`/`.jvm.kt`/`.ios.kt` actuals.
13. **Build `:androidApp`**: android.application + sentry, signing config, ABI
    splits, glance/wearable/media3.session deps, `composeApp`+`data`+conditional
    crashlytics, sentry config + CleanSentryMetaTask.
14. **Build `:desktopApp`**: plugin order compose-mp→conveyor→compose-compiler→
    kotlin-mp, single jvm target (JVM_21), `composeApp`+`media-jvm-ui` deps,
    Conveyor + jpackage packaging tasks, `MainKt` entry, VLC-natives bundling.
15. **Build `:wearApp`**: standalone android.application, Wear Compose,
    DataLayer, no core deps.
16. **Set `gradle.properties`**: `configuration-cache=true`,
    `kotlin.jvm.target.validation.mode=IGNORE`, AndroidX flags, 5 GB heap.
17. **Verify** with `./gradlew :androidApp:assembleDebug` (FOSS) and
    `./gradlew :desktopApp:run --no-configuration-cache` (run `:composeApp:vlcSetup`
    once first to populate `vlc-natives/`).

---

*Sources read for this doc:* `settings.gradle.kts`, root `build.gradle.kts`,
every module `build.gradle.kts` (21), `gradle/libs.versions.toml`,
`gradle.properties`, `.gitmodules`, `core/.git`, the
`composeApp/src/{commonMain,androidMain,jvmMain,iosMain}/.../expect/**` and
`Platform.*` files, and the `:data` `di/` + `di/loader/` source sets.
