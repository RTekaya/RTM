pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io")
        maven("https://oss.sonatype.org/content/repositories/snapshots/")
        maven("https://jogamp.org/deployment/maven")
        // Required for the Brave NewPipe extractor fork used by :kotlinYtmusicScraper
        maven("https://raw.githubusercontent.com/bravepipeproject/maven-repo/master/repository")
    }
}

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

// core/ holds common/domain/data + service/* + media/* as plain local directories
// (the original project splits these into a separate `core` repo consumed as a
// git submodule; this reconstruction authors them in-repo instead — see
// reconstruction/03-architecture.md §3 for the upstream layout this mirrors).
val coreDir = File(rootDir, "core")
val serviceDir = File(coreDir, "service")
val mediaDir = File(coreDir, "media")

project(":common").projectDir = File(coreDir, "common")
project(":data").projectDir = File(coreDir, "data")
project(":domain").projectDir = File(coreDir, "domain")

project(":ktorExt").projectDir = File(serviceDir, "ktorExt")
project(":aiService").projectDir = File(serviceDir, "aiService")
project(":lyricsService").projectDir = File(serviceDir, "lyricsService")
project(":kotlinYtmusicScraper").projectDir = File(serviceDir, "kotlinYtmusicScraper")
project(":spotify").projectDir = File(serviceDir, "spotify")
project(":kizzy").projectDir = File(serviceDir, "kizzy")

project(":media-jvm").projectDir = File(mediaDir, "media-jvm")
project(":media-jvm-ui").projectDir = File(mediaDir, "media-jvm-ui")
project(":media3").projectDir = File(mediaDir, "media3")
project(":media3-ui").projectDir = File(mediaDir, "media3-ui")

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
