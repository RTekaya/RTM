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

    val xcfName = "kotlinytmusicscraperKit"
    iosArm64 { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    dependencies {
        implementation(platform(libs.koin.bom))
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation(libs.kotlin.stdlib)
                implementation(projects.domain)
                implementation(projects.common)
                implementation(projects.ktorExt)
                implementation(libs.okio)
                implementation(libs.kotlinx.datetime)
                implementation(libs.ktor.client.encoding)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlin.reflect)
                implementation(libs.ktor.client.logging)
                implementation(libs.ktor.serialization.kotlinx.xml)
                implementation(libs.ktor.serialization.kotlinx.protobuf)
                implementation(libs.ksoup.html)
                implementation(libs.ksoup.entities)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
        androidMain {
            dependencies {
                implementation(libs.koin.android)
                implementation(libs.ffmpeg.kit.audio)
                implementation(libs.gson)
                implementation(libs.pipepipe.extractor)
                implementation(libs.brave.extractor)
                implementation(libs.okhttp3.okhttp)
            }
        }
        iosMain { dependencies { } }
        jvmMain {
            dependencies {
                implementation(libs.pipepipe.extractor)
                implementation(libs.brave.extractor)
                implementation(libs.okhttp3.okhttp)
                // org.json ships with the Android SDK but not the JVM; PipePipeExtractor
                // references it directly, so without this it throws NoClassDefFoundError on
                // desktop and silently falls back to Brave on every call.
                implementation(libs.org.json)
            }
        }
        jvmTest {
            dependencies {
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

// PipePipe brings com.google.protobuf:protobuf-java (full) while Brave brings
// com.google.protobuf:protobuf-javalite. Both occupy the com.google.protobuf.* namespace and
// trigger DEX duplicate-class failures. Drop the full variant globally so Brave's javalite wins.
configurations.all {
    exclude(group = "com.google.protobuf", module = "protobuf-java")
}

tasks.withType<CompileArtProfileTask> { enabled = false }
