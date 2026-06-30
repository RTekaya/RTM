import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics.gradle)
}

val isFullBuild =
    try {
        extra["isFullBuild"] == "true"
    } catch (e: Exception) {
        false
    }

android {
    namespace = "com.zenithai.rtmusic"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.zenithai.rtmusic"
        minSdk = 26
        targetSdk = 36
        versionCode = libs.versions.version.code.get().toInt()
        versionName = libs.versions.version.name.get()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    val localProperties = Properties()
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localProperties.load(localPropertiesFile.inputStream())
    }
    fun signingProp(
        key: String,
        envVar: String,
    ): String? = localProperties.getProperty(key) ?: System.getenv(envVar)

    signingConfigs {
        create("release") {
            val keystoreFile = localProperties.getProperty("KEYSTORE_FILE") ?: "rtmusic.jks"
            storeFile = rootProject.file(keystoreFile)
            storePassword = signingProp("KEYSTORE_PASSWORD", "KEYSTORE_PASSWORD")
            keyAlias = signingProp("KEY_ALIAS", "KEY_ALIAS")
            keyPassword = signingProp("KEY_PASSWORD", "KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            // Only a real signingConfig if every credential resolved — otherwise leave it
            // unsigned rather than fail the build (e.g. a plain `assembleRelease` with no
            // local.properties/env vars set, which CI's build_and_sign_apk.sh handles itself).
            val release = signingConfigs.getByName("release")
            if (release.storePassword != null && release.keyAlias != null && release.keyPassword != null) {
                signingConfig = release
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    androidResources {
        @Suppress("UnstableApiUsage")
        localeFilters += listOf(
            "en", "vi", "it", "de", "ru", "tr", "fi", "pl", "pt", "fr", "es", "zh-rCN",
            "id", "in", "ar", "ja", "zh-rTW", "uk", "iw", "az", "hi", "th", "nl", "ko",
            "ca", "fa", "bg",
        )
    }

    packaging {
        resources.excludes +=
            setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(projects.data)
    implementation(projects.media3)
    implementation(if (isFullBuild) projects.crashlytics else projects.crashlyticsEmpty)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)

    implementation(libs.work.runtime.ktx)
    implementation(libs.glance)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.play.services.wearable)
    implementation(libs.appcompat)
    coreLibraryDesugaring(libs.desugaring)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
}
