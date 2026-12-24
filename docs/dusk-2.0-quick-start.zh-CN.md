# DuskMVX 2.0 快速入门与迁移配方

> **适用版本**：2.0 单一制品，公开坐标 `com.github.asasa868:DuskMVX:2.0.0`（JitPack），命名空间 `com.lzq.dusk`。2.1 开发期示例通过 `includeBuild` 消费仓库内 `:dusk`；填回 `duskPublicCoordinate` 公开坐标即切回公开制品。本文所有代码块都同源绑定到仓库内可编译文件。

## 0. 依赖只有一处开关

2.0 只有一个制品，公开坐标 `com.github.asasa868:DuskMVX:2.0.0` 与 1.x 共用仓库级坐标，只变版本号；移除的是 `DawnBridge`、`ksp` 分类器、子模块坐标与插件别名。示例的唯一切换点在 `examples/wanandroid/gradle.properties`：

- `duskPublicCoordinate=com.github.asasa868:DuskMVX:2.0.0`（示例默认值）：示例消费固定公开制品，复合构建自动停用；仓库的持续集成验证的就是这一模式。
- 留空 `duskPublicCoordinate=`：`settings.gradle.kts` 用 `includeBuild("../..")` 把替换坐标换成 `:dusk` 工程，改框架代码立即生效，供修改框架代码时使用。

`duskLocalCoordinate=io.github.asasa868:dusk-local:2.0.0` 只是示例本地复合构建的替换坐标，仅出现在 `settings.gradle.kts` 的 `includeBuild` 替换里，任何仓库都不提供这个制品；宿主接入请直接使用公开坐标。

两个模块都只声明 `duskCoordinate = duskPublicCoordinate.ifBlank { duskLocalCoordinate }`，因此切回本地只需要清空这一行；`:core:verifyPublishedCoordinate` 会校验当前模式解析到的依赖身份。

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

## 6. 从 1.x 升级

1.x 已封版于 1.7.0，与 2.0 不兼容且没有兼容壳；两者包名不同，可以在同一进程内共存并逐项替换。坐标、应用入口、页面模型、网络、存储、Compose、WebView、工具类与测试的逐项映射见[1.7 → 2.0 迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)，暂时回退见[回退 1.7.0 指南](dusk-2.0-rollback-to-1.7.zh-CN.md)。

## 7. JUnit 4 / JUnit 5 测试基座

每条用例独立持有 `DuskTestHarness`，结束后释放容器、网络、存储、WebView、导航运行时、已登记的能力运行时（相机、媒体）与浮层记录；相机与媒体运行时在安装时登记到内核重置表，未安装时重置为空操作。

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

## 8. 验证范围

- 示例 `:core` 单元测试覆盖信封解析、存储迁移、会话过期、分页并发、进程恢复与上述配方；`:dusk` 的单测、Lint、包边界与接口基线在持续集成执行。
- 示例默认的公开坐标模式由持续集成验证；改框架代码时把 `duskPublicCoordinate` 留空切到复合构建，该模式不在持续集成覆盖范围内，切换后先运行 `:core:verifyPublishedCoordinate` 与一次 Debug 构建确认依赖身份。
- Android 17（API 37.2）设备回归由发布工作流在持续集成上执行。
- API 26 是最低声明版本，但未在所有系统版本与厂商 ROM 上做完整设备回归，跨版本单测不能替代真实设备验证。

迁移与回退入口：[1.7 → 2.0 逐项迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)｜[从 2.0 回退到 1.7.0](dusk-2.0-rollback-to-1.7.zh-CN.md)｜外部消费夹具 `scripts/fixtures/consumer-2.0`。
