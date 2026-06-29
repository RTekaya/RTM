import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Plugin order is load-bearing once Conveyor is added at Milestone 13:
// compose.multiplatform -> conveyor -> compose.compiler -> kotlin.multiplatform
// (Conveyor must apply after a `jar` task exists; kotlin.multiplatform would
// override jar->jvmJar if applied first). Conveyor/jpackage cross-platform installers
// (msix/dmg/AppImage) are Milestone 13 scope per the roadmap; this milestone only needs
// `:desktopApp:run` to work.
plugins {
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvmToolchain(21)

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    sourceSets {
        jvmMain {
            dependencies {
                implementation(projects.composeApp)
                implementation(projects.mediaJvmUi)
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.maxrave.simpmusic.MainKt"
    }
}
