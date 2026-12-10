plugins {
    id("com.android.application") version "9.4.1" apply false
    // AGP 9 incluye Kotlin integrado: ya no se declara org.jetbrains.kotlin.android.
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
