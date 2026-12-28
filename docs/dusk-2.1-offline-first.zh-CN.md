# DuskMVX 2.1 离线优先、应用内更新与后台任务

> **适用版本**：2.1（已发布）。制品与 2.0 相同，仍为唯一坐标 `com.github.asasa868:DuskMVX`，命名空间 `com.lzq.dusk`。当前 `PUBLISH_VERSION` 为 `2.1.0`；示例工程默认解析公开 `2.1.0`，本地源码开发时清空 `duskPublicCoordinate` 即回到 `includeBuild` 复合构建。
>
> 本文所有 Kotlin 代码块都同源绑定到可编译的[外部消费夹具](../scripts/fixtures/consumer-2.1/)，由 `python3 scripts/doc_snippets.py --check` 在持续集成中校验；手动修改文档代码块会直接失败。

## 1. 离线优先资源 `OfflineFirstResource`

`OfflineFirstResource<T>` 是单资源加载原语：缓存读写由宿主实现，框架只负责策略选择、TTL 判定、单飞刷新与状态发布。缓存异常不会覆盖已拿到的网络结果，协程取消立即穿透。

### 1.1 三种策略

| 策略 | 缓存未过期 | 缓存过期或不存在 | 网络失败 |
| --- | --- | --- | --- |
| `CACHE_FIRST` | 直接使用缓存，不发起网络请求 | 先发布缓存，再后台刷新 | 保留缓存，错误写入 `error` |
| `NETWORK_FIRST` | 仍请求网络，成功后覆盖缓存 | 请求网络 | 回退缓存，错误写入 `error` |
| `STALE_WHILE_REVALIDATE`（默认） | 立即发布缓存并后台刷新 | 同左 | 保留缓存，错误写入 `error` |

`OfflineState<T>` 暴露 `data`、`source`（`CACHE` / `NETWORK`）、`updatedAtMillis`、`isRefreshing` 与 `error`。`ttlMillis` 默认 5 分钟，由注入的 `DuskClock` 判定，测试可用 `FakeDuskClock` 精确推进时间。

### 1.2 宿主实现缓存边界

框架不绑定任何持久化实现。下面的实现把单条记录整体编码为 JSON 写入 `KeyValueStore`，业务数据与写入时间一起落盘：

<!-- snippet:begin id=offline.cache source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/OfflineArticleRepository.kt -->
```kotlin
/**
 * 用键值存储承载单条离线缓存。
 *
 * 整体编码为 JSON 字符串，读取时还原业务数据与写入时间；读写失败原样抛出，
 * 由 `OfflineFirstResource` 记录到 `error` 而不是吞掉网络结果。
 */
class JsonArticleCache(
    private val store: KeyValueStore,
    private val key: String = "offline.article",
) : OfflineCache<Article> {
    override suspend fun read(): OfflineCacheEntry<Article>? {
        val raw = store.read(key) ?: return null
        val cached = Json.decodeFromString<CachedArticle>(raw)
        return OfflineCacheEntry(cached.data, cached.storedAtMillis)
    }

    override suspend fun write(data: Article, storedAtMillis: Long) {
        store.write(key, Json.encodeToString(CachedArticle(data, storedAtMillis)))
    }
}
```
<!-- snippet:end id=offline.cache -->

### 1.3 无参数形态

不指定策略、TTL 与重试时使用默认值：`STALE_WHILE_REVALIDATE` + 5 分钟 TTL + 默认 `RetryPolicy`。适合「先看到上次内容」的阅读页：

<!-- snippet:begin id=offline.resource source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/OfflineArticleRepository.kt -->
```kotlin
/**
 * 无参形态：默认 `STALE_WHILE_REVALIDATE` + 5 分钟 TTL。
 *
 * 先立即发布缓存，再后台刷新覆盖，适合弱网下「先看到上次内容」的阅读页。
 */
fun articleResource(
    store: KeyValueStore,
    clock: DuskClock,
    fetch: suspend () -> Article,
): OfflineFirstResource<Article> = OfflineFirstResource(
    cache = JsonArticleCache(store),
    fetcher = fetch,
    clock = clock,
)
```
<!-- snippet:end id=offline.resource -->

