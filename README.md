# DuskMVX

[![](https://jitpack.io/v/asasa868/DuskMVX.svg)](https://jitpack.io/#asasa868/DuskMVX)

DuskMVX 是面向 Android 的开发框架，使用 Kotlin、协程和 Compose。**[当前公开版本 2.11.5](https://github.com/asasa868/DuskMVX/releases/tag/2.11.5)** 于 2026-12-29 发布。框架以多 Activity 和 Compose 组织页面，启动时自动装配内置插件，宿主只需覆写需要调整的配置。

## 版本说明

**2.11.5**（2026-12-29 发布，公开坐标 `com.github.asasa868:DuskMVX:2.11.5`）收口会话与存储、相机与后台任务、插件与推送、示例离线与阅读恢复、界面库 RTL 滑块与高对比皮肤及发布可信度；公开 API 与 `dusk/api/dusk.api` 未变，详见 [CHANGELOG](CHANGELOG.md)。

**2.11.4**（2026-12-28 发布，公开坐标 `com.github.asasa868:DuskMVX:2.11.4`）汇总方案 A 内部重构：WebView 生命周期、网络配置与取消登记、Worker 策略、相机录像状态机、调试拆分、主题令牌、收藏状态机、FeedReducer、路由与离线/阅读恢复；公开 API 与 `dusk/api/dusk.api` 未变，详见 [CHANGELOG](CHANGELOG.md)。

**2.11.3**（2026-12-25 发布，公开坐标 `com.github.asasa868:DuskMVX:2.11.3`）支持在 Retrofit 接口中直接返回 [`DuskHttpResult<T>`](docs/integration.md#retrofit-返回-duskhttpresultt)。暮光阅读的 54 个接口已采用这一写法。本版还修复了分页重试、会话恢复和并发下载等问题，公开 API 与 `dusk/api/dusk.api` 未变，详见 [CHANGELOG](CHANGELOG.md)。

**2.11.2**（2026-12-25 发布，公开坐标 `com.github.asasa868:DuskMVX:2.11.2`）清理了 2.11.1 的编译告警，迁移到 Compose 测试规则 v2，更新弃用 API 的调用和 Gradle 任务注册写法。公开 API 与 `dusk/api/dusk.api` 未变，详见 [CHANGELOG](CHANGELOG.md)。

**2.11.1**（2026-12-24 发布，公开坐标 `com.github.asasa868:DuskMVX:2.11.1`）：2.11.0 的缺陷修复与行为收紧版本，公开 API 与 `dusk/api/dusk.api` 未变；涵盖核心与调试、网络与流式、存储/后台/下载/推送与会话、相机与媒体、导航与 WebView、运行观测面板、暮光阅读示例及构建门禁修复，详见 [CHANGELOG](CHANGELOG.md)。

**2.11.0**（2026-12-24 发布，公开坐标 `com.github.asasa868:DuskMVX:2.11.0`）：A 线主库新增[运行观测面板](docs/dusk-2.11-runtime-observation.zh-CN.md)，提供性能/告警、缓存、本地数据、后台/进程四区，只读刷新、会话遮罩；保留旧面板，Release 保留 ABI 且零激活，不依赖 dusk-ui。B 线界面库新增[整套皮肤](docs/ui/theme.md)、[玻璃策略](docs/ui/glass.md)、[结构化令牌与双格式导出](docs/ui/tokens.md)与[固定环境预览](docs/ui/preview.md)；默认中性、不自动开玻璃，旧入口与构造器保持。升级见[2.10 → 2.11 升级](docs/dusk-2.11-upgrade-from-2.10.zh-CN.md)，操作与验证见[操作与排障](docs/dusk-2.11-operations.zh-CN.md)与[验证与证据门禁](docs/ui/verification.md)。

**2.10.0**（2026-12-22 发布，公开坐标 `com.github.asasa868:DuskMVX:2.10.0`）：`dusk-ui` 标准组件改为 Compose Foundation 自绘的 Apple/HIG 风格，默认主题为中性系统色且无玻璃、无暮光品牌；新增 `DuskGlassTheme` 显式玻璃组件主题。阅读业务与 96 张暮光视觉基线迁到示例内部模块 `examples/wanandroid/ui-modules`，`dusk-ui` 不再发布 `com.lzq.dusk.ui.modules.*`。升级见[2.9 → 2.10 迁移指南](docs/dusk-2.10-upgrade-from-2.9.zh-CN.md)，接口与组件见[界面库文档](docs/ui/README.md)和[暮光阅读示范](docs/showcase/wanandroid/README.md)。

**2.9.0**（2026-12-19 发布，公开坐标 `com.github.asasa868:DuskMVX:2.9.0`）：界面库升级[玻璃材质、主题与可读性、排版与交互动效](docs/dusk-2.9-ui.zh-CN.md)，统一输入导航与七套页面模板并改版暮光阅读界面。既有主题与组件调用保持兼容，2.8 项目统一更新版本号即可。

**2.8.0**（2026-12-17 发布，公开坐标 `com.github.asasa868:DuskMVX:2.8.0`）：A 线补齐[窗口分栏、折叠姿态、键鼠输入与本地化适配](docs/dusk-2.8-adaptation.zh-CN.md)，B 线提供[画廊、播放控件、扫码、通知、桌面小组件和快捷方式](docs/dusk-2.8-media.zh-CN.md)。[从 2.7 升级](docs/dusk-2.8-upgrade-from-2.7.zh-CN.md)可保留原页面和依赖入口，按需接入新能力。

**2.7.0**（2026-12-15 发布，公开坐标 `com.github.asasa868:DuskMVX:2.7.0`）：界面库新增[账号、消息、收藏、历史、搜索和设置等业务模块](docs/dusk-2.7-modules.zh-CN.md)。[晨读模板](docs/dusk-2.7-starter.zh-CN.md)演示了从登录到离线阅读的完整路径和整页替换方式。[从 2.6 升级](docs/dusk-2.7-upgrade-from-2.6.zh-CN.md)可保留原有页面和依赖入口。

**2.6.0**（2026-12-14 发布，公开坐标 `com.github.asasa868:DuskMVX:2.6.0`）：支持[崩溃恢复、主线程告警与启动预算](docs/dusk-2.6-reliability.zh-CN.md)，界面库新增[进阶组件、表单校验、品牌主题与截图回归](docs/dusk-2.6-ui.zh-CN.md)。[从 2.5 升级](docs/dusk-2.6-upgrade-from-2.5.zh-CN.md)只需统一更新版本号。

**2.5.0**（2026-12-14 发布，公开坐标 `com.github.asasa868:DuskMVX:2.5.0`）：主库新增页面四态、分页和状态恢复能力；可选的 [dusk-ui](docs/dusk-2.5-ui.zh-CN.md) 提供主题、组件和七个页面模板。沿用普通仓库级依赖的项目只需更新版本号即可引入两个模块。使用 `@aar` 或禁用传递依赖的项目请先看 [2.4 → 2.5 升级指南](docs/dusk-2.5-upgrade-from-2.4.zh-CN.md)。

**2.4.0**（2026-12-14 发布，公开坐标 `com.github.asasa868:DuskMVX:2.4.0`）：新增加密 Cookie 会话、通知渠道、通用文件分享、域名容灾、图片压缩与 EXIF、强类型埋点与 Compose 曝光、厂商无关推送抽象和调试能力包，公开 API 只增不减。用法见[2.4 运行时能力](docs/dusk-2.4-runtime-capabilities.zh-CN.md)，工程配方见[2.4 工程配方与基准](docs/dusk-2.4-recipes.zh-CN.md)，升级步骤见[2.3 → 2.4 升级指南](docs/dusk-2.4-upgrade-from-2.3.zh-CN.md)，详见 [CHANGELOG](CHANGELOG.md)。

**2.3.2**（2026-12-12 发布，公开坐标 `com.github.asasa868:DuskMVX:2.3.2`）：2.3.1 的补丁版本（成功码集合冻结与阿拉伯语 RTL 两项 P2 修复，公开 API 零变更）。

**2.3.1**（2026-12-12 发布，公开坐标 `com.github.asasa868:DuskMVX:2.3.1`）：2.3.0 的补丁版本（12 项依赖刷新 + 19 项缺陷修复，公开 API 零变更）。

**2.3.0**（2026-12-12 发布，公开坐标 `com.github.asasa868:DuskMVX:2.3.0`）：新增基于 Media3 的 `com.lzq.dusk.media` 音视频播放套件与基于 CameraX 的 `com.lzq.dusk.camera` 相机套件，并将 `navigation` / `auth` / `media` / `work` / `camera` 五个能力包按功能拆分为子包。用法见[2.3 媒体播放与相机能力](docs/dusk-2.3-media-camera.zh-CN.md)，升级步骤见[2.2 → 2.3 升级指南](docs/dusk-2.3-upgrade-from-2.2.zh-CN.md)，全量 FQCN 对照见[2.2 → 2.3 包结构映射](docs/dusk-2.3-package-mapping.zh-CN.md)。

**2.2.0**（2026-12-12 发布，公开坐标 `com.github.asasa868:DuskMVX:2.2.0`）：新增 Navigation 3 强类型导航与分栏、`dusk://` 深链、H5 一等目的地、后端路由配置与「页面 + 参数」指令、凭据登录与生物识别、系统 Photo Picker 与逐应用语言列表。用法见[2.2 导航、H5、后端路由与认证](docs/dusk-2.2-navigation-auth.zh-CN.md)，升级步骤见[2.1 → 2.2 升级指南](docs/dusk-2.2-upgrade-from-2.1.zh-CN.md)。

- 包名 `com.lzq.dusk.*`，最低系统 API 26。
- 默认装配 14 个内置插件（核心、日志、崩溃、网络、存储、WebView、后台任务、导航、认证、媒体、相机、遥测、推送、调试），不需要 KSP、注解处理器或模块代理；宿主可按需 `replace` / `disable`。
- 全局门面 `Dusk` 不持有 `Activity`、`View` 或客户端实例，可在单元测试中整体替换容器。

## 特性

| 能力域 | 主要内容 |
| --- | --- |
| core | `DuskApplication` 单层应用入口与 `DuskMVX.initialize`；`DuskConfiguration.Builder` 的 `install` / `replace` / `disable`；`InitStage` 两阶段与 `ProcessPolicy`；`Dusk.snapshot()` 脱敏初始化快照；零反射容器 `DuskDI`；不可变状态 + 一次性效果的 `DuskViewModel`；`PageController` / `PageListController`；强类型页面契约 `DuskActivityContract`；`PermissionRequester`、`NetworkMonitor`、可注入 `DuskClock` |
| core · 2.1 | `OfflineFirstResource` 离线优先三策略 + TTL + 单飞刷新；指数退避 `RetryPolicy`；四级优先级的 `FeatureFlags`；`Dusk.toast` 与 `toastEnabled` 闭环 |
| navigation · 2.2 | `DuskRoute` / `DuskNavController` / `DuskNavHost` 强类型返回栈与列表-详情分栏；守卫链、结果回传、零正则深链；`DuskH5Route` 与 JSBridge 互跳；`DuskRouteConfig` 三级合并与「页面 + 参数」指令（`DuskRouteRegistry` / `DuskRoutePayloadDecoder`） |
| auth · 2.2 | `DuskAuth.signIn` 凭据登录与 `DuskBiometric` 生物识别；取消、无凭据、无提供方、锁定与安全更新缺失都映射为结果，不抛异常 |
| compose · 2.2 | `DuskPhotoPicker` 系统选图（不申请存储权限）；`Dusk.setAppLocales` / `Dusk.appLocales` 逐应用语言列表 |
| session · 2.4 | `DuskSession` 与 `DuskCookieJar` 加密 Cookie 会话：Tink AEAD、多域隔离、OkHttp `CookieJar` 与登出清除 |
| push · 2.4 | `DuskPush` / `DuskPushClient` 厂商无关推送抽象、通知渠道、点击路由与通知权限；`PushPlugin` 默认 `DEFERRED` |
| telemetry · 2.4 | `DuskTelemetry` 强类型埋点、Compose 曝光与 JankStats/TTFD 采样；`TelemetryPlugin` 默认 `DEFERRED`，同意控制且 Release 零激活 |
| media · 2.3 | `DuskPlayer` 不可变 `StateFlow` 状态机、复用宿主 `OkHttpClient` 透传请求头、`SimpleCache` 边播边缓（HLS/DASH/MP4）、音频焦点与拔耳机/退后台暂停、统一错误映射、`DuskPlayerSurface`、`DuskMediaSessionService` |
| camera · 2.3 | `DuskCamera` 与 `DuskCameraPreview`（前后摄/闪光/缩放/点击对焦）、拍照录像写 `MediaStore` 含 Exif 方向修正（不申请旧存储权限）、联动 `PermissionRequester`、零 SDK 帧分析 `DuskFrameAnalyzer` |
| update · 2.1 | `DuskUpdate.updater(source)` 与 `DuskUpdater`：查询、OkHttp 下载、SHA-256 / 包名 / `versionCode` 三重校验、FileProvider 安装；宿主声明 `REQUEST_INSTALL_PACKAGES` |
| work · 2.1 | `WorkPlugin` 与 `DuskWork`：断点续传下载、离线写队列（幂等键去重、指数退避、恢复网络重放）、前台服务进度通知；WorkManager 按需初始化 |
| network | 组合式 `DuskNetwork` 与 `DuskNetwork.Builder`；信封声明 `DuskEnvelopeFields`；结果分类 `Success` / `ApiFailure` / `NetworkFailure` / `SerializationFailure`；kotlinx.serialization；`DuskSseClient`、`DuskWebSocketClient`、`DuskFileTransfer`、并发单飞刷新的 `DuskTokenAuthenticator` |
| storage | `KeyValueStore` 契约；`DataStoreKeyValueStore`；基于 Google Tink AEAD 的 `EncryptedKeyValueStore`；Room 经 `DuskStorageRuntime` 注册，Release 强制禁止主线程查询；实例首次取用时才创建 |
| compose | `DuskComposeActivity` 与全局浮层宿主 `DuskOverlayHost`；`Dusk.snackbar` / `dialog` / `showLoading` 统一投递，`Dusk.toast` 提供系统 Toast 兜底（无浮层订阅者时 `Dusk.snackbar` 自动降级）；`DuskAppTheme`；主题模式与逐应用语言走 `Dusk.themeMode` / `Dusk.setLocale`；`DuskScreenHost` 统一生命周期收集、效果消费与曝光去重 |
| webview | `DuskSafeWebView`（Compose `AndroidView` 承载）；`DuskWebViewPolicy` 默认拒绝混合内容、SSL 错误一律取消、关闭本地文件访问；`DuskJsBridge`；渲染进程崩溃恢复与 `DuskCustomTabs` 兜底 |
| debug · 2.4/2.11 | `DuskDebug` 诊断快照、抓包与本地数据读取，旧 `DuskDebugPanel`，以及 2.11 的只读[运行观测面板](docs/dusk-2.11-runtime-observation.zh-CN.md)；Release 保留 ABI 且零激活 |
| `dusk-ui`（独立制品） | 默认中性主题、Compose Foundation 自绘通用组件、七个页面模板、整套皮肤、结构化令牌与双格式导出、固定环境预览与显式玻璃主题；见 [dusk-ui 文档](docs/ui/README.md) |
| testing | 纯 Kotlin 测试基座 `DuskTestHarness`，按用例隔离容器、依赖、网络、存储、WebView 与浮层事件源；`FakeKeyValueStore`、`FakeNetworkMonitor`、`FakePermissionRequester`、`FakeDuskClock`、`DuskEventRecorder` |

使用 2.11.5 源码调试时，按 [dusk-ui 文档](docs/ui/README.md)、[暮光阅读示范](docs/showcase/wanandroid/README.md)、[验证与截图](docs/ui/verification.md)、[2.10 → 2.11 升级](docs/dusk-2.11-upgrade-from-2.10.zh-CN.md)与[2.11 操作与排障](docs/dusk-2.11-operations.zh-CN.md)核对示例入口与宿主边界。每次升级都应核对对应版本的运行依赖和权限清单；公开版本清单见 [2.11 清单](docs/dusk-2.11-compliance.json)。未发布的 2.12.0 源码候选另见[升级说明](docs/dusk-2.12-upgrade-from-2.11.zh-CN.md)和[候选合规清单](docs/dusk-2.12-compliance.json)。

## 接入

### 环境要求

| 项 | 值 |
| --- | --- |
| JDK | 21（运行 Gradle 与 Robolectric 测试） |
| 字节码目标 | JVM 17 |
| Gradle | 9.9.4 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin / Compose Compiler | 2.5.0 |
| KSP | 2.3.15（宿主自用，框架本身不需要） |
| 编译平台 | Android 37.2（Build Tools 37.0.0） |
| 最低系统 | API 26 |
| 目标系统 | API 37 |

### 仓库与依赖

`settings.gradle.kts` 保留 Google、Maven Central 与 JitPack 仓库：

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

同时使用主库和界面库时，在应用模块声明聚合坐标即可。

```kotlin
dependencies {
    implementation("com.github.asasa868:DuskMVX:2.11.5")
}
```

仅需主库时改用 `com.github.asasa868.DuskMVX:dusk:2.11.5`。选择 `com.github.asasa868.DuskMVX:ui:2.11.5` 会自动引入同版主库。聚合入口提供 POM 和空 JAR，下载独立 AAR 时请使用模块坐标。

### Application

继承 `DuskApplication` 即装载全部内置插件，不写任何 `install` 也能运行：

<!-- snippet:begin id=recipe.zero-config source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/StartupRecipes.kt -->
```kotlin
/** 零配置启动：不覆写任何插件，全部内置能力直接使用安全默认值。 */
class MinimalDuskApplication : DuskApplication()
```
<!-- snippet:end id=recipe.zero-config -->

需要增量定制时只覆写关心的插件，其余保留默认值：

<!-- snippet:begin id=recipe.incremental-override source=examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt -->
```kotlin
override fun configureDusk(builder: DuskConfiguration.Builder) {
    builder.apply {
        install(CorePlugin) { debug = BuildConfig.DEBUG }
        install(LoggingPlugin) {
            enabled = BuildConfig.DEBUG
            globalTag = "WanAndroid"
            minLevel = LogLevel.DEBUG
            file { enabled = false; saveDays = 7 }
        }
        install(CrashPlugin) { enabled = !BuildConfig.DEBUG }
        // 推送默认 DEFERRED：示例同样在 onCreate 中激活；激活前不注册任何通道。
        install(PushPlugin) {
            enabled = true
            autoRouteClicks = true
        }
        // 埋点默认 DEFERRED：示例在 onCreate 中显式激活；同意前不发送任何事件或掉帧数据。
        install(TelemetryPlugin) {
            enabled = true
            consent = false
            jankStatsEnabled = true
            sinks.add(DuskAnalyticsSink { event -> TelemetryDemo.record(event) })
        }
        install(NetworkPlugin) {
            envelopeFields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg", data = "data")
            successCodes = setOf(0)
            allowNullData = true
            logLevel = if (BuildConfig.DEBUG) DuskNetworkLogLevel.BASIC else DuskNetworkLogLevel.NONE
            clientProvider = { buildHttpClient() }
        }
        // 2.2 导航：深链、H5 白名单、后端路由配置与页面注册表都在安装期冻结。
        installWanNavigation(this@WanApplication)
        // Storage / WebView 不覆写：保留框架安全默认值，演示「默认全装 + 宿主增量覆盖」。
    }
}
```
<!-- snippet:end id=recipe.incremental-override -->

既有的 `Application` 不必改继承关系，在 `onCreate` 中调用 `DuskMVX.initialize(this)` 即可；该入口幂等且线程安全。已用 `androidx.startup` 组织初始化顺序的工程，见[快速入门](docs/dusk-2.0-quick-start.zh-CN.md#2-与-app-startup-协作)。

### 第一个页面

页面继承 `DuskComposeActivity`，内容写在 `content()` 里，全局提示通过 `Dusk` 门面投递给基类托管的浮层宿主：

<!-- snippet:begin id=migration.activity source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/ConsumerActivity.kt -->
```kotlin
/** 页面内容由 Compose 描述，全局提示通过 `Dusk.snackbar` 投递给基类托管的浮层宿主。 */
@Composable
override fun content() {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(text = "DuskMVX 2.0 单坐标迁移样例")
        Button(onClick = { Dusk.snackbar("已通过单坐标解析 2.0") }) {
            Text(text = "全局提示")
        }
    }
}
```
<!-- snippet:end id=migration.activity -->

页面跳转使用 `Dusk.to(contract, input)` / `Dusk.offAll` / `Dusk.back` 与 `DuskActivityContract` 的强类型输入输出，不依赖 `Intent` 手工编解码；主题与语言见 `Dusk.setThemeMode` / `Dusk.setLocale`。

## 能力目录

| 能力 | 入口类 | 文档或示例 |
| --- | --- | --- |
| 应用初始化与插件装配 | `DuskApplication`、`DuskMVX`、`DuskConfiguration`、`DuskPlugin` | [快速入门 §1](docs/dusk-2.0-quick-start.zh-CN.md#1-零配置最小启动) |
| 依赖注入 | `Dusk.put` / `lazyPut` / `factory` / `find`、`DuskDI` | [快速入门 §5](docs/dusk-2.0-quick-start.zh-CN.md#5-轻量-duskdi-平滑迁移到-hilt) |
| 页面状态与任务 | `DuskViewModel`、`PageController`、`PageListController` | [快速入门 §4](docs/dusk-2.0-quick-start.zh-CN.md#4-单飞刷新与进程死亡恢复)、[暮光阅读](examples/wanandroid/) |
| 多 Activity 与全局 UI | `DuskActivityContract`、`DuskComposeActivity`、`DuskOverlayHost` | [暮光阅读](examples/wanandroid/) |
| 主题与语言 | `Dusk.themeMode`、`Dusk.setLocale`、`Dusk.setAppLocales`、`DuskAppTheme` | [暮光阅读](examples/wanandroid/)、[2.2 导航与认证 §8](docs/dusk-2.2-navigation-auth.zh-CN.md#8-逐应用语言) |
| 网络与响应信封 | `DuskNetwork`、`DuskEnvelopeFields`、`DuskHttpResult` | [暮光阅读](examples/wanandroid/) |
| SSE / WebSocket / 文件传输 | `DuskSseClient`、`DuskWebSocketClient`、`DuskFileTransfer` | [暮光阅读](examples/wanandroid/) |
| 401 刷新协调 | `DuskTokenAuthenticator` | [暮光阅读](examples/wanandroid/) |
| 键值与加密存储 | `KeyValueStore`、`DataStoreKeyValueStore`、`EncryptedKeyValueStore` | [暮光阅读](examples/wanandroid/) |
| Room | `DuskStorageRuntime.roomBuilder` / `configureRoom` | [暮光阅读](examples/wanandroid/) |
| WebView | `DuskSafeWebView`、`DuskWebViewPolicy`、`DuskJsBridge` | [暮光阅读](examples/wanandroid/) |
| 权限与网络状态 | `PermissionRequester`、`NetworkMonitor`、`Dusk.isConnected` | [暮光阅读](examples/wanandroid/) |
| 离线优先与重试 | `OfflineFirstResource`、`RetryPolicy` | [2.1 离线优先 §1–2](docs/dusk-2.1-offline-first.zh-CN.md#1-离线优先资源-offlinefirstresource) |
| 功能开关 | `FeatureFlags`、`FeatureFlagStore`、`KeyValueStoreFeatureFlagStore` | [2.1 离线优先 §3](docs/dusk-2.1-offline-first.zh-CN.md#3-功能开关-featureflags) |
| 应用内更新 | `DuskUpdate`、`DuskUpdater`、`DuskUpdateSource` | [2.1 离线优先 §4](docs/dusk-2.1-offline-first.zh-CN.md#4-应用内更新) |
| 后台下载与离线队列 | `DuskWork`、`WorkPlugin`、`DuskOperationHandler` | [2.1 离线优先 §5](docs/dusk-2.1-offline-first.zh-CN.md#5-后台任务-comlzqduskwork) |
| 系统 Toast 兜底 | `Dusk.toast`、`CorePlugin.toastEnabled` | [README 特性](#特性)、[2.1 离线优先 §3](docs/dusk-2.1-offline-first.zh-CN.md#3-功能开关-featureflags) |
| 导航与分栏 | `DuskRoute`、`DuskNavController`、`DuskNavHost`、`DuskNavGuard` | [2.2 导航与认证 §1–2](docs/dusk-2.2-navigation-auth.zh-CN.md#1-路由与返回栈) |
| H5 一等目的地 | `DuskH5Route`、`DuskH5Destination` | [2.2 导航与认证 §3](docs/dusk-2.2-navigation-auth.zh-CN.md#3-h5-一等目的地) |
| 后端路由与页面指令 | `DuskRouteConfigSource`、`DuskRouteConfig`、`DuskRoutePayload`、`DuskRouteRegistry` | [2.2 导航与认证 §4–5](docs/dusk-2.2-navigation-auth.zh-CN.md#4-后端下发路由与深链规则) |
| 认证与生物识别 | `DuskAuth`、`DuskBiometric`、`AuthPlugin` | [2.2 导航与认证 §6](docs/dusk-2.2-navigation-auth.zh-CN.md#6-认证) |
| 系统选图 | `DuskPhotoPicker`、`DuskMediaType` | [2.2 导航与认证 §7](docs/dusk-2.2-navigation-auth.zh-CN.md#7-系统-photo-picker) |
| 音视频播放（2.3） | `DuskMedia`、`DuskPlayer`、`DuskPlayerSurface`、`MediaPlugin` | [2.3 媒体与相机 §1](docs/dusk-2.3-media-camera.zh-CN.md#1-媒体播放comlzqduskmedia) |
| 后台播放会话（2.3） | `DuskMediaSessionService` | [2.3 媒体与相机 §1.6](docs/dusk-2.3-media-camera.zh-CN.md#16-后台播放与-mediasession-服务) |
| 相机与帧分析 SPI（2.3） | `DuskCameraProvider`、`DuskCamera`、`DuskCameraPreview`、`DuskFrameAnalyzer`、`CameraPlugin` | [2.3 媒体与相机 §2](docs/dusk-2.3-media-camera.zh-CN.md#2-相机能力comlzqduskcamera) |
| 测试基座 | `DuskTestHarness`、`DuskEventRecorder` 与各 `Fake*` | [快速入门 §7](docs/dusk-2.0-quick-start.zh-CN.md#7-junit-4--junit-5-测试基座) |

## 示例应用

[暮光阅读](examples/wanandroid/)是仓库内完整的业务消费者工程，接入玩安卓全部 53 个开放接口：五个一级页面覆盖推荐、体系、公众号、导航与个人中心，支持登录会话、服务端收藏、待办、消息、搜索与 WebView 原文阅读；会话写入 Tink 加密存储，列表与设置在进程重启后恢复。

它同时是 2.0 配方的可执行来源：单层 `DuskApplication`、`DuskComposeActivity` 与自适应 Compose 布局、`DuskNetwork` 执行接口、Coil 3 复用宿主 `OkHttpClient`、`DuskSafeWebView` 阅读页与 JUnit 4/5 测试基座。

示例默认从 JitPack 解析 `com.github.asasa868:DuskMVX:2.11.5`。联调仓库源码时，在下面的命令末尾加 `-PduskPublicCoordinate=`。

```bash
bash gradlew -p examples/wanandroid \
  :core:verifyPublishedCoordinate :core:testDebugUnitTest :ui-modules:testDebugUnitTest \
  :app:assembleDebug :app:assembleRelease
```

详见[暮光阅读 README](examples/wanandroid/README.md)。

2.10.0 起，阅读业务与 96 张暮光视觉基线由 `examples/wanandroid/ui-modules` 内部模块承载，`dusk-ui` 不再发布 `com.lzq.dusk.ui.modules`。非阅读通用组件消费夹具位于 `scripts/fixtures/consumer-ui-core`，只经复合构建消费当前工作树的 `:dusk-ui` 与传递 `:dusk`，并锁定中性默认、显式玻璃与 RTL 大字号截图。2.11.0 新增第二个非阅读消费夹具 `scripts/fixtures/consumer-ui-studio`，覆盖整套皮肤、双格式令牌 golden 与 16 张 Windows 视觉截图，不依赖阅读业务。

晨读模板位于 [examples/starter](examples/starter/README.md)，自带同源 `ui-modules` 业务副本，演示游客/账号、收藏、历史、搜索、消息、设置与整页替换；复制模板并设置 `duskVersion` 即可独立解析公开坐标。

## 验证与发布门禁

持续集成在每次推送与拉取请求上执行以下任务：

| 任务 | 内容 |
| --- | --- |
| library | `:dusk` / `:dusk-ui` Debug 单测、Lint、Release 组装、包边界、ABI 基线与 `buildSrc` 单测；`consumer-ui-core` 与 `consumer-ui-studio` 的 Linux 编译、非视觉单测和当前源码依赖校验；Release 单测、设计令牌导出/校验、运行观测宿主；候选制品 Maven/JitPack 两形态校验；UI 边界、脚本单测、文档同源与翻译校验 |
| ui-core-windows | Windows 上运行 `consumer-ui-core` 8 张与 `consumer-ui-studio` 16 张，共 24 张严格逐像素截图验证，并保存视觉证据 |
| examples | 暮光阅读公开聚合坐标与源码依赖身份校验；`:core`、`:app`、`:ui-modules` 单测；Debug/Release 组装与 Debug androidTest 编译；核对 96 张视觉基线并上传报告 |
| starter | 晨读模板 `starterCheck`、Release 组装，校验 `GatewayTest` / `ReplacementTest` 的非空与零跳过、零失败 |
| consumer | 把当前 `PUBLISH_VERSION` 发布到 `mavenLocal`，`consumer-2.0`、`consumer-2.1` 执行单测、Debug、R8 Release、单坐标、POM 依赖树、消费者混淆规则与 R8 裁剪取证 |

当期门禁与历史夹具分开看：`consumer-2.0`、`consumer-2.1` 是当前源码兼容门禁；`consumer-2.4`、`consumer-2.5` 由 `release.yml` 作为当前候选门禁执行；`consumer-2.2`、`consumer-2.3` 当前未被工作流直接运行；`consumer-2.6`、`consumer-2.7` 的 `verify.sh` 分别绑定 `2.6.*`、`2.8.*`，属于限版本历史演练。

当前公开版本 2.11.5 的候选清单记录 2827 项测试，设备门禁按 136 条清单执行；后续候选数字会变化，不在 README 复制明细，复验以 [2.11.5 发布与验证记录](docs/release.md#2115--2026-12-29) 与[发布执行手册](docs/release.md) 为准。

发布走受控工作流：先完成候选制品、设备回归与外部消费验证，经 `release` 环境人工审核后才创建同提交标签，并校验 JitPack 聚合依赖及两个模块的 `.pom` / `.aar` / `-sources.jar` 可下载，随后创建 GitHub Release。发布步骤与渠道记录见[发布执行手册](docs/release.md)。

## 构建与工具链

在本机运行 Gradle 使用 JDK 21，产物仍以 JVM 17 为目标；Gradle Wrapper 启用 SHA-256 校验。常用命令：

```bash
# 框架：单测、Lint、组装、包边界与接口基线
bash gradlew :dusk:testDebugUnitTest :dusk:lintDebug :dusk:assembleRelease \
  :dusk:verifyPackageBoundaries :dusk:duskApiCheck :buildSrc:test

# UI 边界检查、文档代码块与真实源码同源校验、脚本单测
python3 scripts/check_ui_boundaries.py
python3 scripts/doc_snippets.py --check
python3 -m unittest discover -s scripts/tests -p 'test_*.py'

# 非阅读 UI 核心消费夹具：编译、单测、截图与当前源码依赖身份
bash gradlew -p scripts/fixtures/consumer-ui-core \
  assembleDebug testDebugUnitTest verifyCurrentSourceDependency
```

`dusk/api/dusk.api` 是二进制接口基线；CI 只检查，不自动更新。确认公开契约变更符合预期后，用 `:dusk:duskApiUpdate` 更新并随变更审查提交。

Android 17（`targetSdk >= 37`）对局域网访问增加运行时权限，仅访问公网的应用不受影响；需要局域网能力的宿主自行声明并按功能请求 `ACCESS_LOCAL_NETWORK`，框架与示例不会合并注入该权限。跨版本单测不等于已验证所有厂商系统与真实网络环境。

## 文档索引

| 文档 | 内容 |
| --- | --- |
| [并发与线程安全契约](docs/concurrency.zh-CN.md) | 线程注解约定、各能力线程规则、配置冻结边界、回调线程、并发测试矩阵与多进程边界 |
| [dusk-ui 界面库文档](docs/ui/README.md) | 默认中性主题、Foundation 自绘组件、整套皮肤、结构化令牌与双格式导出、固定预览、显式玻璃主题与验证 |
| [2.10 → 2.11 升级指南](docs/dusk-2.11-upgrade-from-2.10.zh-CN.md) | 整套皮肤、结构化令牌与导出、固定预览、运行观测面板、Release 零激活与 API/BCV 变化 |
| [2.11 运行观测面板](docs/dusk-2.11-runtime-observation.zh-CN.md) | 性能/告警、缓存、本地数据、后台/进程四区、只读刷新、会话遮罩与启用层级 |
| [2.11 操作与排障](docs/dusk-2.11-operations.zh-CN.md) | 令牌与 golden 校验、双平台消费证据、发布门禁与排障 |
| [多进程边界与存储隔离](docs/multi-process.zh-CN.md) | 进程识别、默认 DataStore/Cookie 路径隔离、密钥集隔离、跨进程共享方案与未支持项 |
| [暮光阅读示范](docs/showcase/wanandroid/README.md) | 示例侧 `WanTheme`/`WanTwilightTheme`、显式玻璃、阅读业务内部模块与 96 张视觉基线 |
| [2.9 → 2.10 迁移指南](docs/dusk-2.10-upgrade-from-2.9.zh-CN.md) | 阅读业务移除、默认组件改版、玻璃 opt-in、Widget 颜色与 API/BCV 变化 |
| [2.9 玻璃材质与暮光阅读界面](docs/dusk-2.9-ui.zh-CN.md) | 共享材质、排版、交互动效与低版本降级 |
| [2.8 窗口、输入与本地化](docs/dusk-2.8-adaptation.zh-CN.md) | 窗口断点、列表详情、折叠屏、输入方式、字号、本地化与 Android 17/18 复核边界 |
| [2.8 媒体与系统体验](docs/dusk-2.8-media.zh-CN.md) | 图片加载与画廊、播放控件、扫码、通知、Glance 小组件与快捷方式 |
| [2.12 候选依赖与隐私合规清单](docs/dusk-2.12-compliance.json) | 未发布源码候选的运行依赖、许可证、公告和宿主权限基线 |
| [2.11 依赖与隐私合规清单](docs/dusk-2.11-compliance.json) | 运行依赖、许可证、公告和宿主权限基线 |
| [2.10 依赖与隐私合规清单](docs/dusk-2.10-compliance.json) | 历史版本运行依赖、许可证、公告和宿主权限基线 |
| [2.8 依赖与隐私合规清单](docs/dusk-2.8-compliance.json) | 历史版本运行依赖、许可证、公告和宿主权限基线 |
| [2.7 → 2.8 升级指南](docs/dusk-2.8-upgrade-from-2.7.zh-CN.md) | 旧宿主坐标升级、系统适配与媒体接入边界 |
| [2.7 业务模块接入与替换](docs/dusk-2.7-modules.zh-CN.md) | 账号、消息、收藏、历史、搜索与设置页面的接入和替换 |
| [2.7 晨读模板](docs/dusk-2.7-starter.zh-CN.md) | 从登录到离线阅读的启动模板与整页替换 |
| [2.7 线上问题定位与诊断](docs/dusk-2.7-operations.zh-CN.md) | 性能面板、灰度分流、脱敏诊断包与定位配方 |
| [2.7 运行依赖与权限复核](docs/dusk-2.7-compliance.zh-CN.md) | 每版维护依赖公告、许可证与权限清单 |
| [2.6 → 2.7 升级指南](docs/dusk-2.7-upgrade-from-2.6.zh-CN.md) | 保留原页面与依赖入口、验证 2.7.0 公开坐标与回退 |
| [2.6 可靠性与启动预算](docs/dusk-2.6-reliability.zh-CN.md) | 崩溃恢复、主线程告警与冷启动基准 |
| [2.6 进阶界面组件](docs/dusk-2.6-ui.zh-CN.md) | 表单校验、品牌主题、无障碍与截图回归 |
| [2.5 → 2.6 升级指南](docs/dusk-2.6-upgrade-from-2.5.zh-CN.md) | 保留原依赖入口、验证升级与回退 |
| [2.5 界面组件与页面模板](docs/dusk-2.5-ui.zh-CN.md) | 主题、组件、七个页面模板与示例 |
| [2.4 → 2.5 升级指南](docs/dusk-2.5-upgrade-from-2.4.zh-CN.md) | 聚合入口、模块选择、兼容范围与回退 |
| [2.4 工程配方与基准](docs/dusk-2.4-recipes.zh-CN.md) | Baseline Profile + Macrobenchmark 模板、MMKV `KeyValueStore` 基准与 16 KB 结论、Hilt `@IntoSet` 示范、定位/分享/支付 `DEFERRED` 插件模板、Bugly/Crashlytics 与推送适配器配方（2.4.0 已发布） |
| [2.4 运行时能力](docs/dusk-2.4-runtime-capabilities.zh-CN.md) | 加密 Cookie 会话、通知渠道、通用文件分享、域名容灾、图片压缩与 EXIF、埋点、推送与调试的安全约定与用法（2.4.0 已发布） |
| [2.3 → 2.4 升级指南](docs/dusk-2.4-upgrade-from-2.3.zh-CN.md) | 新增可选接入项、清单合并注意点、Cookie 会话迁移、容灾默认行为、同意时机、适配器注册与回退 2.3.2 步骤（2.4.0 已发布） |
| [2.3 媒体播放与相机能力](docs/dusk-2.3-media-camera.zh-CN.md) | `DuskPlayer` 状态机/缓存/请求头/音频焦点/MediaSession/`DuskPlayerSurface`、`DuskCamera` 预览/MediaStore 拍照录像/Exif/权限/零 SDK 帧分析 SPI（2.3.2 已发布） |
| [2.2 → 2.3 升级指南](docs/dusk-2.3-upgrade-from-2.2.zh-CN.md) | 源码级不兼容说明、14 条 Media3/CameraX 新增依赖、清单合并项、回退 2.2.0 步骤与验收清单（2.3.2 已发布） |
| [2.2 → 2.3 包结构映射](docs/dusk-2.3-package-mapping.zh-CN.md) | 五大能力包拆分功能子包的 119 条类型与 6 条顶层函数 FQCN 全量对照表（2.3.2 已发布） |
| [2.2 导航、H5、后端路由与认证](docs/dusk-2.2-navigation-auth.zh-CN.md) | 强类型路由与分栏、守卫链与结果回传、深链、H5 一等目的地与 JSBridge 互跳、后端路由配置三级合并、页面指令与解码逃生口、凭据登录与生物识别、Photo Picker、逐应用语言（2.2.0 已发布） |
| [2.1 → 2.2 升级指南](docs/dusk-2.2-upgrade-from-2.1.zh-CN.md) | 新增依赖与包、公开 API 清单、行为变化、回退 2.1.0 步骤与验收清单（2.2.0 已发布） |
| [2.1 离线优先、应用内更新与后台任务](docs/dusk-2.1-offline-first.zh-CN.md) | `OfflineFirstResource` 三策略、`RetryPolicy`、`FeatureFlags`、`DuskUpdate` / `DuskUpdater`、`DuskWork` 下载与离线队列、WorkManager 按需初始化 |
| [2.0 → 2.1 升级指南](docs/dusk-2.1-upgrade-from-2.0.zh-CN.md) | 新增能力、行为变化、包结构重排全量对照表、POM 新增依赖、WorkManager 迁移与回退 2.0.0 |
| [2.0 快速入门](docs/dusk-2.0-quick-start.zh-CN.md) | 零配置启动、App Startup 协作、Coil 3、单飞刷新、进程恢复、DuskDI 与 JUnit 4/5 测试基座 |
| [1.7 → 2.0 迁移对照表](docs/dusk-2.0-migration-from-1.7.zh-CN.md) | 按模块逐项列出 1.x 用法、2.0 用法与差异原因 |
| [从 2.0 回退到 1.7.0](docs/dusk-2.0-rollback-to-1.7.zh-CN.md) | 坐标切换、依赖与 API 回退、残留清理与回退后验证 |
| [接入路径与能力目录](docs/integration.md) | 新项目、既有项目与升级三种接入路径，已验证边界 |
| [发布执行手册](docs/release.md) | 前置条件、候选校验、发布步骤、发布后校验与回退 |
| [变更日志](CHANGELOG.md) | 2.0.0 的能力、移除项与发布门禁 |
| [版本演进策略](docs/versioning-strategy.md) | 2.x 版本规则、兼容承诺与 1.x 冻结维护说明 |

## 1.x 说明

1.x 已封版于 `1.7.0`，公开坐标为 `com.github.asasa868:DuskMVX:1.7.0`，模块注册需要同一坐标的 `ksp` 分类器；该分支由 `release/1.x` 冻结维护，只接受严重缺陷与安全修复，1.8 / 1.9 不再发布。2.0 与 1.x 包名不同、API 不兼容，但可在同一进程内共存以便逐项替换；升级按[迁移对照表](docs/dusk-2.0-migration-from-1.7.zh-CN.md)执行，暂时回退见[回退指南](docs/dusk-2.0-rollback-to-1.7.zh-CN.md)。

## 问题反馈

发现问题请在 [GitHub Issues](https://github.com/asasa868/DuskMVX/issues) 提交，尽量附上 DuskMVX 版本、Gradle / AGP / Kotlin / JDK 版本、Android API 级别与最小复现。安全问题请使用仓库 Security Advisories 的私密报告入口，不要在公开 Issue 中披露细节。
