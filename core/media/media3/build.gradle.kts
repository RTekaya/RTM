plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.maxrave.media3"
    compileSdk = 37
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        freeCompilerArgs.add("-Xmulti-dollar-interpolation")
        freeCompilerArgs.add("-Xwhen-guards")
    }
}

dependencies {
    implementation(projects.common)
    implementation(projects.domain)
    // Koin, Coil, full Media3 stack (exoplayer/ui/session/dash/hls/rtsp/...) — Milestone 6
}
