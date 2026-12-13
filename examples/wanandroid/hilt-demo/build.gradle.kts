plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

/**
 * Hilt + KSP 的 `@IntoSet` 多绑定示范。
 *
 * 与暮光阅读主 app 完全隔离：独立 applicationId、独立 Application，
 * 不依赖 `:app` / `:core`，也不改变主 app 的注入方式（主 app 仍用 DuskDI）。
 */
android {
    namespace = "com.example.duskmvx.hiltdemo"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.example.duskmvx.hiltdemo"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Hilt 2.61 内置的 metadata 读取器只支持到 Kotlin metadata 2.4.0，而工程使用 Kotlin 2.5.0；
// 仅在示范模块内把读取器提升到 2.5.0，框架与版本目录保持不动。
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion("2.5.0")
            because("Hilt 2.61 需要能读取 Kotlin 2.5.0 metadata")
        }
    }
}

dependencies {
    // Hilt 的 @AndroidEntryPoint 只支持 ComponentActivity 系，需要 activity 依赖。
    implementation("androidx.activity:activity:1.13.0")
    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-android-compiler:2.61")
    testImplementation("junit:junit:4.13.2")
}
