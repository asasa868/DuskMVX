# DuskMVX 2.4 运行时能力

> **适用版本**：2.4（`2.4.0`，2026-12-14 已发布，公开坐标 `com.github.asasa868:DuskMVX:2.4.0`，见 [Release](https://github.com/asasa868/DuskMVX/releases/tag/2.4.0)）。本文覆盖 2.4 新增的八项运行时能力：加密 Cookie 会话、通知渠道、通用文件分享、域名容灾、图片压缩与 EXIF、埋点、推送与调试；工程配方与本文件互补，见[2.4 工程配方与基准](dusk-2.4-recipes.zh-CN.md)。
>
> 本文全部 Kotlin 代码块同源绑定到可编译的[外部消费夹具](../scripts/fixtures/consumer-2.4/)与[暮光阅读示例](../examples/wanandroid/)，由 `python3 scripts/doc_snippets.py --check` 在持续集成中校验；手动修改文档代码块会直接失败。

## 1. 加密 Cookie 会话（session）

`com.lzq.dusk.session` 把登录 Cookie 以密文落盘：底层是独立的 Preferences DataStore，外层包一层 Tink AEAD，密钥集由 Android Keystore 托管并按会话名称隔离。`DuskCookieJar` 直接实现 OkHttp 的 `CookieJar`，请求时按真实地址匹配、响应回写后立即更新内存快照并异步落盘。

### 1.1 创建与命名

会话名称同时决定 DataStore 文件名与 Tink 密钥集名称；同一名称在同一进程内只允许一个活跃 DataStore 实例。

<!-- snippet:begin id=session.create source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/SessionSample.kt -->
```kotlin
/** 创建加密会话容器；名称同时决定 DataStore 文件名与 Tink 密钥集名称。 */
fun createSession(context: Context, scope: CoroutineScope): DuskCookieJar =
    DuskSession.encrypted(context, scope, name = "consumer24.cookies")
```
<!-- snippet:end id=session.create -->

启动时可在后台调用并等待 `hydrate()` 完成，再开放依赖会话的网络请求。未完成预加载时，OkHttp 首次访问仍会同步等待读盘。以下是暮光阅读示例中的创建和水合调用。

<!-- snippet:begin id=sample.cookie-create source=examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt -->
```kotlin
cookies = DuskSession.encrypted(this, appScope)
```
<!-- snippet:end id=sample.cookie-create -->

<!-- snippet:begin id=sample.cookie-hydrate source=examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt -->
```kotlin
cookies.hydrate()
```
<!-- snippet:end id=sample.cookie-hydrate -->

### 1.2 读写与登出

<!-- snippet:begin id=session.cookie-ops source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/SessionSample.kt -->
```kotlin
/** 读取匹配当前请求的 Cookie；OkHttp 每次请求都会调用同一入口。 */
fun cookiesForRequest(jar: DuskCookieJar): List<Cookie> = jar.loadForRequest(demoUrl)

/** 模拟服务端下发 Cookie：内存快照立即更新，密文异步落盘。 */
fun saveFromResponse(jar: DuskCookieJar, cookie: Cookie) = jar.saveFromResponse(demoUrl, listOf(cookie))

/** 登出：清空全部域的会话，并异步清空持久化内容。 */
fun logout(jar: DuskCookieJar) = jar.clear()
```
<!-- snippet:end id=session.cookie-ops -->

行为约定：

- 读取路径不抛异常：存储或解析故障退化为当前内存快照，不拖垮真实请求。
- `<domain, path>` 相同的 Cookie 以后写入者为准；过期项在读取时剔除并异步清理。
- 匹配结果按路径长度降序返回（RFC 6265 §5.4），同长度保持原有顺序。
- 容量上限：单个域最多 100 条、全部域合计最多 500 条，单条名称与值合计不超过 4096 字节（UTF-8）；超限时按保存先后淘汰最旧记录（同键覆盖刷新为最新），超长单条直接拒绝，一次保存只记一条警告日志，不影响已有请求。
- `scope` 只决定落盘任务的生命周期，落盘固定在 IO 线程执行；传入的 `KeyValueStore` 必须支持多线程访问。
- `clear()` 清空全部域并异步清空持久化内容；`clear(domain)` 只清除指定域。
- `flush()` 确认调用时已入队的最新修改落盘，存储失败或取消时会抛出异常。登出后立即退出进程时，应先等待 `clear()` 后的 `flush()` 成功。等待期间新增的修改需再次调用 `flush()`。
- 默认加密 DataStore 在一次事务中提交域数据、索引和删除项。宿主自定义存储的多键原子性由其实现决定。

### 1.3 安全口径

- 磁盘上只有密文；密钥集不出 Android Keystore，不落普通文件。
- Cookie 按真实请求地址匹配，主备域名不同时不会互相携带；`Authorization` 等显式请求头会被完整保留。
- 登出必须调用 `clear()`，不要只清内存；否则下次启动 `hydrate()` 会把旧会话恢复回来。

## 2. 通知渠道（core/notification）

`Dusk.notifications()` 管理渠道与分组这类系统资源，业务通知本身仍由宿主发送。系统规定渠道重要性创建后不可修改，因此 `ensure` 只创建、不覆盖既有渠道。

### 2.1 内置渠道

内置四类渠道：`CALL`、`MESSAGE`、`MEDIA`、`DOWNLOAD`。`ensureDefaults()` 幂等，重复调用不会修改既有渠道。

<!-- snippet:begin id=notification.ensure source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/NotificationSample.kt -->
```kotlin
/** 幂等创建内置四类渠道；已存在的渠道一律不修改。 */
fun ensureDefaults(): Map<DuskDefaultChannel, DuskChannelOutcome> =
    Dusk.notifications().defaults.mapValues { (_, spec) -> Dusk.notifications().ensure(spec) }
```
<!-- snippet:end id=notification.ensure -->

### 2.2 业务分组与自定义渠道

<!-- snippet:begin id=notification.custom source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/NotificationSample.kt -->
```kotlin
/** 按业务分组创建渠道；分组必须先创建，否则渠道不会出现在分组下。 */
fun registerBusinessChannel(): DuskChannelOutcome {
    Dusk.notifications().createGroup("consumer24", "业务通知")
    return Dusk.notifications().ensure(
        DuskNotificationChannelSpec(
            id = "consumer24_message",
            name = "消息",
            importance = DuskNotificationImportance.HIGH,
            description = "账号与订单消息",
            groupId = "consumer24",
        ),
    )
}
```
<!-- snippet:end id=notification.custom -->

返回值语义：

| 结果 | 含义 | 宿主处理 |
| --- | --- | --- |
| `CREATED` | 本次新建，系统保存的重要性与请求一致 | 无需处理 |
| `EXISTS` | 渠道已存在且重要性一致 | 无需处理 |
| `IMPORTANCE_LOWERED` | 渠道已存在但重要性不一致，或系统恢复了同 id 已删除渠道的旧设置 | 需要提升重要性时改用新的渠道 id |

API 26 及以上会记住被删除的渠道：用同一 id 删除后重建，系统可能恢复旧设置，因此「删除重建」不保证提升重要性。

## 3. 通用文件分享（core/share）

`Dusk.share()` 把应用内部文件以 `content://` 交给系统分享面板。库清单自带 authority 为 `${applicationId}.dusk.share` 的 `DuskShareFileProvider`，路径表只包含 `cache/share` 与 `files/share` 两个目录。

<!-- snippet:begin id=share.intent source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/ShareSample.kt -->
```kotlin
/** 把文本写入缓存分享目录，再构造带读取授权的系统分享选择器。 */
fun shareText(context: Context, text: String): Intent {
    val directory = DuskShare.cacheDirectory(context).apply { mkdirs() }
    val file = File(directory, "consumer24-share.txt").apply { writeText(text) }
    return DuskShare.intent(context, files = listOf(file), mimeType = "text/plain", title = "分享示例")
}
```
<!-- snippet:end id=share.intent -->

行为约定：

- 路径先取 canonical path 再比较前缀，`..` 与符号链接都会在比较前解析；目录本身、不存在的文件与白名单之外的路径一律抛 `IllegalArgumentException`。
- 单文件使用 `ACTION_SEND`，多文件使用 `ACTION_SEND_MULTIPLE`；全部 Uri 通过 `ClipData` 暴露并附带 `FLAG_GRANT_READ_URI_PERMISSION`。
- 分享完成后可调用 `revoke` 撤销读取授权；接收方进程结束时平台也会自动收回。
- 缓存目录可能被系统在空间不足时清理；需要跨进程长期存活的分享内容放 `filesDirectory`。

## 4. 域名容灾（network/failover）

容灾只对传输层失败切域：连接失败、超时与 DNS 解析失败；HTTP 5xx、TLS 与证书错误都不属于地址不可达，切换过去既不能解决问题，还可能把请求发给不该接收的一方。

### 4.1 策略

<!-- snippet:begin id=failover.policy source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/FailoverSample.kt -->
```kotlin
/** 主地址失败后冷却 60 秒；冷却结束按 30 秒间隔半开放行一次主地址探测。 */
fun policy(): DuskFailoverPolicy = DuskFailoverPolicy(
    backupBaseUrls = listOf("https://backup.example.com/"),
    failureTypes = setOf(DuskFailoverFailure.CONNECT, DuskFailoverFailure.TIMEOUT, DuskFailoverFailure.DNS),
    cooldownMillis = 60_000L,
    probeIntervalMillis = 30_000L,
    maxAttempts = 2,
    idempotencyHeader = "Idempotency-Key",
)
```
<!-- snippet:end id=failover.policy -->

### 4.2 接入方式

在 `NetworkPlugin` 中配置 `failover` 即可，框架只包装一次客户端以复用熔断状态；宿主自建客户端时手动包装同一个工厂：

<!-- snippet:begin id=failover.plugin-config source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/Consumer24Application.kt -->
```kotlin
install(NetworkPlugin) {
    // 只对连接、超时与 DNS 三类传输层失败切域；5xx 与 TLS 错误不切。
    // 冷却结束后按探测间隔半开放行一次主地址，探测成功即恢复。
    failover = DuskFailoverPolicy(
        backupBaseUrls = listOf("https://backup.example.com/"),
        cooldownMillis = 60_000L,
        probeIntervalMillis = 30_000L,
        maxAttempts = 2,
    )
}
```
<!-- snippet:end id=failover.plugin-config -->

<!-- snippet:begin id=failover.client source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/FailoverSample.kt -->
```kotlin
/** 宿主自建客户端时手动包装；NetworkPlugin 安装时会自动完成同样的包装。 */
fun client(delegate: Call.Factory, policy: DuskFailoverPolicy): Call.Factory =
    DuskFailoverCallFactory(delegate, policy)
```
<!-- snippet:end id=failover.client -->

容灾覆盖信封请求、Retrofit、SSE、文件传输、更新下载、后台下载与 WebSocket 握手（仅握手阶段，升级完成后的断连不做重放）。自定义 `retrofitFactory` 不经过容灾与调试 Base URL 覆盖，默认转换器也被替换，需要宿主自行接入；工厂另行创建客户端时 Cookie、超时、日志与抓包等默认 OkHttp 配置同样不应用，网络策略由宿主自行负责。更新下载等非 Retrofit 通道不经过该工厂，仍使用各自的客户端与统一入口。

2.11.3 引入的强类型 Retrofit 接口也共用上述容灾入口，详见[返回 DuskHttpResult 的声明和边界](integration.md#retrofit-返回-duskhttpresultt)。该扩展晚于本文所述的 2.4 版本。

### 4.3 切换语义

| 行为 | 规则 |
| --- | --- |
| 可切域的方法 | `GET` / `HEAD` 默认可在备用地址重放 |
| 其它方法 | 只有携带配置的幂等键头（如 `Idempotency-Key`）才允许重放；`POST` 默认不重放 |
| 尝试顺序 | 备用地址按声明顺序尝试，`maxAttempts` 是含主地址在内的总尝试次数，至少为 2 |
| 冷却与半开 | 主地址连续失败后进入冷却期，冷却期内直接走备用地址；冷却结束后按探测间隔节流放行一次主地址探测，成功即恢复 |
| 地址改写 | 备用地址只贡献 scheme、host、port 与路径前缀；请求路径与查询取自原始请求，旧 `Host` 头被移除 |
| 缓存 | 改写后的请求统一带 `Cache-Control: no-store`，避免把备用站点的响应写进主站缓存 |
| 会话 | Cookie 按真实地址匹配，主备域名不同时不会互相携带；备用站点必须与主站同源信任，或由宿主提供与会话无关的鉴权头 |

`failover` 默认为 `null`，不配置时行为与 2.3 完全一致。

## 5. 图片压缩与 EXIF（media/image）

`DuskImages` 的所有输出都写入 `cache/dusk-images` 下的新文件，原图只读不改写；EXIF 读取使用 AndroidX ExifInterface，格式覆盖比平台实现更完整，且可在 JVM 测试中验证。

<!-- snippet:begin id=image.compress-exif source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/ImageSample.kt -->
```kotlin
/** 压缩到长边 1280、质量 85，并在输出前按 EXIF 方向校正。 */
suspend fun compress(context: Context, source: Uri): Uri =
    DuskImages.compress(context, source, DuskImageCompressOptions(maxDimension = 1280, quality = 85))

/** 读取 EXIF 摘要；不是图片或无法解码时返回空值。 */
fun readExif(context: Context, source: Uri): DuskExif? = DuskImages.readExif(context, source)

/** 只需要方向校正、不改压缩参数时使用 rotateByExif。 */
suspend fun rotate(context: Context, source: Uri): Uri = DuskImages.rotateByExif(context, source)
```
<!-- snippet:end id=image.compress-exif -->

参数与返回：

- `DuskImageCompressOptions.maxDimension` 为输出长边上限（默认 2048），`quality` 取值 1..100（默认 85），`format` 支持 `JPEG` 与 `WEBP`。
- `compress` 与 `rotateByExif` 都在输出前按 EXIF 方向校正；源地址无法解码时抛 `IllegalArgumentException`，写盘失败时抛 `IOException`。
- `readExif` 对不是图片或无法解码的输入返回 `null`；没有 EXIF 的有效图片仍会返回实际解码宽高。

## 6. 埋点（telemetry）

`TelemetryPlugin` 默认 `DEFERRED` 且同意关闭：确认隐私前不发送任何事件、曝光或掉帧数据，也不挂载 JankStats；同意关闭时不补发历史事件。

### 6.1 插件配置

<!-- snippet:begin id=telemetry.plugin-config source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/Consumer24Application.kt -->
```kotlin
install(TelemetryPlugin) {
    // 默认不同意：用户确认隐私政策前不发送事件，也不挂载 JankStats。
    consent = false
    jankStatsEnabled = true
    exposureMinVisibleMillis = 500L
    sinks.add(DuskAnalyticsSink { event ->
        Log.d("DuskConsumer24", "事件=" + event.name)
    })
}
```
<!-- snippet:end id=telemetry.plugin-config -->

配置边界：

| 项 | 默认值 | 说明 |
| --- | --- | --- |
| `consent` | `false` | 隐私门控初始值；关闭时不投递、不采集 |
| `sinks` | 空列表 | 安装时复制，之后修改原列表不影响运行时 |
| `jankStatsEnabled` | `true` | 是否采集 JankStats 掉帧数据 |
| `exposureMinVisibleMillis` | `500` | Compose 曝光判定为持续可见的最短毫秒数 |
| `crashReporter` | 空 | 为空时 `reportCrash` 不动作 |

### 6.2 门控与事件

<!-- snippet:begin id=telemetry.consent source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/TelemetrySample.kt -->
```kotlin
/** 用户同意隐私政策后再打开门控；关闭会立即停止事件投递与 JankStats。 */
fun grantConsent(granted: Boolean) = Dusk.telemetry().setConsent(granted)

/** 发送业务事件与页面事件；未同意时静默丢弃。 */
fun trackArticleOpen(articleId: Long) {
    Dusk.telemetry().track("article.open", mapOf("id" to articleId.toString()))
    Dusk.telemetry().screen("article")
}

/** 首屏绘制完成时调用，同一 Activity 实例幂等。 */
fun reportFirstFrame() = Dusk.telemetry().reportFullyDrawn()
```
<!-- snippet:end id=telemetry.consent -->

- 同意状态只保存在运行时，宿主需要自己持久化并在启动后重新 `setConsent`。
- `screen(name)` 统一发送为 `dusk.screen.<name>`。
- `reportFullyDrawn()` 对当前前台 Activity 调用系统 TTFD 标记，同一实例幂等。
- `reportCrash()` 把异常交给宿主配置的 `DuskCrashReporter`；未同意或已撤销同意时直接丢弃，不调用上报器；上报器自身异常被吞掉，不影响崩溃现场。

### 6.3 Compose 曝光

<!-- snippet:begin id=telemetry.exposure source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/TelemetrySample.kt -->
```kotlin
/** Compose 曝光：持续可见达到配置阈值才上报一次，离开组合立即取消计时。 */
@Composable
fun ArticleBanner(articleId: Long) {
    Box(Modifier.duskExposure("article.banner.$articleId", mapOf("id" to articleId.toString())))
}
```
<!-- snippet:end id=telemetry.exposure -->

可见性口径是「仍在组合中 + 已通过布局挂载 + 宽高都大于零」，不处理被其它组件遮挡、被滚动容器裁剪但仍参与布局的情况；需要更严格的可见比例时由调用方结合滚动状态自行控制。同一 `key` 在同一个组合实例内只上报一次，离开组合后重新进入会重新计时。

## 7. 推送（push）

`PushPlugin` 默认 `DEFERRED`：`Application` 阶段不注册任何通道、不读取任何 Token。宿主应在用户同意隐私政策后调用 `Dusk.activateDeferred()`，再注册厂商适配器。

### 7.1 插件配置

<!-- snippet:begin id=push.plugin-config source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/Consumer24Application.kt -->
```kotlin
install(PushPlugin) {
    // 推送默认 DEFERRED：宿主确认隐私后再调用 Dusk.activateDeferred()。
    enabled = true
    autoRouteClicks = true
}
```
<!-- snippet:end id=push.plugin-config -->

### 7.2 通道适配器 SPI

<!-- snippet:begin id=push.adapter source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/PushSample.kt -->
```kotlin
/** 厂商 SDK 适配器：把 Token、透传消息与点击统一成框架契约。 */
class DemoAdapter : DuskPushChannelAdapter {
    override val id: String = "consumer24-demo"

    private val mutableToken = MutableStateFlow<String?>(null)
    override val token: StateFlow<String?> = mutableToken

    override val messages: SharedFlow<DuskPushMessage> =
        MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 16)

    override val clicks: SharedFlow<DuskPushMessage> =
        MutableSharedFlow<DuskPushMessage>(extraBufferCapacity = 16)

    override suspend fun register() {
        // 真实适配器在这里调用厂商 SDK 的注册接口并回填 Token。
        mutableToken.value = "demo-token"
    }

    override suspend fun unregister() {
        mutableToken.value = null
    }
}
```
<!-- snippet:end id=push.adapter -->

### 7.3 注册与点击

<!-- snippet:begin id=push.register source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/PushSample.kt -->
```kotlin
/** 门控通过后注册适配器；点击携带 clickUri 时自动交给 core 的 URI 路由表。 */
fun register(adapter: DuskPushChannelAdapter) = Dusk.push().client().register(adapter)
```
<!-- snippet:end id=push.register -->

- `Dusk.push().client()` 在插件未安装、已回滚或显式关闭时抛 `IllegalStateException`。
- `autoRouteClicks = true` 时，点击携带 `clickUri` 的消息自动交给 core 的 URI 注册表，深链沿用 2.2 的路由表。
- `Dusk.push().notificationPermission()` 返回 `POST_NOTIFICATIONS`；`client().requestNotificationPermission(requester, onResult)` 在 API 33 以下直接回调已授权。
- 适配器被 `unregister` 时会先取消其消息与点击订阅，再调用其 `unregister()`。
- 订阅前到达的事件在首个订阅者出现后按序补发一次；有订阅者时缓冲写满会挂起上游（背压），长期不消费的订阅者会阻塞后续事件分发。

## 8. 调试（debug）

`DebugPlugin` 在 `STARTUP` 阶段安装且依赖 `Core` 与 `Network`，在首次网络请求前登记抓包钩子。生效条件是 `Core.debug == true` 且配置未显式关闭；Release 构建即使显式开启也会被强制关闭。

### 8.1 插件配置

<!-- snippet:begin id=debug.plugin-config source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/Consumer24Application.kt -->
```kotlin
install(DebugPlugin) {
    // 空值表示跟随 Core.debug；Release 构建即使显式开启也会被强制关闭。
    enabled = null
    captureLimit = 200
    captureBodyPreviewBytes = 1024
}
```
<!-- snippet:end id=debug.plugin-config -->

- `captureLimit` 默认 200，安装时收敛到 1..10000；超出后按环形缓冲丢弃最旧记录。
- `captureBodyPreviewBytes` 默认 1024，安装时收敛到 1..65536；二进制、事件流、压缩与超限响应只记头信息。
- 抓包拦截器只能在客户端首次创建前挂载；插件晚于客户端创建时 `captureActive` 为 `false`，不会事后补挂。

### 8.2 门面

<!-- snippet:begin id=debug.usage source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/DebugSample.kt -->
```kotlin
/** 读取抓包、写入功能开关覆盖并切换运行期 Base URL。 */
fun snapshot(): String {
    if (!Dusk.debug().enabled) return "调试能力未启用"
    val records = Dusk.debug().records().value
    Dusk.debug().overrideFlag("offline.reading", "true")
    Dusk.debug().setBaseUrl("https://staging.example.com/")
    return "抓包 " + records.size + " 条；导出 " + Dusk.debug().exportDiagnostics().length + " 字"
}
```
<!-- snippet:end id=debug.usage -->

- 调试 Base URL 覆盖作用于信封请求、Retrofit、SSE、WebSocket 握手、上传下载、安装包更新与后台下载，只改写与主域名同 host+port 的请求；自定义 `retrofitFactory` 不经过该覆盖。

### 8.3 本地数据面板

调试面板的「本地数据」分区展示已创建的 DataStore 键值与已登记的 Room 数据库表与行；Room 数据库必须先登记：

<!-- snippet:begin id=sample.room-register source=examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt -->
```kotlin
// 2.4 本地数据：打开示例 Room 库并登记，随后异步写入示例行。
demoDatabase = WanDemoLocalData.open(this)
WanDemoLocalData.register(demoDatabase)
appScope.launch { WanDemoLocalData.seed(demoDatabase) }
```
<!-- snippet:end id=sample.room-register -->

<!-- snippet:begin id=debug.local-data source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/DebugSample.kt -->
```kotlin
/** 本地数据面板的数据源：DataStore 名称、Room 表名与前 100 行。 */
fun localDataSummary(): String {
    val stores = Dusk.debug().dataStoreNames()
    val databases = Dusk.debug().roomDatabaseNames()
    val tables = databases.flatMap { name -> Dusk.debug().roomTables(name) }
    val rows = databases.sumOf { name ->
        Dusk.debug().roomTables(name).sumOf { table -> Dusk.debug().roomRows(name, table).size }
    }
    return "DataStore " + stores.size + " 个；Room " + databases.size + " 个 / " + tables.size + " 张表 / " + rows + " 行"
}
```
<!-- snippet:end id=debug.local-data -->

- 行读取默认前 100 行、上限 500；`limit` 非正数按 100 处理。
- 业务表通过 `sqlite_master` 枚举，`sqlite_%` 与 `room_%` 系统表不会出现；不在枚举结果里的表名一律拒绝查询。
- BLOB 列返回 `<BLOB n bytes>`，NULL 返回 `null` 文本。
- 面板对敏感列默认掩码（如 `token`、`secret`、`password`、`cookie`），需要时手动打开「显示敏感值」。
- 导出诊断包含插件状态、DI 绑定（不含实例值）、功能开关覆盖与抓包记录；抓包记录的头、URL 与正文统一脱敏，DataStore 与 Room 只导出名称、表名和计数，永不含令牌、Cookie、密码或本地数据原值。

## 9. 安全约定

- **Release 零激活**：调试能力在 Release 构建恒关闭，不挂载拦截器、不缓冲抓包、不允许 Base URL 覆盖，本地数据枚举返回空列表。
- **导出脱敏**：诊断导出对 `Authorization`、`Cookie`、`Set-Cookie`、`token`、`secret`、`password`、`passwd`/`pwd`、`credential`、`signature`、`api_key`/`apikey`/`app_key`/`private_key`/`access_key`/`secret_key`、`session_id`、`oauth` 以及独立成词的 `auth`/`sig`/`sign`/`key`/`jwt`/`sid` 的头、URL 查询与正文统一脱敏；URL 的用户信息一律不输出，路径中的令牌段（敏感关键字后的下一段、纯数字段、较长的字母数字混合段）与 fragment 同样遮罩，无法解析的 URL 整条隐藏；DataStore 与 Room 只导出名称、表名和计数。
- **敏感键掩码**：本地数据面板默认隐藏敏感列，值只在用户显式打开开关后展示。
- **会话与分享**：Cookie 密文落盘、密钥集在 Android Keystore；分享只允许 `cache/share` 与 `files/share` 两个目录，越界路径直接拒绝。
- **容灾信任边界**：备用站点必须与主站同源信任，或使用与会话无关的鉴权头；不同域名之间不会自动携带 Cookie。
