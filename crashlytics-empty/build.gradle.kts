plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.simpmusic.crashlytics"
    compileSdk = 37
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":common"))
    implementation(project(":domain"))
    // core.ktx, appcompat, material — Milestone 13
}
