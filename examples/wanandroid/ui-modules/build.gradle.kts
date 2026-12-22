/**
 * @projectName com.example.duskmvx.wanandroid.ui.modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 10:45
 * @version 2.10.0
 * @description: 暮光阅读示例内部业务界面与视觉回归宿主
 *
 * 只供仓库内示例和模板验证使用，不配置发布任务。
 */
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.duskmvx.wanandroid.uimodules"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// 联调仓库源码时走复合构建替换；模板和示例使用同一套坐标开关。
val duskVersion = providers.gradleProperty("duskVersion").orNull.orEmpty()
val duskPublicCoordinate = providers.gradleProperty("duskPublicCoordinate").orNull.orEmpty()
val duskUiLocalCoordinate = providers.gradleProperty("duskUiLocalCoordinate").orNull
    ?.takeIf { it.isNotBlank() } ?: "io.github.asasa868:Dusk-ui"
val duskUiCoordinate = when {
    duskVersion.isNotBlank() -> "com.github.asasa868.DuskMVX:ui:$duskVersion"
    duskPublicCoordinate.isBlank() -> duskUiLocalCoordinate
    duskPublicCoordinate.startsWith("com.github.asasa868.DuskMVX:") ->
        "com.github.asasa868.DuskMVX:ui:${duskPublicCoordinate.substringAfterLast(':')}"
    duskPublicCoordinate.startsWith("com.github.asasa868:DuskMVX:") ->
        "com.github.asasa868.DuskMVX:ui:${duskPublicCoordinate.substringAfterLast(':')}"
    duskPublicCoordinate.startsWith("io.github.asasa868:Dusk:") ->
        "io.github.asasa868:Dusk-ui:${duskPublicCoordinate.substringAfterLast(':')}"
    else -> error("无法从 $duskPublicCoordinate 推导 dusk-ui 坐标")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation(duskUiCoordinate)
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val recordUi = providers.gradleProperty("recordDuskUi").orNull == "true"
tasks.withType<Test>().configureEach {
    inputs.files(fileTree("src/test/screenshots"))
    systemProperty("roborazzi.test.record", recordUi)
    systemProperty("roborazzi.test.verify", !recordUi)
    systemProperty("user.timezone", "UTC")
    if (recordUi) outputs.upToDateWhen { false }
}
