/**
 * @projectName DuskMVX.consumer-runtime-observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:50
 * @version 2.11.0
 * @description 仅主库的运行观测验收宿主
 *
 * 构建目录独立，产物复制到主库报告白名单目录以便远端回传。
 */
plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}
android {
    namespace = "com.lzq.dusk.runtimefixture"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.lzq.dusk.runtimefixture"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    testBuildType = providers.gradleProperty("runtimeVariant").orElse("debug").get()
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
}
dependencies {
    implementation("io.github.asasa868:Dusk")
    implementation("androidx.activity:activity-compose:1.13.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
tasks.register<Copy>("stageRuntimeHost") {
    dependsOn("assembleDebug", "assembleRelease")
    from(layout.buildDirectory.dir("outputs/apk/debug")) { into("debug") }
    from(layout.buildDirectory.dir("outputs/apk/release")) { into("release") }
    into(layout.projectDirectory.dir("../../../dusk/build/outputs/runtime-host"))
}
tasks.register<Copy>("stageRuntimeDeviceApks") {
    dependsOn("assembleAndroidTest")
    from(layout.buildDirectory.dir("outputs/apk/androidTest"))
    into(layout.projectDirectory.dir("../../../dusk/build/outputs/runtime-host/androidTest"))
}
tasks.register<Copy>("stageRuntimeDeviceReports") {
    from(layout.buildDirectory.dir("outputs/androidTest-results"))
    from(layout.buildDirectory.dir("reports/androidTests"))
    into(layout.projectDirectory.dir("../../../dusk/build/reports/runtime-host-device"))
}
