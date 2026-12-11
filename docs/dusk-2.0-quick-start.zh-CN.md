# DuskMVX 2.0 快速入门与迁移配方

> **适用范围**：`io.github.asasa868:dusk-local:2.0.0-rc01`（2.0 单一制品，命名空间 `com.lzq.dusk`）。`2.0.0-rc01` **尚未发布**；示例默认通过复合构建直接引用仓库内 `:dusk`，发布后只改一个坐标开关。本文所有代码块都同源绑定到仓库内可编译文件。

## 0. 依赖只有一处开关

2.0 只有一个制品，1.x 的 `com.github.asasa868:DuskMVX`、`DawnBridge`、KSP 分类器与插件别名全部移除。示例的唯一切换点在 `examples/wanandroid/gradle.properties`：

- `duskPublicCoordinate=` 留空：`settings.gradle.kts` 用 `includeBuild("../..")` 把本地坐标替换为 `:dusk` 工程，改框架代码立即生效。
- 填入公开坐标（M5 发布后为 `io.github.asasa868:dusk-local:2.0.0-rc01`）：示例改为消费固定公开制品，复合构建自动停用。

两个模块都只声明 `duskCoordinate = duskPublicCoordinate.ifBlank { duskLocalCoordinate }`，因此切回本地只需要清空这一行；`:core:verifyPublishedCoordinate` 会分别校验两种模式解析到的真实依赖身份。

## 1. 零配置最小启动

继承 `DuskApplication` 即装载全部内置插件（Core、Logging、Crash、Network、Storage、WebView）的安全默认值；不写任何 `install` 也能跑。

<!-- snippet:begin id=recipe.zero-config source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/StartupRecipes.kt -->
```kotlin
/** 零配置启动：不覆写任何插件，全部内置能力直接使用安全默认值。 */
class MinimalDuskApplication : DuskApplication()
```
<!-- snippet:end id=recipe.zero-config -->

需要增量覆盖时只覆写关心的插件，其余默认值保持不变，暮光阅读宿主即为此形态：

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
        install(NetworkPlugin) {
            envelopeFields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg", data = "data")
            successCodes = setOf(0)
            allowNullData = true
            logLevel = if (BuildConfig.DEBUG) DuskNetworkLogLevel.BASIC else DuskNetworkLogLevel.NONE
            clientProvider = { buildHttpClient() }
        }
        // Storage / WebView 不覆写：保留框架安全默认值，演示「默认全装 + 宿主增量覆盖」。
    }
}
```
<!-- snippet:end id=recipe.incremental-override -->

## 2. 与 App Startup 协作

既有工程已经用 `androidx.startup` 组织初始化顺序时，不继承 `DuskApplication`，改为一个 `Initializer` 把框架初始化排进依赖图。`DuskMVX.initialize` 幂等且线程安全，重复调用只会返回同一份脱敏快照。

<!-- snippet:begin id=recipe.app-startup source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/StartupRecipes.kt -->
```kotlin
/**
 * App Startup 协作：把框架初始化排进统一依赖图。
 *
 * 使用本类时宿主应继承普通 `Application`，避免与 [DuskApplication] 的默认初始化重复；
 * 即使重复调用，`DuskMVX.initialize` 也会直接返回同一份脱敏快照。
 */
class DuskStartupInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        DuskMVX.initialize(context.applicationContext as Application)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
```
<!-- snippet:end id=recipe.app-startup -->

## 3. Coil 3 复用宿主网络客户端

图片请求继承 `DuskNetwork` 已冻结的 `OkHttpClient`：认证头、Cookie、超时与连接池都和接口请求一致。示例宿主直接实现 `SingletonImageLoader.Factory`：

<!-- snippet:begin id=recipe.coil-host-reuse source=examples/wanandroid/app/src/debug/java/com/example/duskmvx/wanandroid/recipes/CoilRecipe.kt -->
```kotlin
/** 复用网络插件冻结的客户端，图片请求不再另建连接池或丢失会话。 */
fun duskImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(OkHttpNetworkFetcherFactory(callFactory = { DuskNetworkRuntime.network().client }))
    }
    .build()
```
<!-- snippet:end id=recipe.coil-host-reuse -->

## 4. 单飞刷新与进程死亡恢复

并发刷新共享同一次在途请求，失败或取消后自动释放；`scope` 必须带 `SupervisorJob`（`viewModelScope` 默认如此），一次失败不会取消整页。

<!-- snippet:begin id=recipe.single-flight source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/SingleFlightRecipe.kt -->
```kotlin
/**
 * 单飞刷新：并发调用只触发一次 [refresh]，结束后允许下一次重试。
 *
 * [scope] 必须带 `SupervisorJob`（`viewModelScope` 默认如此），一次刷新失败不会取消整页。
 */
class SingleFlightRefresher(private val refresh: suspend () -> String) {
    private val mutex = Mutex()
    private var inFlight: Deferred<String>? = null

    /** 加入当前在途刷新；没有在途请求时以 [scope] 启动一次。 */
    suspend fun run(scope: CoroutineScope): String {
        val job = mutex.withLock {
            inFlight?.takeIf { it.isActive } ?: scope.async {
                try {
                    refresh()
                } finally {
                    mutex.withLock { inFlight = null }
                }
            }.also { inFlight = it }
        }
        return job.await()
    }
}
```
<!-- snippet:end id=recipe.single-flight -->

页面状态用编译期序列化写入 `SavedStateHandle`；重建后同一个模型直接恢复，超过 64 KB 时 `saveState` 返回 `false` 而不是静默截断。

<!-- snippet:begin id=recipe.process-restore source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/ProcessRestoreRecipe.kt -->
```kotlin
/** 需要跨进程死亡保留的最小状态。 */
@Serializable
data class EditorState(val draft: String = "", val page: Int = 0)

