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
        namespace = "com.maxrave.kotlinytmusicscraper"
        compileSdk = 37
        minSdk = 26
    }

    val xcfName = "kotlinYtmusicScraperKit"
    iosArm64 { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.domain)
                implementation(projects.common)
                implementation(projects.ktorExt)
                // okio, ktor json/xml/protobuf, ksoup, kotlin.reflect — Milestone 4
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

// Brave's protobuf-javalite must win over PipePipe's full protobuf-java, or the
// two collide in the same namespace and DEX fails with a duplicate-class error.
configurations.all {
    exclude(group = "com.google.protobuf", module = "protobuf-java")
}

tasks.withType<CompileArtProfileTask> { enabled = false }
