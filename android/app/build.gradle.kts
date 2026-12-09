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

// The APK is named for the app and its version: CommanderHelper-2.10.4-debug.apk.
base {
    archivesName.set("CommanderHelper-" + appVersion.getProperty("versionName", "0.1.0"))
}

android {
    namespace = "com.ni83.commander"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ni83.commander"
        minSdk = 29
        targetSdk = 36
        versionCode = appVersion.getProperty("versionCode", "1").toInt()
        versionName = appVersion.getProperty("versionName", "0.1.0")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sideload builds: sign release with the debug key so "Build APK" just works.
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
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    // Launch splash screen (Android 12+ style, back-ported to older versions).
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // The icon set is no longer in the Compose BOM; 1.7.8 is its final version.
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Galaxy Watch link (Wearable Data Layer)
    implementation(project(":shared"))
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    // Play services brings in an old Fragment; the ActivityResult APIs need 1.3.0 or later (release lint stops the build otherwise).
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
}
