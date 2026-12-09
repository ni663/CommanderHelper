import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Version numbers live in src/main/version.properties so they update with the source files.
val appVersion = Properties().apply {
    file("src/main/version.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// The APK is named for the app and its version: CommanderHelper-Watch-2.10.4-debug.apk.
base {
    archivesName.set("CommanderHelper-Watch-" + appVersion.getProperty("versionName", "0.1.0"))
}

android {
    namespace = "com.ni83.commander.wear"
    compileSdk = 37

    defaultConfig {
        // Must match the phone app's applicationId (and signing key) for the Data Layer to connect them.
        applicationId = "com.ni83.commander"
        minSdk = 30
        targetSdk = 34
        versionCode = appVersion.getProperty("versionCode", "1").toInt()
        versionName = appVersion.getProperty("versionName", "0.1.0")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation(project(":shared"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")

    // Wear OS UI
    implementation("androidx.wear.compose:compose-material:1.4.0")
    implementation("androidx.wear.compose:compose-foundation:1.4.0")
    implementation("androidx.wear:wear-input:1.2.0")

    // Tile and watch face complication
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1")
    implementation("com.google.guava:guava:33.3.1-android")

    // Phone link
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    // Play services brings in an old Fragment; the ActivityResult APIs need 1.3.0 or later (release lint stops the build otherwise).
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
}
