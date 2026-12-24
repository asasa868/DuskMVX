/**
 * @projectName com.example.dusk.starter.ui-modules
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:50
 * @version 2.11.0
 * @description: 启动模板内置的阅读业务模块副本
 *
 * 源码与暮光阅读示例的内部业务模块同源，随模板一起复制以保证独立构建。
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
}

// 独立构建时由 duskVersion 切换 JitPack 公开坐标；仓库内留空走复合构建替换。
val duskVersion = providers.gradleProperty("duskVersion").orNull.orEmpty()
val duskUiCoordinate = if (duskVersion.isNotBlank()) {
    "com.github.asasa868.DuskMVX:ui:$duskVersion"
} else {
    "io.github.asasa868:Dusk-ui:local"
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation(duskUiCoordinate)
}
