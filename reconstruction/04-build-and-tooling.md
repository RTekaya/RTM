# 04 — Build System, Version Catalog & CI (Reconstruction Guide)

> **Scope:** Everything needed to reproduce SimpMusic's *exact* build setup: the Gradle version catalog, every module's `build.gradle.kts`, root build/settings, `gradle.properties`, FOSS vs Full variant logic, BuildKonfig keys, signing, Conveyor desktop packaging, VLC native bundling, and all GitHub Actions CI workflows. This document does **not** cover the runtime code of any module — only its build wiring.

---

## 1. Purpose & Architectural Fit

The build subsystem has no runtime code; it is pure configuration. Its job is to assemble **21 Gradle modules** into four shippable products plus a Wear companion:

| Product | Entry module | Toolchain | Packaging |
|---|---|---|---|
| Android phone APK | `:androidApp` | AGP 9.1.1, JDK 21, minSdk 26 | split + universal APK, R8/ProGuard |
| Wear OS APK | `:wearApp` | AGP 9.1.1, JDK 21, minSdk 30 | single APK, R8 |
| Desktop JVM app | `:desktopApp` (+ `:composeApp` jvmMain) | JDK 21, Compose Desktop 1.11.0 | Conveyor 2.0 → AppImage/.dmg/.msix |
| iOS frameworks | declared targets (currently **commented out** in `:composeApp`; **active** in core modules) | Kotlin Native | XCFramework (`iosArm64`, `iosSimulatorArm64`) |

The **strict dependency rule** (`composeApp → domain → data → service/* → common`) is enforced purely by what each module's `build.gradle.kts` declares via `implementation(projects.*)`. There is no convention-plugin/`buildSrc` layer — every module repeats its plugin block and reads the shared **version catalog** at `gradle/libs.versions.toml`. Type-safe project accessors (`projects.composeApp`, `projects.mediaJvmUi`, …) are enabled via `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`.

Key fixed facts:
- **Kotlin** `2.3.21`, **KSP** `2.3.6`, **Compose Multiplatform** `1.11.0`, **AGP** `9.1.1`, **Gradle wrapper** `9.3.1` (sha256 pinned).
- **App version**: `version-name = "1.4.5"`, `version-code = "57"` — single source of truth in the catalog `[versions]`, consumed everywhere via `libs.versions.version.name` / `libs.versions.version.code`.
- **compileSdk = 37** across all Android/KMP-Android modules; **targetSdk = 36**; **minSdk = 26** (phone), **30** (wear).
- **JVM toolchain = 21** everywhere; **jvmTarget** varies: `JVM_21` for app/data/media-jvm-ui, `JVM_17` for composeApp-android / media-jvm / crashlytics.

---

## 2. Version Catalog — `gradle/libs.versions.toml`

Single catalog, three sections (`[versions]`, `[libraries]`, `[plugins]`). Critical pinned versions:

```toml
[versions]
version-name = "1.4.5"
version-code = "57"

android = "9.1.1"              # AGP
kotlin = "2.3.21"
serialization = "2.3.21"       # kotlin-serialization plugin pinned to kotlin
ksp = "2.3.6"
compose-bom = "2026.05.01"     # Android Compose BOM
material3-expressive = "1.5.0-alpha20"   # androidx material3 (android-only)
composeMultiplatform = "1.11.0"
material3-multiplatform = "1.10.0-alpha05"
lifecycle = "2.10.0"
media3 = "1.10.1"
okhttp3 = "5.3.2"
room = "2.8.4"
ktor = "3.5.0"
koin-bom = "4.2.1"
coil3 = "3.4.0"
navigation = "2.9.2"           # org.jetbrains.androidx.navigation (CMP nav)
buildkonfig = "0.21.2"
sqlite = "2.6.2"               # androidx.sqlite bundled (Room KMP driver)
vlcj = "4.12.1"
vlc = "3.0.23"                 # desktop VLC native version pulled by vlc-setup
conveyor = "2.0"
sentry-android = "8.42.0"
sentry-jvm = "8.42.0"
sentry-gradle-android = "6.8.1"
wear-compose = "1.4.0"
wearable = "18.1.0"            # play-services-wearable
desugaring = "2.1.5"
```

### Notable library aliases (used below)
- Core/UI: `compose-material3` (JB MP m3), `compose-material3-lib` (androidx expressive m3), `navigation-compose`, `coil-compose`, `coil-network-okhttp`, `haze`, `haze-material`, `liquid-glass`, `liquid-glass-shape`, `compottie*`, `markdown`, `cmptoast`, `file-picker`, `native-tray`.
- Room: `room-runtime`, `room-ktx`, `room-compiler`, `androidx-sqlite-bundled`, `androidx-room-migration`.
- Ktor: `ktor-client-core`, `-cio`, `-okhttp`, `-darwin`, `-encoding`, `-logging`, `-content-negotiation`, `ktor-serialization-kotlinx-json/-xml/-protobuf`.
- Media3 (Android): `media3-exoplayer`, `-ui`, `-compose`, `-session`, `-exoplayer-dash/-hls/-rtsp/-smoothstreaming/-workmanager`, `media3-datasource-okhttp`.
- JVM/Desktop: `vlcj`, `jna`, `jna-platform`, `kotlinx-coroutinesSwing`, `vaqua`, `compose-{linux,macos,windows}-{x64,arm64}` (Conveyor per-arch compose natives), `nowplaying` (`org.simpmusic:nowplayingcenter:0.0.1`), `jmtc`.
- Scrapers (Android+JVM only): `newpipe-extractor`, `brave-extractor` (`com.github.maxrave-dev:BravePipeExtractor`), `pipepipe-extractor`, plus `gemini-kotlin` (`org.simpmusic.gemini-kotlin:openai-client`), `ffmpeg-kit-audio`.
- Wear: `wear-compose-material/-foundation/-navigation`, `wear`, `play-services-wearable`, `coroutines-play-services`.