/** 每次编辑后写快照；超过框架字节上限时 `saveState` 返回 false，界面可提示草稿过长。 */
class EditorModel(handle: SavedStateHandle) : DuskViewModel<EditorState, String>(
    initialState = EditorState(),
    savedStateHandle = handle,
    stateSerializer = EditorState.serializer(),
) {
    /** 更新草稿并立即落盘。 */
    fun edit(text: String): Boolean {
        updateState { it.copy(draft = text) }
        return saveState()
    }
}
```
<!-- snippet:end id=recipe.process-restore -->

## 5. 轻量 DuskDI 平滑迁移到 Hilt

业务类只依赖接口与构造函数，DuskDI 只负责装配；迁移 Hilt 时构造函数不变，只把装配注解换掉。

<!-- snippet:begin id=recipe.di-to-hilt source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/DuskDiMigrationRecipe.kt -->
```kotlin
/** DuskDI 装配：构造函数注入，注册一行完成；迁移 Hilt 时业务类无需改动。 */
fun installSessionBindings(store: TokenStore) {
    Dusk.put(TokenStore::class, store)
    Dusk.put(SessionRepository::class, SessionRepository(store))
}
```
<!-- snippet:end id=recipe.di-to-hilt -->

<!-- snippet:compile-fail reason="Hilt 需要宿主自行引入 dagger/hilt 依赖与注解处理器，示例工程不携带该依赖" -->
```kotlin
@HiltViewModel
class SessionViewModel @Inject constructor(
    private val repository: SessionRepository,
) : ViewModel()
```
<!-- The following fence is intentionally unbound and compile-fail-exempt. -->

## 6. 从 1.x 迁移对照

| 1.x | 2.0 | 迁移要点 |
| --- | --- | --- |
| `DawnBridge.init` / `DawnApplication` | `DuskApplication` + `Dusk` 门面 | 只覆写需要调整的插件，其余保留默认值 |
| `PageController` 独立使用 | `DuskViewModel` + 组合式 `PageController` | 状态、效果、任务与进程恢复在同一个模型内 |
| `PageListController` / `RefreshPolicy` | 统一 `FeedState` + 最新获胜/忽略/并行策略 | 取消后在写回前调用 `ensureActive()` |
| `DawnNetWork` / `IResponseCode` | `DuskNetwork` + `DuskEnvelopeFields` | 信封字段、成功码与空数据由宿主配置 |
| `PersistentCookieJar` / SharedPreferences | `KeyValueStore` + `EncryptedKeyValueStore`（Tink） | Cookie 与会话走加密存储，设置/历史走 DataStore |
| Gson 适配器 | kotlinx.serialization | 动态行用 `JsonObject`，模型用 `@Serializable` |
| `DawnWebView` | `DuskSafeWebView` / `DuskWebViews` | 安全策略、加载回调、字号与图片开关由策略统一控制 |
| ViewBinding 页面 | `DuskComposeActivity` + `DuskOverlayHost` | 全局提示走 `Dusk.snackbar` / `dialog` / `loading` |
| `examples/wanandroid/usage` | 已移除 | 可执行用法收敛为唯一示例工程 + 本文配方 |

## 7. JUnit 4 / JUnit 5 测试基座

每条用例独立持有 `DuskTestHarness`，结束后释放容器、网络、存储、WebView 运行时与浮层记录。

<!-- snippet:begin id=recipe.junit4-rule source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/DuskTestRuleRecipe.kt -->
```kotlin
/** JUnit 4：每条用例独立基座，结束后释放容器、网络、存储与浮层记录。 */
class DuskTestRule(val harness: DuskTestHarness = DuskTestHarness()) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            try {
                base.evaluate()
            } finally {
                harness.close()
            }
        }
    }
}
```
<!-- snippet:end id=recipe.junit4-rule -->

<!-- snippet:begin id=recipe.junit5-extension source=examples/wanandroid/core/src/test/java/com/example/duskmvx/wanandroid/core/recipes/DuskTestRuleRecipe.kt -->
```kotlin
/** JUnit 5：按用例唯一标识持有基座，前置重建、后置释放。 */
class DuskTestExtension : BeforeEachCallback, AfterEachCallback {
    private val harnesses = ConcurrentHashMap<String, DuskTestHarness>()

    override fun beforeEach(context: ExtensionContext) {
        harnesses[context.uniqueId] = DuskTestHarness()
    }

    override fun afterEach(context: ExtensionContext) {
        harnesses.remove(context.uniqueId)?.close()
    }
}
```
<!-- snippet:end id=recipe.junit5-extension -->

## 8. 验证范围与已知限制

- 示例 `:core` 单元测试覆盖信封解析、存储迁移、会话过期、分页并发、进程恢复与上述配方；`:dusk` 五条验证命令全绿。
- 示例 Debug 与 R8 Release 均在构建机隔离目录完成，Debug 包在 API 26 / API 34 模拟器执行设备回归。
- `2.0.0-rc01` 尚未发布，公开坐标模式由 `:core:verifyPublishedCoordinate` 做静态身份校验；真正解析公开制品要等 M5 发布。
- API 37 的 CI 回归需要先推送分支并由负责人授权后触发，本地结果不能替代。

迁移与回退入口：[1.7 → 2.0 逐项迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)｜[从 2.0 回退到 1.7.0](dusk-2.0-rollback-to-1.7.zh-CN.md)｜外部消费夹具 `scripts/fixtures/consumer-2.0`。