### 1.4 有参数形态

需要精确控制时显式传入策略、TTL 与重试策略。`ttlMillis` 为负数会在 `OfflineFirstResource` 构造期抛出 `IllegalArgumentException`，`RetryPolicy` 的参数则在它自己的构造期 fail-fast：

<!-- snippet:begin id=offline.policy source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/OfflineArticleRepository.kt -->
```kotlin
/** 有参形态：按业务指定策略、TTL 与重试策略。 */
fun cachedArticleResource(
    store: KeyValueStore,
    clock: DuskClock,
    strategy: OfflineStrategy,
    ttlMillis: Long,
    retryPolicy: RetryPolicy,
    fetch: suspend () -> Article,
): OfflineFirstResource<Article> = OfflineFirstResource(
    cache = JsonArticleCache(store),
    fetcher = fetch,
    strategy = strategy,
    ttlMillis = ttlMillis,
    clock = clock,
    retryPolicy = retryPolicy,
)
```
<!-- snippet:end id=offline.policy -->

### 1.5 订阅状态与刷新

`start` 按策略加载，`refresh` 忽略 TTL 强制请求网络；两者都单飞——并发调用返回同一个进行中的 `Job`，不会重复请求。取消即释放，下一次调用可以重新发起：

<!-- snippet:begin id=offline.observe source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/OfflineArticleRepository.kt -->
```kotlin
/** 订阅状态：首次先出缓存，随后被网络结果覆盖；`source` 指明当前数据来自哪一层。 */
fun CoroutineScope.renderArticle(
    resource: OfflineFirstResource<Article>,
    render: (OfflineState<Article>) -> Unit,
) {
    resource.start(this)
    launch { resource.state.collect(render) }
}
```
<!-- snippet:end id=offline.observe -->

<!-- snippet:begin id=offline.refresh source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/OfflineArticleRepository.kt -->
```kotlin
/** 用户下拉刷新：忽略 TTL 直接请求网络，已有进行中的任务会被复用而不是重复请求。 */
fun refreshArticle(resource: OfflineFirstResource<Article>, scope: CoroutineScope) {
    resource.refresh(scope)
}
```
<!-- snippet:end id=offline.refresh -->

## 2. 重试策略 `RetryPolicy`

`RetryPolicy` 只回答「失败后是否重试、重试前等多久」，不感知网络与业务语义：

- 退避时长按 `min(initialDelayMillis * multiplier^(attempt-1), maxDelayMillis)` 计算，再叠加 `±jitterRatio` 抖动；
- `CancellationException` 永远立即穿透，不参与重试；
- 参数非法（`maxAttempts < 1`、`multiplier < 1`、`jitterRatio` 超出 `0.0..1.0`）在构造期 fail-fast；
- 达到最大次数或 `isRetryable` 返回 `false` 时，原样抛出最后一次失败。

`OfflineFirstResource` 的 `retryPolicy` 参数默认使用 `RetryPolicy()`，也可以单独复用到任意挂起逻辑：

<!-- snippet:begin id=retry.policy source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/OfflineArticleRepository.kt -->
```kotlin
/** 只对网络类异常重试：最多 3 次、500ms 起、指数退避、20% 抖动。 */
val networkRetryPolicy = RetryPolicy(
    maxAttempts = 3,
    initialDelayMillis = 500L,
    maxDelayMillis = 30_000L,
    multiplier = 2.0,
    jitterRatio = 0.2,
    isRetryable = { error -> error is java.io.IOException },
)

/** 直接复用重试策略执行任意挂起逻辑，入参是从 1 开始的尝试序号。 */
suspend fun <T> withRetry(block: suspend (attempt: Int) -> T): T =
    networkRetryPolicy.execute(block)
```
<!-- snippet:end id=retry.policy -->

## 3. 功能开关 `FeatureFlags`