### Plugin aliases (`[plugins]`)
```toml
android-application      = com.android.application                    @ android (9.1.1)
android-library          = com.android.library                       @ android
android-kotlin-multiplatform-library = com.android.kotlin.multiplatform.library @ android
android-lint             = com.android.lint                          @ android
compose-compiler         = org.jetbrains.kotlin.plugin.compose       @ kotlin
compose-multiplatform    = org.jetbrains.compose                     @ composeMultiplatform
kotlin-multiplatform     = org.jetbrains.kotlin.multiplatform        @ kotlin
jetbrains-kotlin-jvm     = org.jetbrains.kotlin.jvm                  @ kotlin
kotlin-serialization     = org.jetbrains.kotlin.plugin.serialization @ serialization
kotlin-parcelize         = org.jetbrains.kotlin.plugin.parcelize     @ kotlin
ksp                      = com.google.devtools.ksp                   @ ksp
room                     = androidx.room                              @ room
build-config             = com.codingfeline.buildkonfig              @ buildkonfig
aboutlibraries(-multiplatform) = com.mikepenz.aboutlibraries.plugin[.android] @ aboutlibraries
sentry-gradle            = io.sentry.android.gradle                  @ sentry-gradle-android
compose-hotReload        = org.jetbrains.compose.hot-reload          @ composeHotReload
osdetector               = com.google.osdetector                     @ osdetector
packagedeps              = io.github.kdroidfilter.compose.linux.packagedeps
vlc-setup                = ir.mahozad.vlc-setup                      @ 0.1.0  (hardcoded)
conveyor                 = dev.hydraulic.conveyor                    @ conveyor (2.0)
```

---

## 3. Root Build & Settings

### `settings.gradle.kts`
- **Repositories** (in `pluginManagement` and `dependencyResolutionManagement`, `RepositoriesMode.FAIL_ON_PROJECT_REPOS`): `google()`, `mavenCentral()`, `gradlePluginPortal()`, `jitpack.io`, `oss.sonatype.org/.../snapshots`, `jogamp.org/deployment/maven`, and (resolution only) the **bravepipeproject maven-repo** raw GitHub URL.
- `foojay-resolver-convention` `1.0.0` for JDK toolchain provisioning.
- **Git-submodule path resolution**: `core/` is a submodule. The script checks `../core` first (sibling layout) then falls back to `./core`. `coreDir`, `serviceDir`, `mediaDir` are computed, then each module's `projectDir` is re-pointed:
  - `:common→core/common`, `:data→core/data`, `:domain→core/domain`
  - `:ktorExt`, `:aiService`, `:lyricsService`, `:kotlinYtmusicScraper`, `:spotify`, `:kizzy` → `core/service/<name>`
  - `:media-jvm`, `:media-jvm-ui`, `:media3`, `:media3-ui` → `core/media/<name>`
- **All 19 `include(...)` entries** (apps + core, listed in §1 module map). `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")` is the last line.

### Root `build.gradle.kts`
- Declares every plugin with `apply false` (version source for subprojects).
- `tasks.register<Delete>("Clean")` deletes `rootProject.layout.buildDirectory`.
- `subprojects { ... }`:
  - **Compose compiler reports**: when `-PenableComposeCompilerReports=true`, adds `-P plugin:androidx.compose.compiler.plugins.kotlin:{reports,metrics}Destination=<buildDir>/compose_metrics` to every `KotlinCompile`.
  - **Forced dependency resolution** (`configurations.all { resolutionStrategy { force(...) } }`): pins
    `com.github.TeamNewPipe:nanojson:c7a6c1c08d16b6d5ecded34758e6415e07be2166`.
    **Why:** PipePipe and Brave each depend on different nanojson commits; Gradle picks PipePipe's older one which lacks `JsonArray.streamAsJsonObjects()` → `NoSuchMethodError` at runtime when Brave's fallback runs. Forcing the newest upstream commit gives both the API they expect.

### `gradle.properties` (load-bearing flags)
```properties
android.enableJetifier=true
android.nonFinalResIds=false
android.nonTransitiveRClass=true
android.useAndroidX=true
kotlin.code.style=official
kotlin.jvm.target.validation.mode=IGNORE       # allows mixed JVM_17/JVM_21
org.gradle.daemon=true
org.gradle.jvmargs=-Xmx5120m -XX:+UseParallelGC
org.gradle.unsafe.configuration-cache=true     # config-cache ON by default
ksp.useKSP2=true
android.defaults.buildfeatures.resvalues=true
android.sdk.defaultTargetSdkToCompileSdkIfUnset=false
android.usesSdkInManifest.disallowed=false
android.dependency.useConstraints=true
android.r8.strictFullModeForKeepRules=false
android.r8.optimizedResourceShrinking=false
```
CI appends `isFullBuild=true|false` to this file (see §9). `isFullBuild` is **not** declared here by default — it is read defensively (`try { extra["isFullBuild"] == "true" } catch { false }`), so absence ⇒ FOSS.

### Gradle wrapper — `gradle/wrapper/gradle-wrapper.properties`
```
distributionUrl=https\://services.gradle.org/distributions/gradle-9.3.1-bin.zip
distributionSha256Sum=b266d5ff6b90eada6dc3b20cb090e3731302e553a27c5d3e4df1f0d76beaff06
```

---

## 4. Build Variants — FOSS vs Full

There is **one** product-flavor-like switch driven by a Gradle property, not an AGP flavor:

