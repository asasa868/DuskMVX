plugins { id("com.android.library"); id("com.google.devtools.ksp"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "com.example.duskmvx.wanandroid.usage"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    api(project(":core"))
    implementation("org.greenrobot:eventbus:3.3.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    ksp("com.github.asasa868:DuskMVX:1.4.0:ksp")
    ksp("androidx.room:room-compiler:2.8.5")
}