生效值按 **调试覆盖 > 远端 > 本地缓存 > 默认值** 合并，通过 `values: StateFlow<Map<String, String>>` 暴露。远端刷新失败只返回失败结果，不会回退或清空已生效的值；本地缓存由 `storage` 包的 `KeyValueStoreFeatureFlagStore` 承载，`core` 不反向依赖存储实现。

### 3.1 无参数与有参数形态

<!-- snippet:begin id=flags.build source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/FeatureFlagSample.kt -->
```kotlin
/** 无参形态：只有默认值与本地缓存；没有远端来源时 `refresh` 直接视为成功。 */
fun localFeatureFlags(store: KeyValueStore, clock: DuskClock): FeatureFlags = FeatureFlags(
    defaults = mapOf("offline_reading" to "true", "image_mode" to "auto"),
    store = KeyValueStoreFeatureFlagStore(store),
    clock = clock,
)

/** 有参形态：接入远端配置，四层来源按优先级合并。 */
fun remoteFeatureFlags(
    store: KeyValueStore,
    clock: DuskClock,
    defaults: Map<String, String>,
    fetch: suspend () -> Map<String, String>,
): FeatureFlags = FeatureFlags(
    defaults = defaults,
    store = KeyValueStoreFeatureFlagStore(store, key = "consumer21.flags"),
    source = FeatureFlagSource { fetch() },
    clock = clock,
)
```
<!-- snippet:end id=flags.build -->

### 3.2 加载、读取与调试逃生口

`load()` 先读本地缓存再拉远端；需要感知远端失败时直接调用 `refresh(): Result<Unit>`。`override(key, value)` 是调试逃生口：优先级最高，传 `null` 清除覆盖并回落到下层来源。

<!-- snippet:begin id=flags.read source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/FeatureFlagSample.kt -->
```kotlin
/**
 * 启动加载与读取。
 *
 * `load()` 先读本地缓存再拉远端；远端失败只返回失败结果，不会回退已生效值。
 */
suspend fun readFlags(flags: FeatureFlags): Boolean {
    flags.load()
    // 调试面板：覆盖优先级最高，传 null 清除覆盖并回落到远端或缓存。
    flags.override("offline_reading", "false")
    val overridden = flags.boolean("offline_reading", default = true)
    flags.override("offline_reading", null)
    return overridden
}
```
<!-- snippet:end id=flags.read -->

## 4. 应用内更新

更新链路固定为 **查询 → 下载 → 三重校验 → FileProvider 安装**，框架不内置分发渠道，也不自动弹更新对话框。门面 `DuskUpdate.updater(source)` 装配默认 OkHttp 下载器与 `cacheDir/dusk-update` 暂存目录。

### 4.1 更新来源

`DuskUpdateSource` 只负责「查」，不执行下载或安装；无更新时返回 `null`：

<!-- snippet:begin id=update.source source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/UpdateSample.kt -->
```kotlin
/** 无参形态：更新来源返回固定清单；真实项目替换为自有接口，无更新时返回 null。 */
val fixedUpdateSource = DuskUpdateSource { currentVersionCode ->
    if (currentVersionCode >= 2L) {
        null
    } else {
        DuskUpdateInfo(
            versionCode = 2L,
            versionName = "1.1.0",
            apkUrl = "https://example.com/dusk/app-1.1.0.apk",
            sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            sizeBytes = 8_388_608L,
            changelog = "修复离线阅读在弱网下的刷新失败",
        )
    }
}
```
<!-- snippet:end id=update.source -->

### 4.2 查询、下载与安装

两个 `install` 重载都会在调用线程同步重算整包摘要、读取包名和版本，再请求系统安装器。界面协程从 `download` 返回时会恢复原来的调度器，所以示例使用 `kotlinx.coroutines` 的 `withContext(Dispatchers.IO)` 执行安装。取消协程无法保证中断已经开始的同步复验或撤回已发出的安装请求。

