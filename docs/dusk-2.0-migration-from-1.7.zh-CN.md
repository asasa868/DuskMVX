# DuskMVX 1.7 → 2.0 逐项迁移对照表

> **适用版本**：公开 `1.7.0`（`com.github.asasa868:DuskMVX:1.7.0`）升级到 2.0 单制品 `com.github.asasa868:DuskMVX:2.0.0`（本仓库 `PUBLISH_VERSION=2.0.0`，命名空间 `com.lzq.dusk`）。
> **迁移方式**：1.x 已封版于 `1.7.0` 并由 `release/1.x` 冻结维护，负责人已确认豁免 1.8 / 1.9 过渡窗口，因此 2.0 是**破坏性大版本**：没有兼容壳，按下表逐项替换。
> **同源保证**：本文所有 2.0 代码块都通过 `snippet:begin source=...` 绑定到仓库内真实可编译源码；
> 迁移示例就是外部消费夹具 `scripts/fixtures/consumer-2.0`，它只声明一条 `com.github.asasa868:DuskMVX:2.0.0` 依赖，
> 由 `python3 scripts/doc_snippets.py --check` 在持续集成中校验 0 漂移。1.x 代码块仅以行内代码出现，不再作为可执行示例。

## 0. 迁移前检查清单

1. 记录当前 1.7.0 依赖坐标、`ksp` 分类器与自定义 `DawnNetWork` / `DawnRoom` / 页面基类清单，作为回退依据。
2. 确认代码中不再需要 1.x 的 XML 布局、Fragment 与 ViewBinding 页面；2.0 不提供对应基类。
3. 确认宿主自己声明的 `RxJava 3`、`EventBus`、`Gson`、`MultiDex` 用法有替代方案（协程、单向流、kotlinx.serialization、`minSdk 26` 无需 MultiDex）。
4. 按本文顺序迁移：坐标 → 应用入口 → 核心页面 → 网络 → 存储 → Compose/浮层 → WebView → 工具类 → 测试。
5. 每一节迁移完成后运行宿主自己的单测与 R8 Release，最后执行[迁移验证清单](#12-迁移验证清单)。

## 1. 坐标、包名与构建脚本

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 发布坐标 | `implementation("com.github.asasa868:DuskMVX:1.7.0")` | `implementation("com.github.asasa868:DuskMVX:2.0.0")` | 仓库级坐标不变，只变版本号；2.0 全程只发布唯一制品 `:dusk`，不再有模块坐标与 BOM |
| 注解处理 | `ksp("com.github.asasa868:DuskMVX:1.7.0:ksp")` | 无需任何 KSP 依赖 | 删除 `:auto-service-ksp`、`@AutoService` 与 `ServiceLoader` 模块发现，改由 `DuskPlugin` 注册 |
| 包名 | `com.lzq.dawn.*` | `com.lzq.dusk.*` | 与 1.x 彻底隔离，允许迁移期同进程短时共存、逐项替换 |
| 最低系统 | `minSdk 26` | `minSdk 26` | 沿用既有 API 26 验证基线，不抬升系统要求 |
| 编译工具 | AGP 9.x + Kotlin 2.x | 同左（本仓库验证 JDK 21 / Gradle 9.9.2 / AGP 9.5.3 / Kotlin 2.4.21） | 2.0 未引入新的构建插件；Compose 编译器随 Kotlin 插件提供 |

迁移后的依赖只有一行（夹具 `build.gradle.kts` 的真实写法）：

<!-- snippet:begin id=migration.coordinate source=scripts/fixtures/consumer-2.0/build.gradle.kts -->
```kotlin
val duskCoordinate = "com.github.asasa868:DuskMVX:${providers.gradleProperty("duskVersion").get()}"
```
<!-- snippet:end id=migration.coordinate -->

## 2. 应用入口与插件初始化

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 应用基类 | `MultiDexApplication` → `RootApplication` → `BaseApplication` 三层叠层 | 单层 `DuskApplication`（直接继承 `Application`） | 取消三层套娃；`minSdk 26` 下 MultiDex 纯冗余 |
| 初始化入口 | `DawnBridge.init(application, isDebug)` | `DuskApplication` 自动初始化，或显式 `DuskMVX.initialize(context)` | 去除 674 行全局静态桥与隐式 `FileProvider` 抢跑，初始化幂等且可重置 |
| 模块装配 | `ModuleApplicationProxy` + `BaseApplicationLifecycle` + `@AutoService` + `ksp` 分类器 | `DuskConfiguration.Builder.install / replace / disable`，宿主实现 `DuskPlugin` | 编译期确定的插件注册表取代运行时 `ServiceLoader`，与 Hilt 无冲突 |
| 配置粒度 | 全局开关 + 子类覆写 | 「默认全装 + 宿主优先」：不写 `install` 即全部安全默认值，只覆写关心的插件 | 降低接入成本，同时保留 `autoInstallDefaults = false` 全手动模式 |
| 初始化时机 | 首次 `DawnBridge.init` 立即执行全部初始化 | `InitStage` 两阶段 + `ProcessPolicy`；插件默认在启动阶段安装，声明为 `DEFERRED` 的隐私敏感插件由宿主调用 `Dusk.activateDeferred()` 激活 | 隐私敏感能力可推迟到合规时机再初始化，冷启动零重 I/O |
| 快照诊断 | 无统一入口 | `Dusk.snapshot()` 返回脱敏快照（含 `PluginSource` 与 `durationMs`） | 初始化过程可观测、可在测试中断言 |

<!-- snippet:begin id=migration.application source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/ConsumerApplication.kt -->
```kotlin
/**
 * 只覆盖日志插件，Core / Crash / Network / Storage / WebView 全部沿用默认值。
 *
 * 1.x 的 `RootApplication`、`BaseApplication` 与 `DawnBridge.init` 已全部移除。
 */
override fun configureDusk(builder: DuskConfiguration.Builder) {
    builder.apply {
        install(LoggingPlugin) {
            enabled = false
            globalTag = "DuskConsumer"
            minLevel = LogLevel.INFO
        }
    }
}
```
<!-- snippet:end id=migration.application -->

## 3. 核心与页面模型（core）

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 页面基类 | `BaseRootActivity` / `BaseMvvmActivity` / `BaseMviActivity`（XML + ViewBinding） | `DuskComposeActivity`（单层 `ComponentActivity`） | 彻底 Compose-first；不引入 `AppCompat`、`Fragment` 或 `ViewBinding` |
| Fragment 基类 | `BaseRootFragment` / `BaseMvvmFragment` / `BaseMviFragment` | 已移除，页面改用 Compose 与多 Activity | 2.0 一等支持纯 Compose 多 Activity，Fragment 不再是推荐单元 |
| 页面模型 | `BaseMvvmViewModel` / `BaseMviViewModel` + `MutableLiveData` | `DuskViewModel<S, E>`：不可变状态 + 一次性效果 | 单一数据源与单向数据流；一次性效果零重放 |
| 状态容器 | `BaseViewState` + 可变全局 `Result` | 不可变 `data class` 状态 + `StateFlow` | 去除可变全局单例与跨模型全局锁竞争 |
| 跨页通信 | `EventBus` | `Dusk.to` / `Dusk.offAll` / `Dusk.back` + `DuskActivityContract<I, O>` + SSOT 刷新 | 强类型契约与结果回传，禁止回退到 EventBus |
| 列表与任务 | `PageListController` + `RefreshPolicy` | `PageController` / `PageListController`：`refresh` / `loadMore` / `retry` 返回 `Job`，并发策略由宿主作用域编排 | 移除 `RefreshPolicy` 枚举；取消由 `SupervisorJob` 作用域传播，过期结果不得写回 |
| 依赖注入 | 手写单例 / `DawnBridge` 全局对象 | `Dusk.put` / `lazyPut` / `factory` / `find`；底层 `DuskDI` 零反射容器 | 可替换容器让全局门面 100% 可单测；大团队可绕过改用 Hilt |
| 权限与网络状态 | `PermissionRequester` / `NetworkUtils` | `PermissionRequester` / `NetworkMonitor` + `Dusk.isConnected` | 统一协程契约与 `NetworkCapabilities` 流 |
| 进程恢复 | 无统一方案 | `DuskViewModel(..., savedStateHandle, stateSerializer)` + `saveState()` | 编译期序列化写入 `SavedStateHandle`，超限返回 `false` 而非静默截断 |

<!-- snippet:begin id=migration.facade-di source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/SessionRepository.kt -->
```kotlin
/** 用 Dusk 门面装配依赖：`put` 立即注册，`find` 取出，测试可整体替换容器。 */
fun installSessionBindings(store: KeyValueStore) {
    Dusk.put<KeyValueStore>(store)
    Dusk.put(SessionRepository::class, SessionRepository(Dusk.find<KeyValueStore>()))
}
```
<!-- snippet:end id=migration.facade-di -->

## 4. 网络（network）

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 客户端入口 | 继承 `DawnNetWork<T>` 并覆写 `getBaseUrl` / `isDebug` / `addInterceptor` | 组合式 `DuskNetwork` + `DuskNetwork.Builder`；`DuskNetworkRuntime.network()` 读取插件冻结配置 | 组合优于继承；客户端按需创建，冷启动零连接池 |
| 结果类型 | `DawnHttpResult<T>`（成功/失败两态） | `DuskHttpResult<T>`：`Success` / `ApiFailure` / `NetworkFailure` / `SerializationFailure` / 兼容 `Failure` | 失败必须显式分类，业务失败不伪装成成功空值 |
| 信封字段 | `IResponseCode` + `IResponseEnvelopeParser` + `DawnConverterFactory` | `DuskEnvelopeFields(code, message, data)` + `successCodes` + `allowNullData` | 字段名由宿主声明，避免未知字段被忽略后误判成功 |
| JSON | Gson 适配器（反射） | `kotlinx.serialization`（编译期生成） | 去除 Gson 强绑与反射链路断层，保留非空与默认参数语义 |
| SSE / WebSocket | `SseClient` / `WebSocketClient` + `SseConfig` / `WebSocketConfig` | `DuskSseClient` / `DuskWebSocketClient`（`Flow` 冷流与生命周期关闭） | 统一协程与 `Flow` 语义，取消即取消在途连接 |
| 下载上传 | 回调式工具方法 | `DuskFileTransfer` 前景 `Flow` | 进度与取消走结构化并发 |
| 401 刷新 | 宿主自行串行化 | `DuskTokenAuthenticator`（并发单飞刷新协调器） | 并发请求只触发一次刷新，避免令牌风暴 |
| 错误处理 | `DawnErrorHandler` / `IErrorHandler` | `NetworkPlugin { errorHandler = ... }` + 调用点显式结果分支 | 全局处理器只做观测，错误仍在调用点显式处理，不被吞掉 |

<!-- snippet:begin id=migration.network-serialization source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/ArticleGateway.kt -->
```kotlin
/**
 * 用组合式客户端执行一次信封请求。
 *
 * 客户端在首次访问时创建，冷启动不会建立连接池；Gson 反射适配器已被 kotlinx.serialization 取代。
 */
suspend fun loadArticle(url: String): DuskHttpResult<Article> {
    val request = Request.Builder().url(url).build()
    return DuskNetworkRuntime.network().execute(request, Article.serializer())
}
```
<!-- snippet:end id=migration.network-serialization -->

图片加载统一使用 Coil 3，并复用同一个已冻结的 `OkHttpClient`；1.x 的 Glide / Coil 2.7 配方不再需要：

<!-- snippet:begin id=migration.coil3 source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/CoilSample.kt -->
```kotlin
/** Coil 3 复用网络插件冻结的客户端；迁移时只替换图片加载器工厂，不重建网络栈。 */
fun duskImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components { add(OkHttpNetworkFetcherFactory(callFactory = { DuskNetworkRuntime.network().client })) }
    .crossfade(true)
    .build()
```
<!-- snippet:end id=migration.coil3 -->

## 5. 存储（storage）

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 键值存储 | `SharedPreferences` / 宿主自封装 | `KeyValueStore` 契约 + `DataStoreKeyValueStore`（DataStore Preferences） | 协程与 `Flow` 原生，替换实现不影响调用方 |
| 加密存储 | `EncryptedSharedPreferences`（Google 已弃用）/ 自研 | `EncryptedKeyValueStore`（Google Tink AEAD，关联数据绑定键名） | 使用受支持的加密原语；密文搬运到其他键必然解密失败 |
| Cookie 会话 | `PersistentCookieJar` + 明文偏好 | `EncryptedKeyValueStore` 实现 OkHttp `CookieJar` | 会话令牌加密落盘，不引入明文 Cookie 文件 |
| Room | `DawnRoom` 注册表 + `DatabaseConfig` | `DuskStorageRuntime.roomBuilder` / `configureRoom` + `DuskRoomFactory` | 统一 Release 安全守卫、日志模式与 `SQLiteDriver` 扩展点 |
| 主线程查询 | 全局开关 | 仅调试构建 + 插件显式允许 | Release 强制禁止主线程查询 |
| 文件路径 | `SDCardUtils` 外置路径 | `ScopedStorageUriHelper` + `Uri` | 遵守 Scoped Storage，不再访问外置卡绝对路径 |
| 冷启动 I/O | 初始化即打开数据库/偏好 | `Storage` 插件只冻结策略，实例首次取用时才创建 | 冷启动零重 I/O，`storeCreations` 可直接断言 |

<!-- snippet:begin id=migration.storage-tink source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/ConsumerApplication.kt -->
```kotlin
// DataStore 提供明文键值存储，Tink 装饰器负责加解密；二者都由 Storage 插件按需创建。
val plainStore = DuskStorageRuntime.keyValueStore(this)
val encryptedStore = EncryptedKeyValueStore(
    delegate = plainStore,
    keysetHandle = DuskTink.openAndroidKeyset(this, "consumer_session"),
)
runBlocking { encryptedStore.write("session", "demo-token") }
```
<!-- snippet:end id=migration.storage-tink -->

## 6. Compose 与全局 UI

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 页面内容 | XML 布局 + ViewBinding + `getLayoutId()` | `DuskComposeActivity.content()` 内的 `@Composable` | 布局即代码，去掉 XML 与绑定类 |
| 全局提示 | `ToastUtils` / `ShapeLoadingDialog` / 自定义 Dialog | `Dusk.snackbar` / `Dusk.toast` / `Dusk.dialog` / `Dusk.showLoading` / `Dusk.dismissLoading` | 统一投递给当前页面 `DuskOverlayHost`；`Dusk.toast` 走系统 Toast，作为无浮层订阅者时的兜底，不持有视图句柄 |
| 浮层宿主 | 无统一宿主 | `DuskOverlayHost`（`DuskComposeActivity` 默认包裹，也可显式挂载） | 无 `Activity`/`View` 强引用泄漏，跨窗体不崩溃 |
| 主题与语言 | 手动重建 Activity | `Dusk.themeMode` / `Dusk.setThemeMode` / `Dusk.localeTag` / `Dusk.setLocale` | 底层接官方逐应用语言 API，不篡改全局 `DisplayMetrics` |
| 多 Activity | 显式 `Intent` + `onActivityResult` | `Dusk.to(contract, input)` / `Dusk.offAll` / `Dusk.back` | 强类型输入输出契约，结果回传不丢类型 |
| 启动画面 | 自定义 Splash Activity | `DuskComposeActivity.isReadyForContent()` / `onSplashScreenDismissed()` | 首帧预绘制门闩，不依赖 AppCompat 资源 |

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

非 `DuskComposeActivity` 的页面也可以显式挂载浮层宿主：

<!-- snippet:begin id=migration.overlay-host source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/Screens.kt -->
```kotlin
/** 非 `DuskComposeActivity` 的页面显式挂载浮层宿主，弹窗与提示条同样不持有视图句柄。 */
@Composable
fun OverlayScreen() {
    DuskOverlayHost {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Button(onClick = { Dusk.showLoading("加载中") }) { Text("显示加载") }
        }
    }
}
```
<!-- snippet:end id=migration.overlay-host -->

## 7. WebView

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 承载方式 | 宿主手写 `WebView` + `WebViewClient`（1.x 目录为空占位） | `DuskSafeWebView`（Compose `AndroidView` 承载） | 组合式 API，离开组合立即停止加载并销毁视图 |
| 安全策略 | 宿主自行组合 | `DuskWebViewPolicy` + `DuskWebViewSettings`：默认拒绝混合内容、SSL 错误一律取消、关闭本地文件访问 | 安全默认值冻结，宿主只需显式放开必要项 |
| JS 桥 | `addJavascriptInterface` 字符串约定 | `DuskJsBridge` 类型化接口 | 方法名与参数类型可校验，混淆规则由框架提供 |
| 崩溃恢复 | 无 | 渲染进程崩溃回调 + 代际键重建 | 崩溃不掉进程，页面可自愈 |
| 外部浏览器 | 宿主自建 | `DuskCustomTabs` 兜底 | 统一 Custom Tabs 行为与降级路径 |
| 初始化 | 启动即初始化 Chromium | `WebView` 插件懒注册，首次进入界面才初始化内核 | 冷启动不初始化 Chromium 内核 |

<!-- snippet:begin id=migration.webview source=scripts/fixtures/consumer-2.0/src/main/java/com/example/dusk/consumer2/Screens.kt -->
```kotlin
/** 安全 WebView：安全策略、崩溃自愈与加载回调由框架统一托管。 */
@Composable
fun ArticleReader(url: String) {
    DuskSafeWebView(
        url = url,
        modifier = Modifier.fillMaxSize(),
        onPageError = { reason -> Dusk.snackbar(reason) },
    )
}
```
<!-- snippet:end id=migration.webview -->

## 8. 工具类（utils）

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 日志 | `LogUtils` + 全局开关注册表 | `LoggingPlugin`（`globalTag` / `minLevel` / 文件策略） | 插件配置可冻结、可断言，Release 可整体关闭 |
| 网络状态 | `NetworkUtils` / `NetworkChangedReceiver`（`NetworkInfo`，API 29 起废弃） | `NetworkMonitor`（`NetworkCapabilities` `Flow`）+ `Dusk.isConnected` | 使用未废弃 API，订阅随生命周期释放 |
| 线程与任务 | `ThreadUtils` / `SimpleTask` 回调线程池 | `DuskDispatchers` + 结构化并发 | 协程取消传播，避免回调线程池泄漏 |
| 时间 | `TimeUtils`（依赖系统时钟） | `DuskClock`（可注入 `FakeDuskClock`） | 时钟可注入，测试无需 sleep |
| 崩溃 | `CrashUtils`（静态捕获，破坏三方崩溃链） | `CrashPlugin`（可链式、Release 可控） | 不抢占三方崩溃处理器，异常链完整 |
| 语言 | `LanguageUtils`（非官方方案） | `Dusk.setLocale(tag)` | 接官方逐应用语言 API |
| 设备与 ROM | `PhoneUtils` / `RomUtils` / `DeviceUtils` 设备指纹 | 已移除，宿主按需自建 | 触及 Android 14–17 隐私红线与权限限制 |
| 反射 | `ReflectUtils` | 已移除 | 核心零反射，改用 `reified` + `KClass` |
| Shell | `ShellUtils` | 已移除 | 静默后台操作与权限红线 |
| 文件 | `FileUtils` / `FileIOUtils` / `SDCardUtils` | `ScopedStorageUriHelper` + 标准 `java.io` / `okio` | Scoped Storage 合规，框架不再内置大而全文件工具 |
| JSON | `GsonUtils` | `kotlinx.serialization`（`Json` / `JsonObject`） | 编译期序列化，无反射 |
| 通知 | `NotificationUtils` / `ChannelConfig` | 未随 2.0 交付，宿主使用平台 `NotificationChannel` API 自建 | 通知渠道与业务强相关，避免框架内置固定渠道 |
| 加解密/编码 | `DawnBridge` 字节工具 | 标准库 `java.util.Base64` / `MessageDigest` + `DuskTink` | 去除全局静态桥的隐式空指针与难测风险 |

## 9. 测试（testing）

`com.lzq.dusk.testing` 是纯 Kotlin 实现，随同一制品发布：生产 POM 不携带 `junit`、`kotlinx-coroutines-test`、Robolectric 等测试库依赖，宿主未引用该包时 R8 会整包裁掉（外部消费夹具实测 `mapping.txt` 中 0 条）。

| 项目 | 1.7.0 用法 | 2.0 用法 | 差异原因 |
| --- | --- | --- | --- |
| 测试隔离 | 手工重置全局状态，用例间易串台 | `DuskTestHarness`：每条用例前后重置容器、DI、网络、存储、WebView 与浮层事件源 | 全局门面 100% 可测，测试互不影响 |
| 假实现 | 宿主自建 | `FakeKeyValueStore` / `FakeNetworkMonitor` / `FakePermissionRequester` / `FakeDuskClock` | 纯 Kotlin 假件，不依赖 Mock 框架 |
| 事件断言 | 无 | `DuskEventRecorder` + `harness.snackbars/dialogs/loadingStates` | 提示、弹窗与加载态可直接断言 |
| JUnit 集成 | 无统一模板 | JUnit 4 `DuskTestRule` / JUnit 5 `DuskTestExtension`（见[快速入门](dusk-2.0-quick-start.zh-CN.md#7-junit-4--junit-5-测试基座)） | 两种测试栈都可用同一基座 |

<!-- snippet:begin id=migration.test-harness source=scripts/fixtures/consumer-2.0/src/test/java/com/example/dusk/consumer2/MigrationSampleTest.kt -->
```kotlin
/** 每条用例前后隔离全局容器、依赖、网络、存储与浮层事件源。 */
@Test
fun testHarnessIsolatesGlobalFacade() {
    Dusk.put("value")
    assertEquals("value", Dusk.find<String>())

    harness.reset()
    assertNull(Dusk.findOrNull<String>())

    Dusk.snackbar("迁移样例")
    assertEquals("迁移样例", harness.snackbars.snapshot().single().message)
}
```
<!-- snippet:end id=migration.test-harness -->

## 10. 依赖与混淆

2.0 的生产 POM 由 `:dusk:verifyCandidate` 守住以下红线，迁移时宿主也不需要再为框架补规则：

- 禁止出现 `rxjava3` / `rxandroid` / `eventbus` / `multidex` / `gson` / `appcompat` / `fragment` / `viewbinding` / `auto-service` / `symbol-processing-api`。
- 禁止出现任何测试库：`junit` / `kotlinx-coroutines-test` / `robolectric` / `mockwebserver`。
- 禁止任何商业或厂商闭源 SDK（Coil、Glide、HMS、Firebase、友盟、Bugly、MMKV 等）。
- 消费者混淆规则由 AAR 自带：只保留 `DuskPlugin` 实现契约；`kotlinx.serialization`、`@JavascriptInterface` 与 Room 规则由各自官方制品提供。
- 外部消费夹具的 `proguard-rules.pro` 不含任何指令，R8 Release 仍构建通过，证明消费者无需新增规则。

R8 裁剪实测（夹具 Release，`isMinifyEnabled = true`）：

| 观察项 | 结果 |
| --- | --- |
| `mapping.txt` 中 `com.lzq.dusk.testing` 条目 | 0 |
| `usage.txt` 中被移除的 `DuskTestHarness` | 出现（已裁剪） |
| 未引用能力 `DuskSseClient` / `DuskWebSocketClient` / `DuskCustomTabs` | 全部裁剪 |
| 已使用的 `com.lzq.dusk.Dusk` 门面 | 被 R8 内联进调用方后移除，映射里只剩 `R8$$REMOVED$$CLASS` 标记，不作为对照 |
| 映射到真实类名的 `com.lzq.dusk.` 框架类（裁剪报告可信的对照项） | 保留 63 个 |

## 11. 硬砍清单与替代路径

| 1.x 能力 | 2.0 状态 | 替代路径 |
| --- | --- | --- |
| `DawnBridge` 全局静态桥 | 删除 | `Dusk.*` 门面 + 可替换 `DuskContainer` |
| `RootApplication` / `BaseApplication` / `BaseApplicationLifecycle` | 删除 | 单层 `DuskApplication` + `DuskPlugin` |
| `ModuleApplicationProxy` / `@AutoService` / `:auto-service-ksp` / `ksp` 分类器 | 删除 | `DuskConfiguration.Builder` 显式安装 |
| XML 与 Fragment 页面基类、`BaseRepository` | 删除 | `DuskComposeActivity` + `DuskViewModel` + 普通仓库类 |
| `EventBus` | 删除 | `Flow` / `SharedFlow` + SSOT |
| `Gson` 强绑定 | 删除 | `kotlinx.serialization` |
| `RxJava 3` / `MultiDex` | 删除 | 协程 / `minSdk 26` |
| `AppCompat` / `ViewBinding` | 删除 | Compose + 官方 Activity 原语 |
| 过时工具（`ThreadUtils` / `ReflectUtils` / `ShellUtils` / `SDCardUtils` / `PhoneUtils` / `RomUtils` / `LanguageUtils` / `GsonUtils` / `NetworkUtils` / `CrashUtils`） | 删除 | 见第 8 节逐项替代 |

## 12. 迁移验证清单

1. 宿主 Debug 与 R8 Release 均构建通过，且 `proguard-rules.pro` 未新增框架规则。
2. 宿主运行 `:app:dependencies` 或等价命令，确认只有一条 `com.github.asasa868:DuskMVX` 依赖，且无 `-ksp` 分类器。
3. 宿主单元测试覆盖：应用初始化快照、信封解析的四种结果分类、加密存储读写、页面状态恢复与浮层事件。
4. 在 API 26 与 API 34 设备上各跑一次关键链路（启动、登录、列表、WebView 阅读）。
5. 用 `DuskTestHarness` 隔离每条用例；确认 Release `mapping.txt` 中没有 `com.lzq.dusk.testing`。
6. 文档与示例以仓库内 `scripts/fixtures/consumer-2.0` 与 `examples/wanandroid` 为准；两者都由持续集成构建。
7. 若迁移受阻需要回退，按[回退 1.7.0 指南](dusk-2.0-rollback-to-1.7.zh-CN.md)执行。
