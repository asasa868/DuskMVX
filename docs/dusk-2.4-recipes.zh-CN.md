# DuskMVX 2.4 工程配方与基准

> **适用版本**：2.4（`2.4.0`，2026-12-14 已发布，公开坐标 `com.github.asasa868:DuskMVX:2.4.0`，见 [Release](https://github.com/asasa868/DuskMVX/releases/tag/2.4.0)）。本文属于 2.4 的**工程配方线（M6a）**，只覆盖示例、基准与宿主接入配方；`dusk/src/**` 的能力改动由主线（M2–M5）交付。
>
> 本文新增的 Kotlin 代码块全部同源绑定到 `examples/wanandroid` 下可编译的源码，由 `python3 scripts/doc_snippets.py --check` 校验；无法编译的三方 SDK 片段使用非 `kotlin` 围栏并显式标注。

## 1. 工程配方模块总览

| 模块 | 类型 | 作用 | 验证入口 |
| --- | --- | --- | --- |
| `examples/wanandroid/benchmark` | `com.android.test` | Baseline Profile 生成、冷启动宏基准、MMKV / DataStore 微基准 | `:benchmark:generateBaselineProfile`、`:benchmark:connectedBenchmarkReleaseAndroidTest` |
| `examples/wanandroid/hilt-demo` | `com.android.application` | Hilt + KSP 的 `@IntoSet` 多绑定示范，独立 app、与暮光阅读完全隔离 | `:hilt-demo:assembleDebug` |
| `examples/wanandroid/recipes` | `com.android.library` | 定位 / 分享 / 支付 `DuskPlugin` 模板（`DEFERRED`）与崩溃上报配方 | `:recipes:assembleDebug`、`:recipes:testDebugUnitTest` |

三条边界：

- 基准模块**不进入** `:app` 的构建依赖，release 工作流仍只跑 `:app:assembleDebug` / `:app:assembleRelease`。
- MMKV 与 Hilt **只出现在示例模块**，不进入 `:dusk`，也不改变主 app 的 `DuskDI` 装配。
- 插件模板**不注册**进主 app 的默认插件表，只在 `recipes` 模块内编译与单测。

## 2. Baseline Profile 与冷启动基准

### 2.1 插件与变体

`:app` 与 `:benchmark` 同时应用 `androidx.baselineprofile` 1.5.0：

- 生产端（`:benchmark`）声明 `targetProjectPath = ":app"`，测试代码在目标 app 进程内执行；插件为测试模块创建 `benchmarkRelease` 变体，为被测量的 app 创建 `nonMinifiedRelease` 变体。
- `nonMinifiedRelease` 关闭 R8、沿用 debug 签名、`profileable = true`；正式 `release` 仍保持 `isMinifyEnabled = true`。
- `automaticGenerationDuringBuild` 保持默认的 `false`，`assembleRelease` 不会触发设备测试。

`benchmark` 模块使用已连接的模拟器（`useConnectedDevices = true`），不依赖 Gradle Managed Device：

```bash
# 构建机：先运行 ~/.wbuild/emu take std_api34 领取租约，串口使用返回值
ANDROID_SERIAL=<租约返回串口> \
bash gradlew -p examples/wanandroid :app:generateBaselineProfile
```

不设置 `WBUILD_ROOT`，包装器会为每次构建创建独立的远端快照目录。

生成结果落在官方目录约定 `examples/wanandroid/app/src/main/baselineProfiles/baseline-prof.txt`，并随源码提交；AGP 打包时写入 APK 的 `assets/dexopt/baseline.prof`。

### 2.2 采集用例

<!-- snippet:begin id=recipes.baseline-profile source=examples/wanandroid/benchmark/src/main/java/com/example/duskmvx/wanandroid/benchmark/BaselineProfileGenerator.kt -->
```kotlin
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun startupAndHomeScroll() {
        baselineProfileRule.collect(
            packageName = BenchmarkTarget.PACKAGE_NAME,
            maxIterations = 10,
            stableIterations = 3,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            // 首屏向下滚动一次，把列表测量、图片占位与卡片绘制纳入 Profile。
            val centerX = device.displayWidth / 2
            device.swipe(
                centerX,
                (device.displayHeight * 0.72f).toInt(),
                centerX,
                (device.displayHeight * 0.28f).toInt(),
                12,
            )
            device.waitForIdle()
        }
    }
}
```
<!-- snippet:end id=recipes.baseline-profile -->

### 2.3 冷启动宏基准

两组对照：`CompilationMode.None()`（仅 JIT）与 `CompilationMode.Partial(BaselineProfileMode.Require)`（安装 Profile 后的部分编译）。

```bash
# 仅 JIT
ANDROID_SERIAL=<租约返回串口> \
bash gradlew -p examples/wanandroid :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.duskmvx.wanandroid.benchmark.StartupBenchmark#startupJitOnly

# 安装 Baseline Profile 后
ANDROID_SERIAL=<租约返回串口> \
bash gradlew -p examples/wanandroid :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.duskmvx.wanandroid.benchmark.StartupBenchmark#startupWithBaselineProfile
```

| 组别 | 编译模式 | timeToInitialDisplay 中位数 | 相对 JIT 基线 |
| --- | --- | --- | --- |
| 无 Profile | `CompilationMode.None()` | 1419.2 ms | — |
| Baseline Profile | `CompilationMode.Partial(Require)` | 1134.8 ms | −20.0%（−284.4 ms） |

> 测量环境：Windows 构建机上的 `std_api34` 模拟器（Android 14，x86_64），`iterations = 5`，已通过 `androidx.benchmark.suppressErrors=EMULATOR` 抑制模拟器错误。数字只用于同机同镜像的前后对照，**不能**当作真机绝对值或跨设备横比依据。

## 3. MMKV `KeyValueStore` 基准

MMKV 版本 `2.4.3`（Maven Central `com.tencent:mmkv`），只出现在 `benchmark` 模块。适配器把 MMKV 的同步 mmap 读写接到框架公开的 `KeyValueStore` 契约上：

<!-- snippet:begin id=recipes.mmkv-store source=examples/wanandroid/benchmark/src/main/java/com/example/duskmvx/wanandroid/benchmark/MmkvKeyValueStore.kt -->
```kotlin
class MmkvKeyValueStore(private val mmkv: MMKV) : KeyValueStore {
    override suspend fun read(key: String): String? = mmkv.decodeString(key)

    override suspend fun write(key: String, value: String) {
        require(key.isNotBlank()) { "键名不得为空" }
        check(mmkv.encode(key, value)) { "MMKV 写入失败：$key" }
    }

    override suspend fun remove(key: String) {
        mmkv.removeValueForKey(key)
    }

    override suspend fun clear() {
        mmkv.clearAll()
    }
}
```
<!-- snippet:end id=recipes.mmkv-store -->

对照实现是框架自带的 `DataStoreKeyValueStore`（Preferences DataStore）。两侧都通过同一个契约调用，差异只来自实现本身；DataStore 的读写包含事务与协程调度成本，这是契约语义的一部分，不是「实现更差」。

```bash
# 微基准在 com.android.test 模块里跑，test APK 天然 debuggable 且未 AOT；
# 模拟器上只能做相对对照，因此显式抑制 DEBUGGABLE / NOT-AOT-COMPILED 并只启用微基准规则。
ANDROID_SERIAL=<租约返回串口> \
bash gradlew -p examples/wanandroid :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.duskmvx.wanandroid.benchmark.KeyValueStoreBenchmark \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Microbenchmark \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR,DEBUGGABLE,NOT-AOT-COMPILED
```

| 用例 | 实现 | 中位耗时 | 相对 MMKV | 中位分配次数 |
| --- | --- | --- | --- | --- |
| 单键写 | MMKV | 8.57 µs | 1.0× | 8 |
| 单键写 | DataStore | 857.45 µs | ≈100× | 239 |
| 单键读 | MMKV | 6.50 µs | 1.0× | 9 |
| 单键读 | DataStore | 27.98 µs | ≈4.3× | 35 |

> 测量条件：`std_api34` 模拟器（Android 14 / x86_64 / userdebug），test APK 天然 debuggable 且未 AOT，已显式抑制 `DEBUGGABLE` 与 `NOT-AOT-COMPILED`。两侧在同一轮 JIT 条件下测量，数字只用于相对对照。DataStore 的写包含事务与协程调度，MMKV 写是同步 mmap + protobuf，差异同时来自实现与契约语义。

### 3.2 Windows 构建机的两个已知限制

- AGP 会把每轮测量的 perfetto trace 回拉到 `build/outputs/connected_android_test_additional_output/.../std_api34(AVD) - 14/`，完整路径达到 **260 字符**，正好命中 Windows `MAX_PATH`，adb 报 `cannot create ...: Not a directory`。基准 JSON 与每用例 logcat 路径更短，不受影响；微基准任务最终 `BUILD SUCCESSFUL`。
- `AndroidBenchmarkRunner` 在每个用例结束后会拉起 `androidx.benchmark.IsolationActivity` 清理现场；共享模拟器负载高时，45 秒内未进入 idle 会让整个 connected 任务返回 1。用例本身已通过（JUnit XML `failures=0`），测量数据在退出前已经落盘。

### 3.1 16 KB 页对齐结论与来源

- **结论**：MMKV `2.4.3` 的 `arm64-v8a` 与 `x86_64` 原生库全部 `LOAD` 段 `p_align = 0x4000`（16 KB），满足 Android 15+ 16 KB 页设备要求。
- **一手核实**：从 Maven Central 下载 `mmkv-2.4.3.aar`，解出 `jni/{arm64-v8a,x86_64}/libmmkv.so` 后解析 ELF program header，三个 `LOAD` 段对齐均为 `0x4000`。
- **版本来源**：MMKV GitHub Release `v1.3.14` 明确写明「Support 16K pagesize / Upgrade to NDK r28.1 to have full support of 16K pagesize」，`2.4.3` 沿用同一构建链。
- **ABI 注意**：`2.4.3` 的 AAR 只包含 `arm64-v8a` 与 `x86_64`，不含 32 位 ABI；仅 64 位设备可接入。

## 4. Hilt + KSP 的 `@IntoSet` 示范

`examples/wanandroid/hilt-demo` 是独立 application 模块（`applicationId = com.example.duskmvx.hiltdemo`），版本为 Hilt `2.61`、KSP `2.3.15`，不依赖 `:app` / `:core`。

> **已知版本约束**：Hilt `2.61` 自带的 Kotlin metadata 读取器最高支持 metadata `2.4.0`，而工程使用 Kotlin `2.5.0`，直接编译会在 `hiltJavaCompile` 报 “Provided Metadata instance has version 2.5.0”。示范模块只在该模块内把 `org.jetbrains.kotlin:kotlin-metadata-jvm` 提升到 `2.5.0`（`resolutionStrategy.eachDependency`），不改框架、版本目录或其它模块；待 Hilt 上游支持 Kotlin 2.5 后可移除。

<!-- snippet:begin id=recipes.hilt-into-set source=examples/wanandroid/hilt-demo/src/main/java/com/example/duskmvx/hiltdemo/AnalyticsSink.kt -->
```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds
    @IntoSet
    abstract fun bindLogSink(impl: LogAnalyticsSink): AnalyticsSink

    @Binds
    @IntoSet
    abstract fun bindPreferencesSink(impl: PreferencesAnalyticsSink): AnalyticsSink
}
```
<!-- snippet:end id=recipes.hilt-into-set -->

消费方用 `Set<@JvmSuppressWildcards AnalyticsSink>` 接收全部绑定；`@JvmSuppressWildcards` 是 Dagger 多绑定 Set 注入的必要条件：

```bash
bash gradlew -p examples/wanandroid :hilt-demo:assembleDebug :hilt-demo:testDebugUnitTest
```

新增渠道只需新增一个实现 + 一条 `@Binds @IntoSet`，`AnalyticsRegistry` 不用改；缺少实现或绑定冲突都会在 KSP/Dagger 编译期失败。

## 5. 定位 / 分享 / 支付插件模板（`DEFERRED`）

三个模板都实现现有 `DuskPlugin` SPI、`stage = InitStage.DEFERRED`、零三方 SDK 依赖，只在 `recipes` 模块内编译：

<!-- snippet:begin id=recipe.location-plugin source=examples/wanandroid/recipes/src/main/java/com/example/duskmvx/wanandroid/recipes/LocationPlugin.kt -->
```kotlin
object LocationPlugin : DuskPlugin<LocationConfig> {
    override val id: String = "recipe.location"

    override val stage: InitStage = InitStage.DEFERRED

    override fun createConfig(): LocationConfig = LocationConfig()

    override fun install(context: DuskPluginContext, config: LocationConfig) {
        // TODO(宿主): 在此保存配置并在 privacyConsent 回调里初始化具体定位 SDK。
        context.onRollback {
            // TODO(宿主): 停止定位、注销监听并释放 SDK 客户端。
        }
    }
}
```
<!-- snippet:end id=recipe.location-plugin -->

<!-- snippet:begin id=recipe.share-plugin source=examples/wanandroid/recipes/src/main/java/com/example/duskmvx/wanandroid/recipes/SharePlugin.kt -->
```kotlin
object SharePlugin : DuskPlugin<ShareConfig> {
    override val id: String = "recipe.share"

    override val stage: InitStage = InitStage.DEFERRED

    override fun createConfig(): ShareConfig = ShareConfig()

    override fun install(context: DuskPluginContext, config: ShareConfig) {
        // TODO(宿主): 在此注册微信/QQ/微博的 WXApi、Tencent、WBAPI 等客户端。
        context.onRollback {
            // TODO(宿主): 反注册各渠道回调，避免 Activity 泄漏。
        }
    }
}
```
<!-- snippet:end id=recipe.share-plugin -->

<!-- snippet:begin id=recipe.pay-plugin source=examples/wanandroid/recipes/src/main/java/com/example/duskmvx/wanandroid/recipes/PayPlugin.kt -->
```kotlin
object PayPlugin : DuskPlugin<PayConfig> {
    override val id: String = "recipe.pay"

    override val stage: InitStage = InitStage.DEFERRED

    override fun createConfig(): PayConfig = PayConfig()

    override fun install(context: DuskPluginContext, config: PayConfig) {
        // TODO(宿主): 在此注册微信支付 WXPayEntryActivity 与支付宝 Result 回调。
        context.onRollback {
            // TODO(宿主): 清理未完成的订单监听与回调分发器。
        }
    }
}
```
<!-- snippet:end id=recipe.pay-plugin -->

宿主接入顺序：

1. 把 `recipes` 作为模块依赖或直接拷贝模板源码到宿主工程。
2. 在 `DuskConfiguration.Builder` 里 `install(LocationPlugin) { ... }` 等覆盖配置（模板不会自动注册）。
3. 用户同意隐私政策、具备对应权限后调用 `Dusk.activateDeferred()` 激活延迟阶段；安装失败会回滚已安装的延迟插件，可重试。
4. 适配器负责把模板里的渠道枚举映射到微信 / 支付宝 / 高德等 SDK，并由宿主完成合规声明与隐私清单。

## 6. 三方适配器配方

### 6.1 崩溃上报（Bugly / Crashlytics）

`CrashPlugin` 已经提供 `CrashConfig.listener`，宿主只需把异常转发给三方 SDK；插件自身仍会落盘并按 `chainPreviousHandler` 交还前任处理器：

<!-- snippet:begin id=recipe.crash-reporting source=examples/wanandroid/recipes/src/main/java/com/example/duskmvx/wanandroid/recipes/CrashReportingRecipe.kt -->
```kotlin
/**
 * 安装崩溃插件并把异常转发给宿主上报器（Bugly / Crashlytics 等）。
 *
 * 插件自身仍会落盘，并按 `chainPreviousHandler` 交还前任处理器；
 * [reporter] 内只做 SDK 上报，不要再向外抛异常，否则会掩盖原始崩溃。
 */
fun DuskConfiguration.Builder.installCrashReporting(
    reporter: (thread: Thread, throwable: Throwable) -> Unit,
) {
    install(CrashPlugin) {
        enabled = true
        chainPreviousHandler = true
        listener = { thread, throwable -> reporter(thread, throwable) }
    }
}
```
<!-- snippet:end id=recipe.crash-reporting -->

Bugly / Crashlytics 的 SDK 初始化仍由宿主在 `Application.onCreate` 完成，`reporter` 内只调用 SDK 的上报 API，不要再向外抛异常。

主线还交付了独立的崩溃上报 SPI `DuskCrashReporter`：把实现挂到 `TelemetryConfig.crashReporter` 后，`Dusk.telemetry().reportCrash(throwable, context)` 会把异常显式交给它（埋点未安装或未启用时静默丢弃）。这条链路只做转发、不替换系统处理器，与上面的 `CrashConfig.listener` 互不干扰，宿主可只选一条，也可让 `listener` 同时写 Bugly 与 `reportCrash`。

### 6.2 推送接入（FCM / 极光 / 友盟）

> **契约状态**：`DuskPushChannelAdapter`、`DuskPushMessage`、`DuskPushClient` 与 `DuskCrashReporter` 已随 2.4 主线（M2–M5）合入 `:dusk`，本节引用的是已发布契约。可运行的真实形状见 `examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/PushDemo.kt` 的 `FakePushAdapter`。

宿主侧适配器实现 `DuskPushChannelAdapter` 的六个成员，注册、注销、权限申请与点击路由统一由 `DuskPushClient` 汇聚：

```text
实现 DuskPushChannelAdapter：
  - id：通道稳定标识，同一客户端内唯一
  - token: StateFlow<String?>：当前 Token，空值表示尚未就绪
  - messages / clicks: SharedFlow<DuskPushMessage>：透传消息与点击事件
  - suspend register() / unregister()：向厂商 SDK 注册与注销，失败由客户端记录

接入步骤：
  1. 在 DuskConfiguration.Builder 中 install(PushPlugin)，插件默认 DEFERRED
  2. 隐私同意后调用 Dusk.activateDeferred()，再用 Dusk.push().client().register(adapter) 注册通道
  3. 通知权限用 client.requestNotificationPermission(requester, onResult)；API 33 以下直接回调 GRANTED
  4. 点击事件默认按 DuskPushMessage.clickUri 交给 core URI 注册表（PushConfig.autoRouteClicks 默认 true）；
     需要自定义时关闭该开关并自行消费 client.clicks
```

`Dusk.push()` 返回 `DuskPush`，`DuskPush.client()` 在插件未安装、已回滚或 `PushConfig.enabled = false` 时抛 `IllegalStateException`，因此必须放在 `activateDeferred()` 之后调用。

### 6.3 合规声明

定位、分享、支付、推送、崩溃五类适配器都涉及三方 SDK 的隐私采集。宿主必须自行完成隐私政策、SDK 清单、初始化时机（延迟到用户同意之后）与合规声明；DuskMVX 只提供 SPI 与生命周期钩子，不替宿主做合规判断。

## 7. 验证记录

| 门禁 | 命令 | 结果 |
| --- | --- | --- |
| 主 app 不受影响 | `bash gradlew -p examples/wanandroid :app:assembleDebug` | 通过（`:app:assembleDebug` BUILD SUCCESSFUL） |
| Hilt 示范 | `:hilt-demo:assembleDebug :hilt-demo:testDebugUnitTest` | 通过（assemble + 2/2 单测） |
| 插件模板 | `:recipes:assembleDebug :recipes:testDebugUnitTest` | 通过（assemble + 4/4 单测） |
| 基准模块 | `:benchmark:assemble` | 通过（`:benchmark:assemble` BUILD SUCCESSFUL） |
| Profile 生成 | `:app:generateBaselineProfile` | Profile 已生成（29969 行 / 3.15 MB）；包装任务因 IsolationActivity 收尾超时返回 1，见 §3.2 |
| 宏基准 | `StartupBenchmark#startupJitOnly` / `#startupWithBaselineProfile` | 2/2 用例通过并出数；任务整体因同一 IsolationActivity 收尾超时返回 1 |
| 微基准 | `KeyValueStoreBenchmark` | 4/4 用例通过，BUILD SUCCESSFUL |
| 文档同源 | `python3 scripts/doc_snippets.py --check` | 通过（漂移 0 / 断链 0） |
| 脚本单测 | `python3 -m unittest discover -s scripts/tests -p 'test_*.py'` | 通过（89 tests OK） |
