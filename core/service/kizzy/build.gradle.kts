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
        namespace = "com.my.kizzy"
        compileSdk = 37
        minSdk = 26
    }

    val xcfName = "kizzyKit"
    iosArm64 { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm()

    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.common)
                implementation(projects.domain)
                implementation(projects.ktorExt)
                // ktor encoding/json/content-negotiation/protobuf/logging, kotlin.reflect, okio — Milestone 8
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