- `isFullBuild` read in `androidApp/build.gradle.kts` **and** `composeApp/build.gradle.kts` via `extra["isFullBuild"] == "true"`.
- **FOSS (default)**: `:androidApp` depends on `projects.crashlyticsEmpty` (no-op Sentry shim); `sentryDsn` BuildKonfig field = `""`; Sentry Gradle plugin's ProGuard mapping upload disabled.
- **Full**: `-PisFullBuild=true`; `:androidApp` depends on `projects.crashlytics` (real Sentry); reads `SENTRY_DSN` / `SENTRY_AUTH_TOKEN` from `local.properties`.

`:crashlytics` and `:crashlytics-empty` are **separate modules sharing the same namespace** `org.simpmusic.crashlytics` (so the consuming code's import path is identical). Only one is ever on the classpath. `:crashlytics` adds `libs.sentry.android`; `:crashlytics-empty` adds nothing crash-related.

---

## 5. `:androidApp` build (full breakdown)

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.sentry.gradle)
    alias(libs.plugins.compose.compiler)
}
```
- `namespace = "com.maxrave.simpmusic"`, `applicationId = "com.maxrave.simpmusic"`, `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`.
- `versionCode`/`versionName` from catalog.
- **ABI filters** (`ndk` + `splits.abi`): `armeabi-v7a`, `arm64-v8a`, `x86_64`. `splits.abi { isEnable=true; isUniversalApk=true; include(*abis) }` ⇒ produces per-ABI APKs **and** a universal APK.
- **localeFilters** (`androidResources`): 28 locales (en, vi, it, de, ru, tr, fi, pl, pt, fr, es, zh-rCN, id, in, ar, ja, zh-rTW, uk, iw, az, hi, th, nl, ko, ca, fa, bg).
- `bundle.language.enableSplit = false`.
- **signingConfigs.release**: `storeFile` from `KEYSTORE_FILE` local prop (default `../simpmusic.jks`); `storePassword`/`keyAlias`/`keyPassword` each from `local.properties` **or** env var fallback (`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
- **buildTypes**:
  - `release`: `signingConfig=release`, `isMinifyEnabled=true`, `isShrinkResources=true`, proguard = `proguard-android-optimize.txt` + `proguard-rules.pro`, ABI split as above.
  - `debug`: `isMinifyEnabled=false`, `applicationIdSuffix=".dev"`, `versionNameSuffix="-dev"`.
- **compileOptions**: `isCoreLibraryDesugaringEnabled=true`, Java 21 source/target. (block appears twice — harmless duplicate.)
- **buildFeatures**: `viewBinding=true`, `compose=true`, `buildConfig=true`.
- **packaging**: `jniLibs.useLegacyPackaging=true`; excludes a long META-INF list (`DEPENDENCIES`, `LICENSE*`, `NOTICE*`, `*.kotlin_module`, …) and `resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"`.
- **dependencies**: `coreLibraryDesugaring(libs.desugaring)`, `activity.compose`, `customactivityoncrash`, `easypermissions`, `legacy.support.v4`, `coroutines.android`, `coroutines.play.services`, Glance trio (`glance`, `glance-appwidget`, `glance-material3`), `play-services-wearable`, `media3-session`, `debugImplementation(ui.tooling)`, plus `projects.composeApp`, `projects.data`, and conditionally `projects.crashlytics`/`projects.crashlyticsEmpty`.

### Sentry block (`sentry { }`)
- `org="simpmusic"`, `projectName="android"`, `ignoredFlavors=["foss"]`, `ignoredBuildTypes=["debug"]`, `autoInstallation.enabled=false`, `telemetry=false`.
- **Full**: loads `SENTRY_AUTH_TOKEN` from `local.properties`, enables `includeProguardMapping` + `autoUploadProguardMapping`.
- **FOSS**: every upload/source-context flag = false.

### `CleanSentryMetaTask` (FOSS only)
When **not** full build, registers `cleanSentryMetaForRelease` finalizing `injectSentryDebugMetaPropertiesIntoAssetsRelease`. It deletes/empties stray `sentry-debug-meta.properties` from merged-assets dirs so the FOSS APK never embeds a Sentry meta file. **Do not forget** this — without it, the Sentry Gradle plugin leaks a meta file into the FOSS asset tree.

### AndroidManifest permissions (for reconstruction)
`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `READ_MEDIA_AUDIO`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `WRITE_EXTERNAL_STORAGE`. `<queries>` for `DISPLAY_AUDIO_EFFECT_CONTROL_PANEL`, the app's own package, and `androidx.media3.session.MediaSessionService`. `uses-feature` (all `required=false`): automotive, wifi, screen.portrait, screen.landscape.

---

## 6. `:composeApp` build (shared KMP library)

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)   // AGP KMP library (not com.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.aboutlibraries.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.build.config)                            // BuildKonfig
    alias(libs.plugins.osdetector)
    alias(libs.plugins.packagedeps)
    alias(libs.plugins.vlc.setup)                               // VLC native staging lives HERE
}
```

### Experimental Kotlin compiler flags (top-level `kotlin.compilerOptions`)
```
-Xwhen-guards
-Xcontext-parameters
-Xmulti-dollar-interpolation
-Xexpect-actual-classes
```
**These four flags are required to compile shared code.** `:data` and `:media3*`/`:media-jvm` re-declare the subset they need (`-Xmulti-dollar-interpolation`, `-Xwhen-guards`); `:ktorExt` and `:kotlinYtmusicScraper` declare `-Xexpect-actual-classes`.

