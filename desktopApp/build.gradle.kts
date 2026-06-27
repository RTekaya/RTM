import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Plugin order is load-bearing once Conveyor is added at Milestone 10:
// compose.multiplatform -> conveyor -> compose.compiler -> kotlin.multiplatform
// (Conveyor must apply after a `jar` task exists; kotlin.multiplatform would
// override jar->jvmJar if applied first). Conveyor itself is deferred to M10.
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
                // compose.desktop.currentOs, kotlinx-coroutinesSwing, sentry.jvm,
                // native-tray, projects.mediaJvmUi, commons-io — Milestone 10
            }
        }
    }
}

// compose.desktop.application{} (mainClass, jpackage, Conveyor packaging) — Milestone 10
