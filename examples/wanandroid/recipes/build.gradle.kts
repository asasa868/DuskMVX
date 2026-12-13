plugins {
    id("com.android.library")
}

/**
 * 第三方能力插件模板（定位 / 分享 / 支付）。
 *
 * 只依赖框架公开的 `DuskPlugin` SPI，不引入任何三方 SDK；模板不注册进主 app 的插件表，
 * 适配器由宿主按需接入并自行完成隐私合规声明。
 */
android {
    namespace = "com.example.duskmvx.wanandroid.recipes"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// 与 :core 相同的依赖开关：留空公开坐标即走仓库内 :dusk 复合构建。
val duskLocalCoordinate = providers.gradleProperty("duskLocalCoordinate").get()
val duskPublicCoordinate = providers.gradleProperty("duskPublicCoordinate").orNull.orEmpty()
val duskCoordinate = duskPublicCoordinate.ifBlank { duskLocalCoordinate }

dependencies {
    implementation(duskCoordinate)
    testImplementation("junit:junit:4.13.2")
}
