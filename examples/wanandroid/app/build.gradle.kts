plugins {
    id("com.android.application")
    // 消费端插件：注册 nonMinifiedRelease / benchmarkRelease 变体并打包生成的 baseline-prof.txt。
    id("androidx.baselineprofile")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    // 2.4 本地数据演示：示例自己的 Room 库用 KSP 编译，处理器只进本模块。
    id("com.google.devtools.ksp")
}
// 新版公开前只把媒体配方加入仓库内的复合构建，公开坐标继续验证已发布版本。
val mediaCandidate = providers.gradleProperty("duskPublicCoordinate").orNull.isNullOrBlank()
android {
    if (mediaCandidate) {
        sourceSets.named("debug") {
            kotlin.directories += "src/media28/java"
            res.directories += "src/media28/res"
            manifest.srcFile("src/media28/AndroidManifest.xml")
        }
        sourceSets.named("androidTest") { kotlin.directories += "src/media28AndroidTest/java" }
    }
    namespace = "com.example.duskmvx.wanandroid"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.example.duskmvx.wanandroid"
        minSdk = 26; targetSdk = 37; versionCode = 1; versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes { release {
        isMinifyEnabled = true
        signingConfig = signingConfigs.getByName("debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "consumer-rules.pro")
    } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    // Robolectric 单测需要读取示例资源；Room 与调试面板用例都在 JVM 内完成。
    testOptions { unitTests.isIncludeAndroidResources = true }
}
dependencies {
    // 消费端声明 Profile 生产模块；缺这一条时 generateBaselineProfile 只会空跑。
    baselineProfile(project(":benchmark"))
    implementation(project(":core"))
    if (mediaCandidate) implementation("com.google.zxing:core:3.5.4")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material3:material3-window-size-class:1.5.0")
    implementation("androidx.compose.material3.adaptive:adaptive-layout:1.3.0")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation:1.3.0")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation3:1.3.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    implementation("androidx.browser:browser:1.10.0")
    implementation("androidx.webkit:webkit:1.18.0")
    // Room 只出现在示例模块，版本与仓库 gradle/libs.versions.toml 的 androidx-room 保持一致。
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.junit.jupiter:junit-jupiter-api:5.13.4")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
    androidTestImplementation("androidx.test.espresso:espresso-intents:3.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
    androidTestImplementation("androidx.exifinterface:exifinterface:1.4.2")
}
