import com.android.build.gradle.internal.tasks.CompileArtProfileTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "org.simpmusic.lyrics"
        compileSdk = 37
        minSdk = 26
    }

    val xcfName = "lyricsServiceKit"
    iosArm64 { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm()

    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.domain)
                implementation(projects.common)
                implementation(projects.ktorExt)
                // kotlinx-datetime, ktor.*, kotlinx-serialization-json, kotlin.reflect — Milestone 8
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
        androidMain { dependencies { } }
        jvmMain { dependencies { } }
    }
}

tasks.withType<CompileArtProfileTask> { enabled = false }