<!-- snippet:begin id=update.flow source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/UpdateSample.kt -->
```kotlin
/**
 * 查询 → 下载 → 校验 → 安装。
 *
 * `DuskUpdate.updater` 已装配 OkHttp 下载器与 `cacheDir/dusk-update` 暂存目录；
 * 只有 SHA-256、包名与 versionCode 三重校验都通过，`install` 才会拉起系统安装器。
 * 宿主需在自身清单声明 `REQUEST_INSTALL_PACKAGES` 并引导用户开启「安装未知来源应用」。
 */
suspend fun checkAndInstall(currentVersionCode: Long, onProgress: (Long, Long?) -> Unit) {
    val updater = DuskUpdate.updater(fixedUpdateSource)
    val info = updater.check(currentVersionCode) ?: return
    val apk = updater.download(info, onProgress)
    // 安装前会同步复验整个安装包，切到后台执行。
    withContext(Dispatchers.IO) { updater.install(apk) }
}
```
<!-- snippet:end id=update.flow -->

校验顺序与失败语义：

| 步骤 | 校验内容 | 失败原因 `DuskUpdateError` |
| --- | --- | --- |
| 下载 | 非 2xx、连接中断、写入失败；暂存文件为 `.part` | `DOWNLOAD_FAILED` |
| 大小 | `sizeBytes` 非空时核对实际字节数 | `VERIFICATION_FAILED` |
| 摘要 | SHA-256 必须与 `DuskUpdateInfo.sha256` 一致 | `VERIFICATION_FAILED` |
| 包名 | `PackageManager` 读出的包名必须等于当前应用 | `PACKAGE_MISMATCH` |
| 版本 | 安装包 `versionCode` 不得低于更新信息 | `VERSION_TOO_LOW` |
| 安装 | 系统没有可处理 APK 的应用 | `INSTALLER_MISSING` |

下载失败或取消时只清理本次下载的暂存文件。同一目标的并发下载各自校验，最后一次成功替换的文件保留在目标路径。只有本实例 `download()` 成功并记录过的文件才允许 `install(file)`。

### 4.3 有参数形态：自定义下载器或暂存目录

`DuskUpdater` 的 `downloader` 是必填参数。框架默认实现 `DuskOkHttpUpdateDownloader` 复用网络插件冻结的 `OkHttpClient`（认证、代理与 TLS 配置一致），可用 `clientProvider` 换成宿主自己的客户端：

<!-- snippet:begin id=update.custom source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/UpdateSample.kt -->
```kotlin
/** 有参形态：换下载器或暂存目录时直接构造 `DuskUpdater`，下载器为必填项。 */
fun customUpdater(
    application: Application,
    source: DuskUpdateSource,
    clientProvider: () -> OkHttpClient,
): DuskUpdater = DuskUpdater(
    context = application,
    source = source,
    downloader = DuskOkHttpUpdateDownloader(clientProvider = clientProvider),
    directory = File(application.cacheDir, "dusk-update-manual"),
)
```
<!-- snippet:end id=update.custom -->

默认下载器关闭跨协议重定向：安装包地址由 `DuskUpdater` 强制为 https，https→http 的跳转不跟随并按下载失败处理，同协议重定向照常跟随；请求同样经过网络插件的容灾与调试 Base URL 覆盖。

### 4.4 宿主清单声明

FileProvider 由库清单内置，`authority` 为 `${applicationId}.dusk.update`，暂存路径为 `cache-path` 下的 `dusk-update`，宿主无需自建。安装未知来源应用的权限**必须由宿主自行声明**：

```xml
<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
```

运行时还要引导用户开启「安装未知来源应用」。该权限受 Google Play 政策约束，是否申请由宿主按分发渠道决定。

## 5. 后台任务 `com.lzq.dusk.work`

`work` 能力包提供断点续传下载与离线写队列，基于 `androidx.work:work-runtime-ktx`。它只依赖 `core`、`network` 与 AndroidX，不依赖 `storage` / `compose` / `webview`。

### 5.1 插件装配

`WorkPlugin` 默认随 `STARTUP` 阶段安装，安装动作只冻结配置与宿主上下文，**不创建 `WorkManager`、不建通知渠道、不起线程**：

