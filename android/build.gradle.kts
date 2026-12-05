// Android Gradle Plugin 9 compiles Kotlin itself ("built-in Kotlin"), so the Kotlin Android
// plugin is gone. These Kotlin plugins (Compose compiler, serialization, and plain Kotlin for
// :shared) all use the same Kotlin version.
plugins {
    id("com.android.application") version "9.5.0" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.10" apply false
}
