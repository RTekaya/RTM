@file:Suppress("DEPRECATION_ERROR")

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.build.config)
    // aboutlibraries-multiplatform (Milestone 7), osdetector/packagedeps/vlc-setup (Milestone 10)
}

val isFullBuild = try {
    extra["isFullBuild"] == "true"
} catch (e: Exception) {
    false
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.zenithai.rtmusic.composeapp"
        compileSdk = 37
        minSdk = 26
        withJava()
        androidResources {
            enable = true
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm()

    // iOS targets intentionally commented out — iOS is wired at the core/service
    // library level (common/domain/data/services produce *Kit frameworks) but the
    // app itself doesn't ship iOS yet. See reconstruction/00-overview.md §2.5.
    // iosArm64()
    // iosSimulatorArm64()

    compilerOptions {
        freeCompilerArgs.add("-Xwhen-guards")
        freeCompilerArgs.add("-Xcontext-parameters")
        freeCompilerArgs.add("-Xmulti-dollar-interpolation")
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain {
            dependencies {
                api(projects.common)
                api(projects.domain)
                implementation(projects.data)

                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(compose.ui)
                implementation(compose.components.resources)

                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)

                implementation(libs.lifecycle.viewmodel)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.lifecycle.runtime.compose)

                implementation(libs.navigation.compose)
                implementation(libs.kotlinx.serialization.json)

                implementation(libs.coil.compose)
                implementation(libs.coil.network.okhttp)
                // Lottie/Compottie, Haze, kmpalette, liquid-glass, cmptoast, markdown,
                // aboutlibraries — visual-polish libs deferred to Milestone 9 (full screens)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
        androidMain {
            dependencies {
                api(projects.media3)
                api(projects.media3Ui)
                implementation(libs.firebase.analytics)
                implementation(libs.firebase.crashlytics)
                implementation(libs.androidx.webkit)
            }
        }
        jvmMain {
            dependencies {
                implementation(projects.mediaJvmUi)
                implementation(compose.desktop.common)
                implementation(libs.koin.core)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

// Firebase BOM must be added via the project-level dependencies block — platform() is not
// available inside KMP androidMain { dependencies {} } DSL.
dependencies {
    add("androidMainImplementation", platform(libs.firebase.bom))
}

buildkonfig {
    packageName = "com.zenithai.rtmusic"
    exposeObjectWithName = "BuildKonfig"

    defaultConfigs {
        buildConfigField(com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING, "versionName", libs.versions.version.name.get())
        buildConfigField(com.codingfeline.buildkonfig.compiler.FieldSpec.Type.INT, "versionCode", libs.versions.version.code.get())
        buildConfigField(
            com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING,
            "sentryDsn",
            if (isFullBuild) (project.findProperty("SENTRY_DSN") as String? ?: "") else "",
        )
    }
}
