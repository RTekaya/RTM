import com.android.build.gradle.internal.tasks.CompileArtProfileTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.room)
    alias(libs.plugins.ksp)
}

kotlin {
    jvmToolchain(21)

    compilerOptions {
        freeCompilerArgs.add("-Xmulti-dollar-interpolation")
        freeCompilerArgs.add("-Xwhen-guards")
    }

    android {
        namespace = "com.maxrave.data"
        compileSdk = 37
        minSdk = 26
        lint {
            disable += "RestrictedApi"
        }
    }

    val xcfName = "dataKit"
    iosArm64 {
        binaries.framework {
            baseName = xcfName
            isStatic = true
            linkerOpts.add("-lsqlite3")
        }
    }
    iosSimulatorArm64 {
        binaries.framework {
            baseName = xcfName
            isStatic = true
            linkerOpts.add("-lsqlite3")
        }
    }
    jvm()

    dependencies {
        implementation(platform(libs.koin.bom))
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation(libs.kotlin.stdlib)
                implementation(projects.common)
                implementation(projects.domain)
                implementation(projects.kotlinYtmusicScraper)
                implementation(projects.aiService)
                implementation(projects.lyricsService)
                implementation(projects.spotify)
                implementation(projects.kizzy)

                implementation(libs.kotlinx.serialization.json)
                implementation(libs.datastore.preferences)
                implementation(libs.room.runtime)
                implementation(libs.androidx.sqlite.bundled)
                implementation(libs.androidx.room.migration)
                implementation(libs.koin.core)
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
                implementation(libs.room.ktx)
                implementation(projects.media3)
            }
        }
        iosMain { dependencies { } }
        jvmMain {
            dependencies {
                implementation(projects.mediaJvm)
                implementation(libs.nowplaying)
                implementation(libs.jna)
                implementation(libs.jna.platform)
            }
        }
        jvmTest {
            dependencies {
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// Room's own generated DAO _Impl code calls Room's internal @RestrictedApi runtime classes
// (e.g. EntityInsertAdapter) - a known false positive against generated code, not our code.
lint {
    disable += "RestrictedApi"
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
}

tasks.withType<CompileArtProfileTask> { enabled = false }