### Targets & source sets
- `android { namespace="com.maxrave.simpmusic.composeapp"; compileSdk=37; minSdk=26; withJava(); androidResources.enable=true; jvmTarget=JVM_17 }`.
- `jvm()` (desktop). **iOS targets are commented out** in this module (the `iosArm64()/iosSimulatorArm64()` block is disabled), even though core modules keep iOS active.
- **commonMain**: Compose MP (`runtime`, `foundation`, `compose-material3`, `compose-ui`, `components-resources`), lifecycle viewmodel/runtime compose, adaptive + material-ripple + material-icons, `navigation-compose`, `kotlinx-serialization-json`, Coil (`coil-compose`, `coil-network-okhttp`, `kmpalette-*`), `ktor-client-cio`, `datastore-preferences`, Compottie (lottie), Paging (`androidx-paging-common`, `paging-compose`), AboutLibraries, Koin (`koin-core`, `koin-compose`, `koin-compose-viewmodel`), `markdown`, `haze`+`haze-material`, `cmptoast`, `file-picker`, `liquid-glass`+`liquid-glass-shape`. Project deps: `api(projects.common)`, `api(projects.domain)`, `implementation(projects.data)`.
- **androidMain**: Koin BOM + `koin-android` + `koin-androidx-compose`, `jetbrains-ui-tooling-preview`, `constraintlayout-compose`, `work-runtime-ktx`, `startup-runtime`, `api(projects.media3)`, `api(projects.media3Ui)`.
- **jvmMain**: `compose.desktop.currentOs`, `kotlinx-coroutinesSwing`, `sentry-jvm`, `native-tray`, `projects.mediaJvmUi`. *(Desktop `application{}`, ProGuard, Conveyor all live in `:desktopApp`, not here.)*
- Shared `dependencies {}` block adds Compose BOM + Koin BOM platforms + `commons-io`.

### BuildKonfig keys (`buildkonfig { }`)
```
packageName = "com.maxrave.simpmusic"
exposeObjectWithName = "BuildKonfig"
defaultConfigs:
  STRING versionName  = <catalog version-name>
  INT    versionCode  = <catalog version-code>
  STRING sentryDsn    = "" (FOSS)  |  local.properties SENTRY_DSN (Full)
```
**`BuildKonfig` is the cross-platform replacement for Android's `BuildConfig`** — shared code reads `BuildKonfig.versionName/versionCode/sentryDsn`.

### AboutLibraries (`aboutLibraries { }`)
- `collect.configPath = ../config`.
- `export.outputFile = src/commonMain/composeResources/files/aboutlibraries.json`, pretty-printed, `excludeFields=["generated"]`.
- `duplicationMode=MERGE`, `duplicationRule=SIMPLE`.
- CI generates this via `./gradlew exportLibraryDefinitions` (alias task `exportLibraryDefinitions`) **before** building desktop/release.

### Gradle 9 task-dependency wiring (`afterEvaluate`)
BuildKonfig 0.21.x doesn't auto-wire its generated output to AGP's ArtProfile prepare tasks, so:
```kotlin
afterEvaluate {
  tasks.matching { it.name.startsWith("prepare") && it.name.endsWith("ArtProfile") }
    .configureEach { dependsOn("generateBuildKonfig") }
}
```
Without this, Gradle 9 strict validation fails the build.

---

## 7. VLC Native Bundling (in `:composeApp`)

This is the most intricate build logic. VLC `.so/.dylib/.dll` plugins must be staged into `vlc-natives/<arch>/` so VLCJ's `DefaultVlcDiscoverer` finds them at runtime and Conveyor bundles the right per-arch slice.

### Host-OS path (`vlc-setup` plugin)
`vlcSetup { }` config:
```kotlin
vlcVersion = libs.versions.vlc.get()        // 3.0.23
shouldCompressVlcFiles = false
shouldIncludeAllVlcFiles = true
pathToCopyVlcLinuxFilesTo   = vlc-natives/linux-x64/
pathToCopyVlcMacosFilesTo   = vlc-natives/macos-<hostArch>/   // macos-arm64 | macos-x64
pathToCopyVlcWindowsFilesTo = vlc-natives/windows-<hostArch>/
```
A `doLast` on the `vlcSetup` task **flattens** `vlc-natives/<arch>/vlc/*` → `vlc-natives/<arch>/*` to avoid Conveyor double-copying (~348 MB duplication).

**`vlc-setup` MUST stay in `:composeApp`, NOT `:desktopApp`.** It eagerly iterates *all* tasks at apply time, which force-realizes Conveyor's lazily-registered `writeConveyorConfig` before `kotlin.multiplatform` creates `jvmJar` → fails with *"Task with name 'jar' not found."* composeApp has no Conveyor, so no conflict. Run: `./gradlew :composeApp:vlcSetup --no-configuration-cache`.

### Cross-OS path (single Linux runner → all OSes)
The plugin only registers `vlcSetup` for the host OS, so the build script hand-rolls download+extract+filter+flatten for the other OSes as registered tasks (group `vlc-multi`):
- `vlcSetupLinuxCi` — downloads `ir.mahozad:vlc-plugins-linux:3.0.20-2` jar from Maven Central, extracts `**/*.so`/`**/*.so.*`, strips top dir, flattens.
- `vlcSetupMacArmCi` / `vlcSetupMacX64Ci` — download per-arch `vlc-3.0.23-{arm64,intel64}.dmg` from `get.videolan.org`, extract via `hdiutil` (macOS host) or `7z` (Linux/Windows CI — needs official 7-Zip 24+ for HFS+), copy `lib/libvlc*.dylib` + `plugins/**`, flatten `lib/`.
- `vlcSetupWindowsX64Ci` / `vlcSetupWindowsArmCi` — download `vlc-3.0.23-{win64,winarm64}.zip`, extract `**/*.dll`, strip top dir.
- **`vlcSetupAll`** depends on all five → used in CI.

