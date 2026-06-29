plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    // sentry.gradle + FOSS/Full crashlytics module choice — Milestone 13
}

android {
    namespace = "com.maxrave.simpmusic"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.maxrave.simpmusic"
        minSdk = 26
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
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
    }
    // isCoreLibraryDesugaringEnabled + coreLibraryDesugaring(libs.desugaring),
    // ABI splits, signing — Milestone 6/13
}

dependencies {
    implementation(projects.composeApp)
    implementation(projects.data)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    // ABI splits, signing, locale filters, Glance/Wear/Media3-session deps,
    // FOSS/Full crashlytics branch, desugaring — Milestones 6, 11, 13
}
