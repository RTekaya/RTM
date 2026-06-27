plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.maxrave.simpmusic.wear"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.maxrave.simpmusic"
        minSdk = 30
        targetSdk = 36
        versionCode = libs.versions.version.code.get().toInt()
        versionName = libs.versions.version.name.get()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // wear-compose material/foundation/navigation, play-services-wearable,
    // coroutines-play-services, coil — Milestone 12. No core/KMP module deps —
    // wearApp is fully standalone, talks to the phone over the DataLayer.
}