<!-- snippet:begin id=work.plugin source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/Consumer21Application.kt -->
```kotlin
install(WorkPlugin) {
    notificationChannelId = "consumer21_work"
    notificationChannelName = "离线同步"
    maxDownloadRetries = 2
}
```
<!-- snippet:end id=work.plugin -->

`WorkConfig` 的常用项：

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true` | 关闭后不登记运行时，门面调用抛出 `DuskWorkException` |
| `notificationChannelId` | `dusk_work` | 进度通知渠道标识 |
| `notificationChannelName` | `后台任务` | 渠道名称，展示在系统通知设置页 |
| `smallIcon` | 系统下载图标 | 通知小图标资源 |
| `progressNotificationEnabled` | `true` | 是否把下载进度展示为前台服务通知 |
| `maxDownloadRetries` | `3` | 单个下载首次尝试之后的最大重试次数（0..10） |
| `operationMaxAttempts` | `3` | 单个离线操作的累计尝试次数（1..10） |
| `foregroundServiceType` | `DATA_SYNC` | 前台服务类型，当前只支持数据同步 |
| `clientProvider` | `null` | 下载客户端工厂，为空时复用网络插件的单例客户端 |

### 5.2 WorkManager 按需初始化

2.1 的库清单移除了 `androidx.work.impl.WorkManagerInitializer`，改为首次使用时初始化：未使用后台能力时进程内不会创建任何 `WorkManager` 实例。宿主如需自定义 `Configuration`（例如接入依赖注入的 `WorkerFactory`），让 `Application` 实现 `Configuration.Provider` 并委托 `DuskWork.configuration` 即可，框架的按需初始化会自动让位：

<!-- snippet:begin id=work.provider source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/Consumer21Application.kt -->
```kotlin
/**
 * 宿主自定义 WorkManager 配置。
 *
 * 实现 [Configuration.Provider] 后，框架的按需初始化会自动让位：
 * `DuskWork` 首次使用时直接取用这里返回的配置，不会重复初始化。
 */
override val workManagerConfiguration: Configuration
    get() = Configuration.Builder(DuskWork.configuration)
        // 在这里换掉日志级别、线程池或 WorkerFactory（接入依赖注入时必需）。
        .setMinimumLoggingLevel(Log.INFO)
        .build()
```
<!-- snippet:end id=work.provider -->

实现 `Configuration.Provider` 后，WorkManager 的 Lint 规则还要求宿主清单移除默认的 `androidx.startup` 初始化器，否则 `assembleRelease` 会在 `lintVitalRelease` 失败：

```xml
<provider
    android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup"
    tools:node="remove" />
```

这段会同时停用其他 App Startup 初始化器（如 Emoji2、ProfileInstaller）。如果宿主依赖 App Startup 组织自己的初始化顺序，就不要实现 `Configuration.Provider`，改用框架默认的按需初始化——库清单已经单独移除了 WorkManager 的初始化项。

库清单内置 `DuskWorkInitProvider`（authority `${applicationId}.dusk.work-init`），在 `Application.onCreate` 之前执行：只有宿主未实现 `Configuration.Provider`、WorkManager 尚未初始化且磁盘上已有 WorkManager 数据库（此前使用过后台能力）时，才用框架默认配置初始化 WorkManager，使进程重建后系统拉起 `SystemJobService` 时能拿到实例；从未使用过后台能力时不会创建任何实例。宿主不要自行调用 `WorkManager.initialize`。

Worker 在运行时未就绪时：插件被显式关闭直接失败；尚未初始化（例如进程重建后系统先拉起 Worker）按 WorkManager 退避重试，最多重试 10 次后转为失败。

### 5.3 断点续传下载

下载先落到 `.part` 临时文件，通过 `Range` 请求头续传，完成并通过可选 SHA-256 校验后才写入目标 `content://` 地址；目标地址不会被写入半截内容。失败或取消会删除 `.part` 文件。

无参数形态：

