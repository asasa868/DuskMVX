buildscript {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0") }
}
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.library") version "9.5.3" apply false
    id("com.android.test") version "9.5.3" apply false
    // Baseline Profile 1.5.0 与 benchmark 1.5.0 同批发布，AGP 9.5.3 由插件自身按特性探测适配。
    id("androidx.baselineprofile") version "1.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.15" apply false
    id("com.google.dagger.hilt.android") version "2.61" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
}