Downloads use `curl -fsSL --retry 3` (Java's `URL.openStream()` silently saved HTML error bodies on the 302-redirect mirror dance). The **full** VLC plugin set is shipped (not the upstream "music-app" preset) because YT Music streaming needs HTTP/HTTPS access + MP4/WebM demuxers the preset omits.

---

## 8. `:desktopApp` build & Conveyor Packaging

```kotlin
plugins {
    // ORDER MATTERS: conveyor BEFORE kotlin.multiplatform.
    alias(libs.plugins.compose.multiplatform)   // provides a `jar` task at apply time
    alias(libs.plugins.conveyor)                // creates tasks at apply, needs `jar` to exist
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.multiplatform)    // would override jar→jvmJar if applied first
}
version = libs.versions.version.name.get().removeSuffix("-hf")
```
- `kotlin { jvmToolchain(21); jvm { jvmTarget=JVM_21 } }`. KMP `jvm()` (not plain `kotlin-jvm`) because Conveyor's `writeConveyorConfig` looks up `jvmRuntimeClasspath`.
- **jvmMain deps**: `project(":composeApp")`, `compose.desktop.currentOs`, `kotlinx-coroutinesSwing`, `sentry-jvm`, `native-tray`, `projects.mediaJvmUi`, `commons-io`.
- **`desktopRuntimeClasspath` sibling configuration** (`extendsFrom jvmRuntimeClasspath`): shifts Conveyor's resolution off the primary classpath to dodge a Gradle "Cannot mutate configuration after observation" error.
- **Conveyor per-arch deps**: `linuxAarch64/linuxAmd64/macAarch64/macAmd64/windowsAarch64/windowsAmd64` ← the `compose-{linux,macos,windows}-{x64,arm64}` catalog artifacts (cross-build from any host).

### `writeConveyorConfig` customisation
`tasks.named<WriteConveyorConfigTask>("writeConveyorConfig")`:
- `dependsOn("proguardReleaseJars")`.
- `doLast` appends to the generated config: `app.fsname=simpmusic`, `app.display-name=SimpMusic`, `app.rdns-name=com.maxrave.simpmusic`, and **overrides `app.inputs`** with `build/compose/tmp/main-release/proguard` (the ProGuard-shrunk jar dir) — replaces 221 raw jars with shrunk ones, saving ~750 MB raw / ~100 MB compressed.

### `compose.desktop { application { } }`
- `mainClass = "com.maxrave.simpmusic.MainKt"`, `jvmArgs += "--add-opens=java.base/java.nio=ALL-UNNAMED"`.
- `nativeDistributions`: `appResourcesRootDir = vlc-natives/`; targets = Dmg+Msi on macOS host, Dmg+Msi+AppImage elsewhere; `modules("jdk.unsupported")`; `packageName="SimpMusic"`.
  - **macOS**: `includeAllModules`, `packageVersion=` UTC `yyyy.MM.dd`, `.icns` icon, extra plist (`LSApplicationCategoryType=public.app-category.music`, `UIBackgroundModes=[audio,fetch,processing]`, `CFBundleURLSchemes=[simpmusic]`).
  - **windows/linux**: `includeAllModules`, `packageVersion = version-name.removeSuffix("-hf")`, `.ico`/`.png` icons.
- `buildTypes.release.proguard { optimize=true; obfuscate=true; configurationFiles.from(composeApp/proguard-desktop-rules.pro) }`.

### `afterEvaluate { tasks.withType<JavaExec> { ... } }`
For `./gradlew :desktopApp:run`: adds `--add-opens` for `java.desktop/sun.awt`, `java.awt.peer`, `java.base/java.nio` (+ mac-specific `sun.lwawt[.macosx]`); sets `systemProperty("vlc.bundled.path", vlc-natives/<os>)`.

### Conveyor CLI wrapper tasks (`group=distribution`)
- `conveyorMakeLinuxApp` → `conveyor -Kapp.machines=linux.amd64.glibc make linux-app` (dependsOn `:composeApp:vlcSetup`).
- `packageConveyorAppImage` → downloads `appimagetool-x86_64.AppImage`, stages `./output` into `SimpMusic.AppDir`, writes `simpmusic.desktop` + `AppRun` (installs icon/desktop entry into XDG dirs, registers `x-scheme-handler/simpmusic`), runs `appimagetool`. **`notCompatibleWithConfigurationCache`**.
- `buildLinuxAppImage` = `conveyorMakeLinuxApp` then finalizedBy `packageConveyorAppImage`.
- `conveyorMakeMacZipAmd64/Aarch64` → `conveyor make unnotarized-mac-zip` per `-Kapp.machines=mac.{amd64,aarch64}`; wrapped by `buildMacZipAmd64`/`buildMacZipAarch64`.
- `conveyorMakeWindowsMsix` → `conveyor make windows-msix` for `windows.amd64`; wrapped by `buildWindowsMsix`.
- All `AbstractJPackageTask` and the vlc tasks (`vlcExtract`, `vlcFilterPlugins`, `vlcSetup`, `clean`) are marked `notCompatibleWithConfigurationCache`.

### `conveyor.conf` (Conveyor 2.0 HOCON)
- `include required("desktopApp/generated.conveyor.conf")` — **must run `:desktopApp:writeConveyorConfig` first**; the old shell-include form was removed because Sentry `println` corrupts Gradle stdout that Conveyor parses as HOCON.
- `app`: `vendor="maxrave-dev"`, `license="GPL-3.0-or-later"`, `vcs-url="https://github.com/maxrave-dev/SimpMusic"` (qualifies for free OSS Conveyor tier), `icons="composeApp/icon/circle_app_icon.png"`, `updates=none`.
- `machines = ["windows.amd64", "mac.amd64", "mac.aarch64", "linux.amd64.glibc"]`. **Dropped:** `linux.aarch64` (no upstream VLC ARM Linux binary) and `windows.aarch64` (`androidx.sqlite-bundled` 2.6.2 has no win-arm64 native → Room init fails).
- Per-arch VLC inputs map `vlc-natives/<arch>` → `vlc`.
- `linux.amd64.targets = []` (we wrap AppImage ourselves).
- `compression-level = low`, `jvm.modules = "ALL-MODULE-PATH"`, `--add-opens` JVM options (base nio + mac awt/lwawt).
- `conveyor.compatibility-level = 21`, `conveyor.disk-cache.minimum-free-disk-space = 1 GB`.
- Deliberately does **not** include hydraulic's `extract-native-libraries.conf` (would duplicate the 348 MB VLC plugin set).

---

## 9. Per-Module Build Wiring Summary (KSP / Room / iOS / serialization)

| Module | Plugins beyond KMP+lint | iOS targets | Notable |
|---|---|---|---|
| `:common` (`com.maxrave.common`) | — | arm64, simArm64 | `kermit`, `kotlinx-datetime`(api), `uri`(api); `CompileArtProfileTask` disabled |
| `:domain` (`com.maxrave.domain`) | ksp, parcelize, serialization | arm64, simArm64 | `room-runtime`, `androidx-paging-common`(api), `projects.common` |
| `:data` (`com.maxrave.data`) | serialization, **room**, **ksp** | arm64, simArm64 (`isStatic`, `linkerOpts -lsqlite3`) | `room { schemaDirectory("$projectDir/schemas") }`; depends on **all** services + `media3`(android) + `media-jvm`(jvm); `nowplaying`+`jna`(jvm). **KSP Room compiler added per-target**: `kspAndroid`, `kspIosSimulatorArm64`, `kspIosArm64`, `kspJvm` ← `libs.room.compiler` |
| `:ktorExt` (`com.maxrave.ktorext`) | — (`-Xexpect-actual-classes`) | arm64, simArm64 | ktor core/cio (api); android+jvm add `okhttp`+`brotli`; ios adds `ktor-client-darwin` |
| `:kotlinYtmusicScraper` | serialization (`-Xexpect-actual-classes`) | arm64, simArm64 | ksoup, ktor json/xml/protobuf; android+jvm add `pipepipe-extractor`, `brave-extractor`, `okhttp`, (android also `ffmpeg-kit-audio`, `gson`). **`configurations.all { exclude protobuf-java }`** (Brave's protobuf-javalite must win or DEX dup-class) |
| `:spotify` (`com.maxrave.spotify`) | serialization | arm64, simArm64 | `kotlin-onetimepassword` on android+jvm (TOTP) |
| `:aiService` (`org.simpmusic.aiservice`) | serialization | arm64, simArm64 | `gemini-kotlin`, `projects.domain` |
| `:lyricsService` (`org.simpmusic.lyrics`) | serialization | arm64, simArm64 | ktor json + datetime |
| `:kizzy` (`com.my.kizzy`) | serialization | arm64, simArm64 | Discord RPC; ktor protobuf |
| `:media3` (`com.maxrave.media3`) | `com.android.library` only | none | full Media3 stack + Koin + Coil; `coroutines-guava` |
| `:media3-ui` (`com.maxrave.media3.ui`) | android.library + compose.compiler | none | `compose-material3-lib` (androidx expressive), media3-compose |
| `:media-jvm` | `java-library` + kotlin.jvm + serialization | n/a (JVM) | `vlcj`, `koin-jvm`, `jvmTarget=JVM_17` |
| `:media-jvm-ui` | `java-library` + kotlin.jvm + compose.compiler | n/a (JVM) | compose-ui/m3, vlcj, koin-compose |
| `:crashlytics` (`org.simpmusic.crashlytics`) | android.library | none | `sentry-android`, `JVM_17` |
| `:crashlytics-empty` (`org.simpmusic.crashlytics`) | android.library | none | no Sentry, `JVM_17` |
| `:wearApp` (`com.maxrave.simpmusic.wear`) | android.application + compose.compiler | none | minSdk 30; wear-compose; `play-services-wearable` |

**Universal pattern:** every KMP module ends with `tasks.withType<CompileArtProfileTask> { enabled = false }` (disables AGP baseline ArtProfile compilation that breaks under this KMP setup).

### Room schema export
- `:data` is the only Room module: `room { schemaDirectory("$projectDir/schemas") }`.
- Schemas committed under `core/data/schemas/com.maxrave.data.db.MusicDatabase/` (+ `AutoMigration11to12Spec`).
- Room KMP driver = `androidx.sqlite:sqlite-bundled` 2.6.2 (the bundled native SQLite). **Gotcha:** no Windows-ARM64 native exists → desktop dropped for win-arm64.
- KSP Room compiler must be registered **per target** in `:data` (`kspAndroid/kspJvm/kspIosArm64/kspIosSimulatorArm64`) — a single `ksp(...)` is insufficient for KMP.

---

## 10. CI/CD — GitHub Actions (`.github/workflows/`)

There is **no fastlane** (`fastlane/` directory does not exist despite path-ignore references). Three workflows:

### `android.yml` — "Build release APK (FOSS)"
Trigger: `workflow_dispatch`, push/PR to `dev`. JDK 21 (microsoft), `submodules: recursive`. Appends `isFullBuild=true` to gradle.properties, writes `SENTRY_DSN`/`SENTRY_AUTH_TOKEN` to `local.properties`, runs `exportLibraryDefinitions`, then `./gradlew androidApp:assembleRelease`, signs via `kevin-david/zipalign-sign-android-release@v2` using build-tools auto-detected version, uploads `*-signed.apk`. (Despite the name, this dev workflow builds with `isFullBuild=true`.)

### `desktop-package.yml` — desktop cross-OS (dev branch)
Two jobs on push to `dev`:
1. **build-desktop-packages** (ubuntu-22.04): installs `libfuse2` + official 7-Zip 26.01 (HFS+), sets `isFullBuild=true`, writes Sentry (`SENTRY_DSN_JVM`), `exportLibraryDefinitions`, caches `vlc-natives` keyed on `hashFiles('gradle/libs.versions.toml')`, `vlcSetupAll`, `writeConveyorConfig`, then **Conveyor (linux-app)** → wrap AppImage → **Conveyor `make site` for `[mac.amd64,mac.aarch64,windows.amd64]`** → stage+upload AppImage / mac zips / Windows offline installer (`install.bat` + `simpmusic.crt` + `*.x64.msix` zipped).
2. **wrap-mac-dmg** (macos-14, needs job 1): `brew install create-dmg imagemagick`, Lanczos-resize the DMG bg, run `scripts/wrap-mac-dmg.sh` per arch → `.dmg`. *(Mac `.zip` gets a harsher Gatekeeper quarantine than a `.dmg` on Sequoia — hence the wrap.)*

### `android-release.yml` — release pipeline (main branch)
Trigger: `workflow_dispatch` + push to `main`. `permissions: contents: write`. Jobs:
- **build-full-release** — `isFullBuild=true`, decode `BASE_64_SIGNING_KEY` → `simpmusic.jks`, run `./build_and_sign_apk.sh --release --full`, upload.
- **build-foss-release** — `isFullBuild=false`, `./build_and_sign_apk.sh --release --foss`, upload.
- **build-desktop-packages** — same as desktop-package.yml job 1.
- **build-wear-release** — `./gradlew :wearApp:assembleRelease`, upload.
- **create-release** (`needs: [build-foss-release, build-wear-release]`) — reads `version-name` from the catalog via `grep | cut`, downloads FOSS + Wear APK artifacts, publishes a GitHub Release `v<version>` via `softprops/action-gh-release@v2`, `make_latest: true`. *(Per the recent commits, release depends only on foss+wear — the full Sentry build isn't gated on for the release since it needs Sentry creds.)*
- **wrap-mac-dmg** (`needs: build-desktop-packages`) — same DMG wrap as above.

CI secrets used: `BASE_64_SIGNING_KEY` (base64 keystore), `KEY_STORE_PASSWORD`, `ALIAS`, `KEY_PASSWORD`, `SIGNING_KEY` (alt path in android.yml), `SENTRY_DSN`, `SENTRY_DSN_JVM`, `SENTRY_AUTH_TOKEN`, `CONVEYOR_SIGNING_KEY`.

### `build_and_sign_apk.sh`
Flags: `--release|--debug` (type), `--full|--foss` (variant, default full). Requires env `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (exits otherwise). Steps: clean (`--no-configuration-cache`) → `androidApp:assemble<Type>` → find every APK under `androidApp/build/outputs/apk/<type>` → for each: `zipalign -v 4` → `apksigner sign --alignment-preserved` → `apksigner verify --verbose` → rename to `SimpMusic-<variant>-<name>.apk` → cleanup `.idsig`/aligned/unsigned. Uses the highest installed build-tools (`$ANDROID_HOME/build-tools/<latest>`).

---

## 11. Command Reference (verbatim)

```bash
# Android
./gradlew :androidApp:assembleDebug                                   # FOSS debug
./gradlew :androidApp:assembleRelease                                 # FOSS release
./gradlew :androidApp:assembleRelease -PisFullBuild=true              # Full (Sentry; needs SENTRY_* in local.properties)
KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=... ./build_and_sign_apk.sh --release --foss
KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=... ./build_and_sign_apk.sh --release --full

# Wear
./gradlew :wearApp:assembleRelease

# Desktop
./gradlew :desktopApp:run --no-configuration-cache
./gradlew :desktopApp:package --no-configuration-cache                # jpackage (legacy path)
./gradlew :composeApp:vlcSetup --no-configuration-cache               # host-OS VLC natives
./gradlew :composeApp:vlcSetupAll --no-configuration-cache            # all-OS VLC natives (CI)
./gradlew :desktopApp:writeConveyorConfig --no-configuration-cache    # MUST run before conveyor
./gradlew :desktopApp:buildLinuxAppImage --no-configuration-cache     # AppImage (needs `conveyor` CLI)
./gradlew :desktopApp:buildMacZipAmd64 --no-configuration-cache
./gradlew :desktopApp:buildMacZipAarch64 --no-configuration-cache
./gradlew :desktopApp:buildWindowsMsix --no-configuration-cache

# AboutLibraries
./gradlew exportLibraryDefinitions

# Tests
./gradlew test
./gradlew :domain:test
./gradlew :data:test
./gradlew :androidApp:connectedAndroidTest

# Reports / clean
./gradlew assembleRelease -PenableComposeCompilerReports=true         # → build/compose_metrics/
./gradlew Clean                                                       # capital C
```

---

## 12. Gotchas & "Do Not Forget"

1. **`isFullBuild` defaults to FOSS** via try/catch; CI appends it to `gradle.properties`. Reading from `extra[...]` (project property) not env.
2. **Two `crashlytics` modules, one namespace** (`org.simpmusic.crashlytics`) — pick exactly one in `:androidApp` based on `isFullBuild`.
3. **nanojson force** in root build is mandatory or Brave's extractor throws `NoSuchMethodError` at runtime.
4. **protobuf-java exclude** in `:kotlinYtmusicScraper` is mandatory or DEX duplicate-class failure (PipePipe full vs Brave javalite).
5. **`vlc-setup` plugin must live in `:composeApp`**, never `:desktopApp` (Conveyor `jar` race).
6. **Plugin order in `:desktopApp`**: `compose.multiplatform` → `conveyor` → `compose.compiler` → `kotlin.multiplatform`. Reordering breaks Conveyor's apply-time task creation.
7. **`writeConveyorConfig` before any `conveyor` invocation**; never let Conveyor parse live Gradle stdout (Sentry `println` corrupts HOCON).
8. **Configuration cache is ON globally** but Conveyor tasks, jpackage tasks, `vlcSetup`/`vlcExtract`/`vlcFilterPlugins`, and `packageConveyorAppImage` are explicitly opted out — always pass `--no-configuration-cache` for desktop packaging.
9. **`kotlin.jvm.target.validation.mode=IGNORE`** is required because modules mix `JVM_17` and `JVM_21`.
10. **`tasks.withType<CompileArtProfileTask> { enabled = false }`** in every KMP module — needed for this AGP-KMP-library + KSP combination.
11. **Room KSP must be registered per KMP target** in `:data`; **schemas** are committed under `core/data/schemas/`.
12. **win-arm64 + linux-arm64 desktop are intentionally unsupported** (no VLC / no bundled-SQLite native). Don't re-add to `machines` without the upstream natives.
13. **`-hf` suffix** is stripped from version for Windows/Linux package versions (hotfix marker convention).
14. **Submodule checkout**: all CI jobs use `submodules: recursive` because `core/` is a git submodule; `settings.gradle.kts` resolves both sibling (`../core`) and nested (`./core`) layouts.
15. **The four `-X` Kotlin flags** in `:composeApp` are load-bearing for shared code compilation; subset re-declared in `:data`, `:media3*`, `:media-jvm`, `:ktorExt`, `:kotlinYtmusicScraper`.

---

## 13. Reconstruction Checklist (ordered)

1. **Scaffold Gradle**: wrapper `9.3.1` (pin sha256), `settings.gradle.kts` with the six repos, foojay resolver, submodule-aware `coreDir/serviceDir/mediaDir`, all `include(...)` + `projectDir` re-points, `TYPESAFE_PROJECT_ACCESSORS`.
2. **Write `gradle/libs.versions.toml`** with exact `[versions]` (Kotlin 2.3.21, AGP 9.1.1, KSP 2.3.6, Compose MP 1.11.0, version-name 1.4.5 / code 57, …), all `[libraries]`, all `[plugins]`.
3. **`gradle.properties`** with the AndroidX/jetifier/config-cache/KSP2/JVM-args flags (esp. `kotlin.jvm.target.validation.mode=IGNORE`, `org.gradle.unsafe.configuration-cache=true`).
4. **Root `build.gradle.kts`**: all plugins `apply false`, `Clean` task, `subprojects` compose-reports + nanojson force.
5. **`:common`** then **`:domain`** (ksp+parcelize+serialization, Room runtime) then services (`:ktorExt`, `:kotlinYtmusicScraper` with protobuf exclude, `:spotify`, `:aiService`, `:lyricsService`, `:kizzy`), each KMP with iOS arm64/simArm64 + jvm + the `CompileArtProfileTask` disable.
6. **`:data`**: room `schemaDirectory`, per-target KSP Room compiler, all-service deps, android `media3`, jvm `media-jvm`+`nowplaying`+`jna`, iOS static framework `-lsqlite3`.
7. **Media modules**: `:media3`/`:media3-ui` (android.library, Media3 stack), `:media-jvm`/`:media-jvm-ui` (java-library + kotlin.jvm, vlcj).
8. **`:crashlytics` + `:crashlytics-empty`** (same namespace, JVM_17).
9. **`:composeApp`**: KMP+CMP+AGP-KMP-lib+compose.compiler+aboutlibraries+serialization+buildkonfig+osdetector+packagedeps+vlc.setup; four `-X` flags; android/common/jvm source sets; BuildKonfig (versionName/versionCode/sentryDsn); aboutLibraries export; ArtProfile `dependsOn generateBuildKonfig`; full VLC bundling (host `vlcSetup` + `vlcSetupAll` cross-OS tasks).
10. **`:androidApp`**: application+sentry+compose.compiler; signingConfig, ABI splits+universal, 28 localeFilters, packaging excludes, FOSS/Full crashlytics branch, Sentry block, `CleanSentryMetaTask`; AndroidManifest permissions.
11. **`:wearApp`**: application+compose.compiler, minSdk 30, wear-compose + wearable deps.
12. **`:desktopApp`**: plugin order (compose→conveyor→compose.compiler→kotlin.mp); `version.removeSuffix("-hf")`; `desktopRuntimeClasspath`; Conveyor per-arch compose deps; `writeConveyorConfig` doLast; `compose.desktop.application` (mainClass `com.maxrave.simpmusic.MainKt`, plist/icons, release proguard); JavaExec `--add-opens` + `vlc.bundled.path`; AppImage/mac-zip/windows-msix wrapper tasks; config-cache opt-outs.
13. **`conveyor.conf`** (include generated, app/machines/per-arch VLC inputs, targets overrides, jvm options, compatibility-level 21).
14. **`build_and_sign_apk.sh`** (variant/type flags, zipalign+apksigner, env requirements).
15. **CI**: `.github/workflows/android.yml`, `desktop-package.yml`, `android-release.yml`; wire secrets; `scripts/windows/install.bat` + `scripts/wrap-mac-dmg.sh`.
16. **Commit Room schemas** under `core/data/schemas/`, AboutLibraries config under `config/`, and the app icons under `composeApp/icon/`.

---

**Cross-references:** `01-architecture-and-modules` (dependency rule, module map), `02-data-and-room` (schema/migration detail consumed by `:data` Room wiring), `05-desktop-and-media-jvm` (VLCJ runtime that `vlc-natives/` feeds), `06-android-app-and-services` (Media3/Glance/Sentry runtime consumers).
