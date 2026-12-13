# 从 DuskMVX 2.3 升级到 2.4

> **适用版本**：2.3.2 → 2.4（`2.4.0`，2026-12-14 已发布，公开坐标 `com.github.asasa868:DuskMVX:2.4.0`，见 [Release](https://github.com/asasa868/DuskMVX/releases/tag/2.4.0)）。制品与坐标不变，仍是唯一制品 `com.github.asasa868:DuskMVX`，命名空间 `com.lzq.dusk`。
>
> 2.4 是**源码级兼容**的次版本：公开 API 只增不减（`dusk.api` 相对 2.3.2 新增 522 行基线、0 删除），没有包移动或改名。新增能力见[2.4 运行时能力](dusk-2.4-runtime-capabilities.zh-CN.md)，工程配方见[2.4 工程配方与基准](dusk-2.4-recipes.zh-CN.md)。本文 Kotlin 代码块同源绑定到[外部消费夹具](../scripts/fixtures/consumer-2.4/)。

## 1. 升级概览

| 项 | 2.3.2 | 2.4（`2.4.0`） |
| --- | --- | --- |
| 制品与坐标 | `com.github.asasa868:DuskMVX` | 不变 |
| 源码兼容 | — | 兼容：公开 API 只增不减，无包移动、无成员签名变化 |
| 新增能力包 | — | `com.lzq.dusk.session`、`com.lzq.dusk.telemetry`、`com.lzq.dusk.push`、`com.lzq.dusk.debug`、`com.lzq.dusk.core.notification`、`com.lzq.dusk.core.share`、`com.lzq.dusk.network.failover`、`com.lzq.dusk.media.image` |
| 新增内置插件 | — | `TelemetryPlugin`（`DEFERRED`）、`PushPlugin`（`DEFERRED`）、`DebugPlugin`（`STARTUP`，Release 恒关闭） |
| 新增 `api` 依赖 | — | 无 |
| 新增 `implementation` 依赖 | — | `androidx.metrics:metrics-performance:1.0.0`（POM 中为 `runtime` 作用域） |
| 新增权限 | — | 无（通知权限仍由宿主按需声明 `POST_NOTIFICATIONS`） |
| 清单合并项 | `${applicationId}.dusk.media`、`${applicationId}.dusk.update` | 新增 `${applicationId}.dusk.share` FileProvider |
| 最低系统 | API 26 | 不变 |

声明单坐标依赖与版本号（外部消费夹具以 `-PduskVersion` 指定候选或发布版本）：

<!-- snippet:begin id=consumer24.coordinate source=scripts/fixtures/consumer-2.4/build.gradle.kts -->
```kotlin
val duskCoordinate = "com.github.asasa868:DuskMVX:${providers.gradleProperty("duskVersion").get()}"
```
<!-- snippet:end id=consumer24.coordinate -->

<!-- snippet:begin id=consumer24.dependency source=scripts/fixtures/consumer-2.4/build.gradle.kts -->
```kotlin
dependencies {
    implementation(duskCoordinate)
}
```
<!-- snippet:end id=consumer24.dependency -->

升级步骤清单：

1. 将唯一坐标版本升级到 `2.4.0`。
2. 全量编译既有模块：2.4 没有删除或改名，编译错误应只来自宿主自己的代码。
3. 按需接入 2.4 能力；未配置时行为与 2.3 一致（容灾关闭、埋点未同意、推送未激活、调试仅在 Debug 生效）。
4. 检查宿主清单是否已有 `${applicationId}.dusk.share` 这个 authority；有冲突时给自有 Provider 换一个 authority。
5. 如果宿主自己实现了 Cookie 持久化，按 §4 迁移到加密会话。
6. 在用户同意隐私政策之后再调用 `Dusk.activateDeferred()`，并恢复埋点同意状态。
7. 运行宿主单测与真机/模拟器回归，确认 R8 Release 打包无需额外手写框架混淆规则。

## 2. 新增可选接入项

| 能力 | 入口 | 是否默认生效 | 备注 |
| --- | --- | --- | --- |
| 加密 Cookie 会话 | `DuskSession.encrypted` / `DuskCookieJar` | 否 | 需要宿主显式创建并交给 OkHttp |
| 通知渠道 | `Dusk.notifications()` | 否 | 只管理渠道与分组，不发送通知 |
| 通用文件分享 | `Dusk.share()` | 否 | Provider 由库清单合并，无需额外声明 |
| 域名容灾 | `NetworkPlugin { failover = ... }` | 否 | `failover` 默认 `null` |
| 图片压缩与 EXIF | `DuskImages` | 否 | 输出写入 `cache/dusk-images` |
| 埋点 | `TelemetryPlugin` / `Dusk.telemetry()` | 插件已装但 `DEFERRED` | 同意关闭前不采集、不发送 |
| 推送 | `PushPlugin` / `Dusk.push()` | 插件已装但 `DEFERRED` | 激活后才注册适配器 |
| 调试 | `DebugPlugin` / `Dusk.debug()` | 仅 Debug 构建 | Release 恒关闭 |

## 3. 清单合并注意点

- 库清单新增 `${applicationId}.dusk.share` 的 `DuskShareFileProvider`，`exported=false`、`grantUriPermissions=true`，路径表只包含 `cache/share` 与 `files/share`。宿主无需声明，也**不要**为同一 authority 再声明自己的 `FileProvider`，否则清单合并会冲突或让路径表被覆盖。
- 媒体、更新与分享三套 Provider 必须使用不同的组件类名与 authority：清单合并与 `PackageManager` 都以组件类名为键，同一个类声明两个 authority 会被折叠成一个组件。
- 2.4 没有新增权限；通知权限仍由宿主在需要时声明并申请 `POST_NOTIFICATIONS`。

## 4. Cookie 会话迁移

2.3 及以前，宿主通常自己维护 Cookie 持久化。2.4 提供加密会话容器：密文落盘、密钥集在 Android Keystore、多域隔离，并直接实现 OkHttp 的 `CookieJar`。

<!-- snippet:begin id=session.create source=scripts/fixtures/consumer-2.4/src/main/java/com/example/dusk/consumer24/SessionSample.kt -->
```kotlin
/** 创建加密会话容器；名称同时决定 DataStore 文件名与 Tink 密钥集名称。 */
fun createSession(context: Context, scope: CoroutineScope): DuskCookieJar =
    DuskSession.encrypted(context, scope, name = "consumer24.cookies")
```
<!-- snippet:end id=session.create -->

迁移要点：

- 旧明文 Cookie 不会自动迁移；切换后用户需要重新登录一次，或由宿主在首次启动时读取旧存储并调用 `saveFromResponse` 写回。
- 启动时先 `hydrate()`，再创建网络客户端；会话容器按真实请求地址匹配 Cookie，主备域名不同时不会互相携带。
- 登出调用 `clear()`；只清内存会导致下次启动恢复旧会话。

## 5. 域名容灾默认行为

`failover` 默认为 `null`，不配置时请求链路与 2.3 完全一致。配置后只对连接、超时与 DNS 三类传输层失败切域，`GET` / `HEAD` 默认可重放，`POST` 默认不重放，5xx 与 TLS 错误不切换。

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

## 6. 埋点同意时机

`TelemetryPlugin` 默认 `DEFERRED` 且 `consent = false`：确认隐私前不发送任何事件、曝光或掉帧数据，也不挂载 JankStats。宿主必须在用户同意之后调用 `Dusk.activateDeferred()`，并在每次启动时恢复同意状态（框架不持久化同意值）。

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

## 7. 推送适配器注册

`PushPlugin` 同样默认 `DEFERRED`：`Application` 阶段不注册任何通道、不读取任何 Token。接入厂商 SDK 时实现通道适配器 SPI，并在 `Dusk.activateDeferred()` 之后注册。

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

`autoRouteClicks = true`（默认）时，点击携带 `clickUri` 的消息自动交给 core 的 URI 注册表，深链沿用 2.2 的路由表。

## 8. 调试配置

`DebugPlugin` 随内置插件默认安装，`enabled = null` 表示跟随 `Core.debug`；Release 构建即使显式开启也会被强制关闭，不挂载抓包、不允许 Base URL 覆盖、本地数据枚举返回空。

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

如果宿主完全不需要调试能力，可用 `disable(DebugPlugin)` 显式禁装。

## 9. 媒体图片新增 API

2.4 在 `com.lzq.dusk.media.image` 新增图片压缩与 EXIF 读取，输出统一写入 `cache/dusk-images`，原图只读不改写；2.3 的相机拍照 / 录像 API 不变。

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

## 10. 已知不兼容点

2.4 没有删除或改名公开 API，也没有包移动。以下变化需要宿主确认：

- **默认插件列表增加三项**：`TelemetryPlugin`、`PushPlugin`、`DebugPlugin` 现在随内置插件默认安装。它们默认 `DEFERRED` 或仅在 Debug 生效，不会主动注册通道或发送数据；但如果宿主断言 `Dusk.snapshot()` 的插件数量或遍历插件清单，需要同步更新预期。
- **清单新增一个 Provider**：见 §3；与宿主自有 `${applicationId}.dusk.share` 冲突时必须在合并前处理。
- **POM 新增一条 runtime 依赖**：`androidx.metrics:metrics-performance`；它只用于 JankStats 采集，不进入消费端编译类路径。
- **会话数据格式**：2.4 写出的会话是 Tink 密文；回退到 2.3.2 后没有读取方，需要清空会话并让用户重新登录。

## 11. 回退到 2.3.2

1. 把坐标版本改回 `2.3.2`，清理构建后全量重编译。
2. 移除对 2.4 新增 API 的调用（`DuskSession`、`Dusk.notifications()`、`Dusk.share()`、`DuskImages`、`Dusk.telemetry()`、`Dusk.push()`、`Dusk.debug()`、`DuskFailoverPolicy`）。
3. 移除宿主清单里为 2.4 调试或分享新增的组件；库清单合并项在降级后自动消失。
4. 清空加密会话存储，提示用户重新登录。
5. 重跑宿主单测与设备回归，确认回退后功能与 2.3.2 一致。

## 12. 验收清单

- [ ] 坐标升级到 `2.4.0` 后全量编译通过，无新增编译错误。
- [ ] 未配置任何 2.4 能力时，行为与 2.3.2 一致（容灾关闭、埋点未同意、推送未激活、调试仅 Debug）。
- [ ] 清单合并无冲突，`${applicationId}.dusk.share` 只由库清单声明。
- [ ] 用户同意隐私政策后才调用 `Dusk.activateDeferred()`，且同意状态能被恢复。
- [ ] 推送适配器在激活后注册，点击深链能落到 2.2 的路由表。
- [ ] R8 Release 构建无需新增消费者混淆规则。
- [ ] 真机/模拟器回归通过，Debug 构建能打开调试面板并看到本地数据。