<!-- snippet:begin id=work.download source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/** 无参形态：默认允许计费网络、允许续传、完成后不做摘要校验。 */
fun downloadSimple(url: String, target: Uri): UUID = DuskWork.enqueueDownload(
    DuskDownloadRequest(url = url, target = target),
)
```
<!-- snippet:end id=work.download -->

有参数形态：

<!-- snippet:begin id=work.download-with-params source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/** 有参形态：附加请求头、强制 SHA-256 校验、限定不计费网络并禁用续传。 */
fun downloadWithPolicy(
    url: String,
    target: Uri,
    headers: Map<String, String>,
    sha256: String,
): UUID = DuskWork.enqueueDownload(
    DuskDownloadRequest(
        url = url,
        target = target,
        headers = headers,
        expectedSha256 = sha256,
        allowedOverMetered = false,
        resume = false,
    ),
)
```
<!-- snippet:end id=work.download-with-params -->

`DuskDownloadRequest` 在构造期校验：地址必须是 `http` / `https`、目标地址长度不超过 2048 字符、`Range` 请求头由框架独占、请求头总长度不超过 4096 字符、`expectedSha256` 必须是 64 位十六进制。

续传与目标写入边界：

- 206 响应必须带合法的 `Content-Range`，起始偏移与本地已有长度一致、响应体长度与区间一致，否则判为下载失败并保留 `.part` 供下次续传。
- `file://` 目标先写同目录临时文件再原子替换，失败时原目标不变。
- `content://` 目标写入失败时清空已写入内容，不删除目标，但目标原有内容不会保留；极少数 Provider 不支持截断时可能残留半截内容。

### 5.4 离线写队列

离线操作按幂等键去重（`ExistingWorkPolicy.KEEP`），约束为 `NetworkType.CONNECTED`，进程死亡后由 `WorkManager` 恢复任务。载荷随 `WorkRequest` 的 `Data` 持久化，上限 8 KiB，大对象请落盘后只传引用。处理器抛出或返回 `IllegalArgumentException` 时直接失败，其他业务失败按指数退避重试，直到达到 `operationMaxAttempts`。

先注册幂等处理器：

<!-- snippet:begin id=work.handler source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/**
 * 幂等处理器。
 *
 * 同一幂等键可能因进程死亡或退避重试被执行多次，实现必须可重复执行；
 * 参数错误直接进入 `FAILED`，其他业务失败按退避策略重试至上限。
 */
object FavoriteHandler : DuskOperationHandler {
    const val ID: String = "favorite"

    override suspend fun execute(payload: String): Result<Unit> = runCatching {
        // 真实项目在这里调用收藏接口；payload 为入队时携带的小体积 JSON。
        require(payload.isNotBlank()) { "载荷不得为空" }
    }
}
```
<!-- snippet:end id=work.handler -->

建议在 `Application.onCreate` 中同步注册处理器，继承 `DuskApplication` 时可在 `super.onCreate()` 之后注册。进程恢复后，尚未注册的处理器最多获得 10 次退避重试。注册等待和业务失败共用 WorkManager 持久化的尝试次数，晚注册可能用完业务重试额度，但注册后仍会执行本次调用。

<!-- snippet:begin id=work.register-handler source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/Consumer21Application.kt -->
```kotlin
// 处理器必须在插件安装完成后注册，否则框架无法把队列记录分发给业务。
DuskWork.registerHandler(FavoriteHandler.ID, FavoriteHandler)
```
<!-- snippet:end id=work.register-handler -->

入队的无参数形态：

<!-- snippet:begin id=work.operation source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/** 无参形态：幂等键由业务保证唯一，例如「用户 id + 文章 id + 期望状态」。 */
fun enqueueFavorite(articleId: Long, favorite: Boolean): UUID = DuskWork.enqueueOperation(
    DuskOperationRequest(
        idempotencyKey = "favorite:$articleId:$favorite",
        handlerId = FavoriteHandler.ID,
        payload = """{"articleId":$articleId,"favorite":$favorite}""",
    ),
)
```
<!-- snippet:end id=work.operation -->

入队的有参数形态：

