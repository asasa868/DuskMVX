plugins { id("com.android.library"); id("com.google.devtools.ksp"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "com.example.duskmvx.wanandroid.usage"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
val duskLocalDev = providers.gradleProperty("duskLocalDev").orNull == "true"
dependencies {
    api(project(":core"))
    implementation("org.greenrobot:eventbus:3.3.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    // 1.7.0 开发期仅在显式开启临时开关时切到本地处理器，默认保持公开固定坐标不变。
    ksp(if (duskLocalDev) "io.github.asasa868:dusk-local-ksp:1.7.0-dev" else "com.github.asasa868:DuskMVX:1.7.0:ksp")
    ksp("androidx.room:room-compiler:2.8.5")
}
