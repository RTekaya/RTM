import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java-library")
    alias(libs.plugins.jetbrains.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xwhen-guards")
    }
    dependencies {
        implementation(project(":common"))
        implementation(project(":domain"))
        implementation(platform(libs.koin.bom))
        implementation(libs.koin.core)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.kotlinx.coroutines.swing)
        implementation(libs.vlcj)
    }
}