<!-- snippet:begin id=work.operation-with-params source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/** 有参形态：自定义幂等键与处理器，便于多业务共用一个离线队列。 */
fun enqueueOperation(idempotencyKey: String, handlerId: String, payload: String): UUID =
    DuskWork.enqueueOperation(
        DuskOperationRequest(
            idempotencyKey = idempotencyKey,
            handlerId = handlerId,
            payload = payload,
        ),
    )
```
<!-- snippet:end id=work.operation-with-params -->

### 5.5 观察队列与取消

`pendingOperations` 是 `StateFlow<List<DuskPendingOperation>>`，首次访问时创建 `WorkManager` 与观察协程。`enqueueOperation` 保持异步，返回本次新请求的 UUID。`KEEP` 合并时，该 UUID 不对应实际保留的任务。可观察队列，按 `idempotencyKey` 匹配 `ENQUEUED`、`RUNNING` 或 `BLOCKED` 记录，再把该记录的 `id` 交给 `cancel`。队列也保留 `SUCCEEDED`、`FAILED` 和 `CANCELLED` 等终态记录。

<!-- snippet:begin id=work.pending source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/** 观察队列：状态含 `ENQUEUED` / `RUNNING` / `SUCCEEDED` / `FAILED` / `BLOCKED` / `CANCELLED`。 */
fun CoroutineScope.renderPendingOperations(render: (List<DuskPendingOperation>) -> Unit) {
    launch { DuskWork.pendingOperations.collect(render) }
}
```
<!-- snippet:end id=work.pending -->

<!-- snippet:begin id=work.cancel source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/WorkSample.kt -->
```kotlin
/** 取消：下载会先删除半截 `.part` 文件，再真正停止任务。 */
fun cancelWork(id: UUID) {
    DuskWork.cancel(id)
}
```
<!-- snippet:end id=work.cancel -->

### 5.6 前台服务与通知

API 29+ 的长任务通过 `setForeground` 以 `dataSync` 类型执行，`SystemForegroundService` 由 `work-runtime` 自带，库清单已合并 `foregroundServiceType="dataSync"` 并声明 `FOREGROUND_SERVICE` 与 `FOREGROUND_SERVICE_DATA_SYNC` 两个普通权限，宿主无需逐个补齐。每个下载任务各自持有一条进度通知（通知 ID 互不重复，总量未知时自动切为不确定进度），结束时只取消自己的通知；进度刷新最多每 200 毫秒一次，首次与最终完成必定上报；系统拒绝前台服务后不再重复尝试。通知渠道由 `notificationChannelId` / `notificationChannelName` 决定，`progressNotificationEnabled = false` 可关闭前台进度通知。

## 6. 组合方式与注意事项

- 离线阅读推荐组合：`OfflineFirstResource`（`STALE_WHILE_REVALIDATE` + 24h TTL）负责读，`DuskWork.enqueueOperation` 负责写；写操作先本地乐观更新，恢复网络后由处理器回放。
- `OfflineFirstResource` 只做单资源缓存，分页仍用 `PageListController`；两者可以共存，但不要让分页控制器再去写同一份缓存。
- 功能开关的远端来源失败不会清空已生效值，但 `load()` 中本地缓存读取失败会原样抛出，宿主应决定是否阻断启动。
- 应用内更新不自动弹窗；是否提示、是否强制更新由宿主决定，框架只保证安装包安全。
- `DuskWork` 的所有入口在插件未安装时抛出 `DuskWorkException`，不会静默降级为同步执行。
- 推送事件订阅者需要持续消费：有订阅者时缓冲写满会挂起上游（背压），长期不消费的订阅者会阻塞后续事件分发，详见[2.4 运行时能力](dusk-2.4-runtime-capabilities.zh-CN.md)第 7 节。

## 7. 相关文档

- [从 2.0 升级到 2.1](dusk-2.1-upgrade-from-2.0.zh-CN.md)：包结构重排全量对照、ABI 变化与升级步骤。
- [2.0 快速入门](dusk-2.0-quick-start.zh-CN.md)：初始化、页面、网络、存储与测试基座。
- [外部消费夹具](../scripts/fixtures/consumer-2.1/)：本文全部代码块的真实来源，持续集成会编译并运行其中的单元测试。
