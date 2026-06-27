import com.android.build.gradle.internal.tasks.CompileArtProfileTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.maxrave.ktorext"
        compileSdk = 37
        minSdk = 26
    }

    val xcfName = "ktorExtKit"
    iosArm64 { binaries.framework { baseName = xcfName } }
    iosSimulatorArm64 { binaries.framework { baseName = xcfName } }
    jvm()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain {
            dependencies {
                // ktor.client.core (api), ktor.client.cio (api), ktor.client.encoding — Milestone 3
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
        androidMain { dependencies { } }
        jvmMain { dependencies { } }
        iosMain { dependencies { } }
    }
}

tasks.withType<CompileArtProfileTask> { enabled = false }
