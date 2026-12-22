/**
 * @projectName com.example.dusk.starter
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 08:06
 * @version 2.7.0
 * @description: 示例应用与验收入口
 *
 * 调试检查与发布构建分进程执行，设备测试另行指定串口。
 */
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.example.dusk.starter"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.example.dusk.starter"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    val duskVersion = providers.gradleProperty("duskVersion").orNull
    if (duskVersion.isNullOrBlank()) {
        implementation("io.github.asasa868:Dusk:local")
        implementation("io.github.asasa868:Dusk-ui:local")
    } else {
        implementation("com.github.asasa868.DuskMVX:dusk:$duskVersion")
        implementation("com.github.asasa868.DuskMVX:ui:$duskVersion")
    }
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation(project(":ui-modules"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

tasks.register("starterCheck") {
    group = "verification"
    dependsOn("lintDebug", "testDebugUnitTest", "assembleDebug", "assembleDebugAndroidTest")
}
