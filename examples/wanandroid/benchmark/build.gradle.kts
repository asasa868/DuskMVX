plugins {
    id("com.android.test")
    id("androidx.baselineprofile")
}

/**
 * 基准与 Baseline Profile 生产模块。
 *
 * 只做「测量」与「生成 Profile」：不进入 `:app` 的依赖图，也不改变 release 工作流，
 * 因为 [androidx.baselineprofile] 的 automaticGenerationDuringBuild 默认关闭。
 */
android {
    namespace = "com.example.duskmvx.wanandroid.benchmark"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        // BaselineProfileRule 要求 API 28+；真机/模拟器都按 34 以上验证。
        minSdk = 28
        targetSdk = 37
        // 宏基准独立进程直接用标准运行器，微基准仍使用专用隔离活动。
        testInstrumentationRunner = if (providers.gradleProperty("duskStartupGate").isPresent) {
            "androidx.test.runner.AndroidJUnitRunner"
        } else "androidx.benchmark.junit4.AndroidBenchmarkRunner"
        // 模拟器上跑基准必须显式抑制 EMULATOR 错误，否则 Macrobenchmark 直接抛错。
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
        // 显式启用三类规则；baselineprofile 插件会按变体覆盖为 macrobenchmark / baselineprofile。
        testInstrumentationRunnerArguments["androidx.benchmark.enabledRules"] =
            "Microbenchmark,Macrobenchmark,BaselineProfile"
    }
    // 生产模块指向被测量的主 app；测试代码在目标进程内执行。
    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    // 构建机已有 std_api* 模拟器租约，不走 Gradle Managed Device（避免额外下载系统镜像）。
    useConnectedDevices = true
}

// 与 :core 相同的依赖开关：留空公开坐标即走仓库内 :dusk 复合构建。
val duskLocalCoordinate = providers.gradleProperty("duskLocalCoordinate").get()
val duskPublicCoordinate = providers.gradleProperty("duskPublicCoordinate").orNull.orEmpty()
val duskCoordinate = duskPublicCoordinate.ifBlank { duskLocalCoordinate }

dependencies {
    implementation("androidx.benchmark:benchmark-macro-junit4:1.5.0")
    implementation("androidx.benchmark:benchmark-junit4:1.5.0")
    implementation("androidx.test:core:1.7.0")
    implementation("androidx.test.ext:junit:1.3.0")
    implementation("androidx.test:runner:1.7.0")
    implementation("androidx.test.uiautomator:uiautomator:2.4.1")
    // MMKV 只出现在基准模块，绝不进入 :dusk。
    implementation("com.tencent:mmkv:2.4.3")
    // 直接复用框架公开的 KeyValueStore / DataStoreKeyValueStore 契约。
    implementation(duskCoordinate)
}
