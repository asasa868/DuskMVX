# 从 DuskMVX 2.0 升级到 2.1

> **适用版本**：2.0.0 → 2.1（开发中）。制品与坐标不变，仍是唯一制品 `com.github.asasa868:DuskMVX`；2.1 开发期 `PUBLISH_VERSION` 保持 `2.0.0`，M6 发布时升为 `2.1.0`，同时把 `DuskVersion.CURRENT` 同步改为 `2.1.0`。
>
> 2.1 是**源码级不兼容**的次版本：按能力子域重排了 `com.lzq.dusk` 下的公开包，168 个公开类型的 FQCN 发生变化（只移动，不改类名与成员签名）。按本文第 4 节对照表批量改 import 即可，业务逻辑无需改动。本文 Kotlin 代码块同源绑定到[外部消费夹具](../scripts/fixtures/consumer-2.1/)。

## 1. 升级概览

| 项 | 2.0 | 2.1 |
| --- | --- | --- |
| 制品 | `com.github.asasa868:DuskMVX` | 不变 |
| 公开包 | `com.lzq.dusk.core` / `network` / `storage` / `compose` / `webview` / `testing` 平铺 | 按能力子域拆分为 `core.di` / `core.plugin` / `core.state` / `core.system` / `core.ui` / `core.util` / `core.update` / `network.http` / `network.stream` / `network.transfer` / `storage.keyvalue` / `storage.crypto` / `storage.room` / `storage.plugin` / `compose.activity` / `compose.overlay` / `compose.screen` / `compose.theme` / `webview.core` / `webview.bridge` / `webview.tabs` / `testing.fakes` / `testing.harness`，并新增 `work` |
| ABI | 2.0 基线 | 168 个公开类型移动、38 个公开类型新增、0 个 2.0 公开类型删除 |
| 新增 POM 依赖 | — | `androidx.work:work-runtime-ktx:2.12.0`（`api`，对消费端可见） |
| 最低系统 | API 26 | 不变 |

升级步骤清单：

1. 升级依赖版本到 `2.1.0`（发布后；开发期可用 `includeBuild` 或本地 mavenLocal）。
2. 按第 4 节对照表批量替换 import；根包 `com.lzq.dusk` 的门面与 `DuskApplication` 不变。
3. 若用到应用内更新：改用 `DuskUpdate.updater(source)`，或在直接构造 `DuskUpdater` 时补上必填的 `downloader`。
4. 若用到后台任务：确认 `WorkPlugin` 已安装，按需实现 `Configuration.Provider`（第 5 节）。
5. 若用到应用内更新：在宿主清单声明 `REQUEST_INSTALL_PACKAGES`。
6. 对齐宿主的 `androidx.work` 版本到 `2.12.0`，避免与框架的 `api` 依赖冲突。
7. 全量编译并跑宿主单测；`duskApiCheck` 只约束框架自身，消费端以编译结果为准。

## 2. 新增能力

| 能力 | 公开入口 | 文档 |
| --- | --- | --- |
| 离线优先单资源 | `OfflineFirstResource`、`OfflineState`、`OfflineCache`、`OfflineStrategy` | [2.1 离线优先 §1](dusk-2.1-offline-first.zh-CN.md#1-离线优先资源-offlinefirstresource) |
| 指数退避重试 | `RetryPolicy` | [2.1 离线优先 §2](dusk-2.1-offline-first.zh-CN.md#2-重试策略-retrypolicy) |
| 多来源功能开关 | `FeatureFlags`、`FeatureFlagStore`、`FeatureFlagSource`、`KeyValueStoreFeatureFlagStore` | [2.1 离线优先 §3](dusk-2.1-offline-first.zh-CN.md#3-功能开关-featureflags) |
| 应用内更新 | `DuskUpdate.updater(source)`、`DuskUpdater`、`DuskUpdateInfo`、`DuskUpdateSource`、`DuskUpdateDownloader`、`DuskUpdateException` | [2.1 离线优先 §4](dusk-2.1-offline-first.zh-CN.md#4-应用内更新) |
| 后台下载与离线队列 | `DuskWork`、`WorkPlugin`、`WorkConfig`、`DuskDownloadRequest`、`DuskOperationRequest`、`DuskOperationHandler` | [2.1 离线优先 §5](dusk-2.1-offline-first.zh-CN.md#5-后台任务-comlzqduskwork) |
| 系统 Toast 兜底 | `Dusk.toast`、`CoreConfig.toastEnabled` | 本文 §3.3 |

## 3. 行为变化

### 3.1 包结构重排（源码级不兼容）

`refactor(structure): 按能力子域重排 :dusk 源码包结构` 只移动文件与改 `package` / import，不改类名、成员签名与行为；根包 `com.lzq.dusk` 保持门面 `Dusk`、`DuskApplication`、`DuskMVX`、`DuskApplicationObserver`、`DuskBuiltInPlugins` 不动。完整对照见第 4 节。

顶层的 reified 扩展函数（例如 `DuskDI.put(instance)`、`DuskDI.find(tag)` 的重载）与其声明文件同包，import 以所在类型的新包为准；`Dusk.put` / `Dusk.find` 这类声明在根包 `Dusk.kt` 的扩展不受影响。`KeyValueKeyKt`、`PermissionRequesterKt`、`DuskSafeWebViewKt` 等文件级类也在下表内。

### 3.2 应用内更新：下载器收敛为 OkHttp

- 2.0 没有任何应用内更新公开类型，本节是**新增能力**，不是破坏性变更。
- 2.1 开发期曾短暂存在 JDK `HttpURLConnection` 实现 `HttpUrlConnectionUpdateDownloader`，在正式发布前已被 `DuskOkHttpUpdateDownloader` 取代并删除；该类型从未出现在 2.0 公开 API 中，**不构成 2.0 → 2.1 的 ABI 破坏**。
- 默认下载器 `com.lzq.dusk.network.http.DuskOkHttpUpdateDownloader` 复用网络插件冻结的 `OkHttpClient`（认证、代理、TLS、日志与连接池一致），只覆盖下载专用超时。
- `DuskUpdater` 的 `downloader` 为**必填**参数；根包便捷工厂 `DuskUpdate.updater(source)` 已装配默认下载器与 `cacheDir/dusk-update` 暂存目录。
- 安装前强制 SHA-256、包名与 `versionCode` 三重校验，任一失败删除文件并抛出 `DuskUpdateException`，按 `DuskUpdateError` 分类。

### 3.3 `toastEnabled` 与 `Dusk.toast` 闭环

2.0 已保留 `CoreConfig.toastEnabled` 配置项但没有消费方。2.1 起：

- 新增公开入口 `Dusk.toast(message, long)`；
- `Dusk.snackbar` 在没有浮层订阅者且 `toastEnabled = true` 时自动降级为系统 Toast；
- `toastEnabled = false` 时既不会投递浮层事件（无订阅者时），也不会弹 Toast。

宿主如果只想用浮层、不希望出现系统 Toast，在 `install(CorePlugin)` 里关闭即可：

<!-- snippet:begin id=upgrade.toast-config source=scripts/fixtures/consumer-2.1/src/main/java/com/example/dusk/consumer21/Consumer21Application.kt -->
```kotlin
install(CorePlugin) {
    // 关闭系统 Toast 兜底：没有浮层订阅者时 `Dusk.snackbar` 直接丢弃，不再弹 Toast。
    toastEnabled = false
}
```
<!-- snippet:end id=upgrade.toast-config -->

### 3.4 WorkManager 初始化迁移

2.0 不含 `work` 能力，也没有 WorkManager 依赖；2.1 引入 `androidx.work:work-runtime-ktx`，并对初始化方式做了约束：

- 库清单用 `tools:node="remove"` 移除 `androidx.work.impl.WorkManagerInitializer`，改为**首次使用**时初始化：未使用后台能力的进程不会创建任何 `WorkManager` 实例。
- 插件安装只冻结配置与宿主上下文，不建通知渠道、不起线程。
- 宿主已实现 `Configuration.Provider` 时，框架的按需初始化自动让位，直接取用宿主配置。
- 宿主未实现 `Configuration.Provider` 时，框架用默认配置（调试构建打开 WorkManager 调试日志）完成初始化，`DuskWork` 依然可用。

### 3.5 POM 新增依赖

| 坐标 | 版本 | 范围 | 说明 |
| --- | --- | --- | --- |
| `androidx.work:work-runtime-ktx` | `2.12.0` | `api` | 公开 API `DuskWork` / `WorkConfig` 的签名包含 WorkManager 类型，必须对消费端可见 |

该依赖会传递引入 `androidx.work:work-runtime`。宿主如果已经直接依赖其他 WorkManager 版本，请对齐到 `2.12.0`，避免版本冲突与重复类。

### 3.6 新增清单合并项

库清单在 2.1 新增以下合并内容，宿主无需手动补齐，但需要知道它们存在：

| 类型 | 内容 |
| --- | --- |
| 权限 | `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_DATA_SYNC`（均为普通权限） |
| Provider | `androidx.core.content.FileProvider`，`authority = ${applicationId}.dusk.update` |
| Service | `androidx.work.impl.foreground.SystemForegroundService`，`foregroundServiceType="dataSync"`（merge，不新增组件） |
| 移除 | `androidx.work.impl.WorkManagerInitializer` 的自动初始化 |

`REQUEST_INSTALL_PACKAGES` **不在**库清单中，使用应用内更新的宿主必须自行声明。

## 4. 包结构重排全量对照

下表由 `git show --name-status 7ca7456` 与 2.0 / 2.1 的 `dusk/api/dusk.api` 交叉生成，按模块归组，覆盖全部发生移动的公开类型（含嵌套类型）。根包 `com.lzq.dusk` 下的 `Dusk`、`DuskApplication`、`DuskMVX`、`DuskApplicationObserver`、`DuskBuiltInPlugins` 未移动，不在表中。

### `com.lzq.dusk.core`（62 个公开类型）

| 类型 | 2.0 包 | 2.1 包 |
| --- | --- | --- |
| `DuskContainer` | `com.lzq.dusk.core` | `com.lzq.dusk.core.di` |
| `DuskContainer$Companion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.di` |
| `DuskDI` | `com.lzq.dusk.core` | `com.lzq.dusk.core.di` |
| `DuskDI$Companion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.di` |
| `BuiltInPluginIds` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskConfiguration` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskConfiguration$Builder` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskDefaultPlugins` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskInitializationRuntime` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskInitializationRuntime$Companion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskInitializationSnapshot` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskInitializationSnapshot$Companion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskPlugin` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskPlugin$DefaultImpls` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskPluginContext` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `DuskPluginSnapshot` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `InitStage` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `PluginInstallState` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `PluginSource` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `ProcessPolicy` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin` |
| `CoreConfig` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `CorePlugin` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `CrashConfig` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `CrashPlugin` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `DuskLog` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `DuskLogSink` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `FileLogConfig` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `LogLevel` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `LoggingConfig` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `LoggingPlugin` | `com.lzq.dusk.core` | `com.lzq.dusk.core.plugin.builtin` |
| `DuskViewModel` | `com.lzq.dusk.core` | `com.lzq.dusk.core.state` |
| `PageController` | `com.lzq.dusk.core` | `com.lzq.dusk.core.state` |
| `PageController$Companion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.state` |
| `PageListController` | `com.lzq.dusk.core` | `com.lzq.dusk.core.state` |
| `PageListState` | `com.lzq.dusk.core` | `com.lzq.dusk.core.state` |
| `ActivityResultPermissionRequester` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `AndroidNetworkMonitor` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `DuskActivityContract` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `DuskActivityTracker` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `DuskAppearanceController` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `DuskNetworkType` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `LocalNetworkPermission` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `NetworkMonitor` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `PermissionRequester` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `PermissionRequesterKt` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `PermissionSettings` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `PermissionStatus` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `PermissionStatusMapper` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `ScopedStorageUriHelper` | `com.lzq.dusk.core` | `com.lzq.dusk.core.system` |
| `DuskDialogRequest` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `DuskLoadingState` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `DuskOverlayController` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `DuskSnackbarDuration` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `DuskSnackbarRequest` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `DuskThemeMode` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `SystemBarInsets` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `SystemBarInsets$Companion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.ui` |
| `DefaultDuskDispatchers` | `com.lzq.dusk.core` | `com.lzq.dusk.core.util` |
| `DuskClock` | `com.lzq.dusk.core` | `com.lzq.dusk.core.util` |
| `DuskDispatchers` | `com.lzq.dusk.core` | `com.lzq.dusk.core.util` |
| `DuskVersion` | `com.lzq.dusk.core` | `com.lzq.dusk.core.util` |
| `SystemDuskClock` | `com.lzq.dusk.core` | `com.lzq.dusk.core.util` |

### `com.lzq.dusk.network`（35 个公开类型）

| 类型 | 2.0 包 | 2.1 包 |
| --- | --- | --- |
| `DuskEnvelope` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskEnvelope$Companion` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskEnvelopeFields` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResult` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResult$ApiFailure` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResult$Failure` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResult$NetworkFailure` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResult$SerializationFailure` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResult$Success` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpResults` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskHttpStatusException` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetwork` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetwork$Builder` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetwork$Companion` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetworkContract` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetworkLogLevel` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetworkOptions` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetworkRuntime` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetworkTimeoutException` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskNetworkTimeouts` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskTokenAuthenticator` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskTokenAuthenticator$Companion` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `NetworkConfig` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `NetworkPlugin` | `com.lzq.dusk.network` | `com.lzq.dusk.network.http` |
| `DuskSseClient` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskSseEvent` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketClient` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketEvent` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketEvent$Binary` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketEvent$Closed` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketEvent$Failure` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketEvent$Opened` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskWebSocketEvent$Text` | `com.lzq.dusk.network` | `com.lzq.dusk.network.stream` |
| `DuskFileTransfer` | `com.lzq.dusk.network` | `com.lzq.dusk.network.transfer` |
| `DuskTransferProgress` | `com.lzq.dusk.network` | `com.lzq.dusk.network.transfer` |

### `com.lzq.dusk.storage`（25 个公开类型）

| 类型 | 2.0 包 | 2.1 包 |
| --- | --- | --- |
| `DuskCryptoException` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.crypto` |
| `DuskCryptoException$CorruptedPayload` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.crypto` |
| `DuskCryptoException$DecryptFailed` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.crypto` |
| `DuskCryptoException$EncryptFailed` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.crypto` |
| `DuskCryptoException$KeysetUnavailable` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.crypto` |
| `DuskTink` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.crypto` |
| `DataStoreKeyValueStore` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `EncryptedKeyValueStore` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueCodec` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueCodecs` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueDecodeException` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueKey` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueKeyKt` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueStore` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `KeyValueStore$DefaultImpls` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `MemoryKeyValueStore` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.keyvalue` |
| `DuskStorageOptions` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.plugin` |
| `DuskStorageRuntime` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.plugin` |
| `StorageConfig` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.plugin` |
| `StoragePlugin` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.plugin` |
| `DuskJournalMode` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.room` |
| `DuskRoomFactory` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.room` |
| `DuskRoomSafety` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.room` |
| `DuskRoomSafetyConfig` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.room` |
| `DuskRoomViolation` | `com.lzq.dusk.storage` | `com.lzq.dusk.storage.room` |

### `com.lzq.dusk.compose`（12 个公开类型）

| 类型 | 2.0 包 | 2.1 包 |
| --- | --- | --- |
| `DuskComposeActivity` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.activity` |
| `DuskComposeAnchor` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.activity` |
| `DuskComposeAnchor$DefaultImpls` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.activity` |
| `DuskComposeBridgesKt` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.activity` |
| `DuskWindowWidthClass` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.activity` |
| `ComposableSingletons$DuskOverlayHostKt` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.overlay` |
| `DuskOverlayCollector` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.overlay` |
| `DuskOverlayHostKt` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.overlay` |
| `DuskOverlaySkin` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.overlay` |
| `DuskExposureTracker` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.screen` |
| `DuskScreenHostKt` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.screen` |
| `DuskAppThemeKt` | `com.lzq.dusk.compose` | `com.lzq.dusk.compose.theme` |

### `com.lzq.dusk.webview`（27 个公开类型）

| 类型 | 2.0 包 | 2.1 包 |
| --- | --- | --- |
| `DuskJsBridge` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsBridge$Companion` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsBridgeResult` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsBridgeResult$Handled` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsBridgeResult$Malformed` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsBridgeResult$RejectedOrigin` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsMessage` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskJsMessage$Companion` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.bridge` |
| `DuskSafeWebViewKt` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskSslDecision` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewController` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewController$Companion` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewDarkMode` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewDownloadHandler` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewDownloadRequest` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewFileChooserHandler` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewHooks` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewHost` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewPolicy` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewRecovery` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewRuntime` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewSettings` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViewTimeoutAction` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskWebViews` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `WebViewConfig` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `WebViewPlugin` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.core` |
| `DuskCustomTabs` | `com.lzq.dusk.webview` | `com.lzq.dusk.webview.tabs` |

### `com.lzq.dusk.testing`（7 个公开类型）

| 类型 | 2.0 包 | 2.1 包 |
| --- | --- | --- |
| `FakeDuskClock` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.fakes` |
| `FakeKeyValueStore` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.fakes` |
| `FakeNetworkMonitor` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.fakes` |
| `FakePermissionRequester` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.fakes` |
| `DuskEventRecorder` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.harness` |
| `DuskSequenceAssertions` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.harness` |
| `DuskTestHarness` | `com.lzq.dusk.testing` | `com.lzq.dusk.testing.harness` |

## 5. WorkManager 初始化迁移配方

宿主只需要在 `Application` 上实现 `Configuration.Provider`，并委托框架默认配置。下面是完整配方（15 行以内，含注释）：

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

实现 `Configuration.Provider` 后，宿主清单还必须移除默认的 `androidx.startup` 初始化器，否则 release 构建会被 WorkManager 的 Lint 规则阻断：

```xml
<provider
    android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup"
    tools:node="remove" />
```

这段会同时停用其他 App Startup 初始化器。依赖 App Startup 的宿主应放弃 `Configuration.Provider`，改用框架默认的按需初始化；库清单已经单独移除了 WorkManager 的初始化项。

要点：

- 只覆写 `workManagerConfiguration`，不要自己调用 `WorkManager.initialize`；重复初始化会抛 `IllegalStateException`。
- 需要接入依赖注入时，在 `Configuration.Builder` 上设置 `setWorkerFactory(...)`，框架自带的 `DuskDownloadWorker` / `DuskOperationWorker` 由默认工厂兜底。
- 不需要后台能力时可以不安装 `WorkPlugin`（或 `WorkConfig.enabled = false`），进程内不会创建 `WorkManager`。

## 6. 回退到 2.0.0

2.1 尚未发布时，回退就是把开发期依赖切回 2.0.0 并还原 import：

1. 依赖坐标版本改回 `2.0.0`；示例工程把 `examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate` 填成 `com.github.asasa868:DuskMVX:2.0.0`（见第 7 节）。
2. 按第 4 节对照表反向替换 import（新包 → 旧包）；根包类型无需改动。
3. 删除 2.1 新增能力的调用：`OfflineFirstResource`、`RetryPolicy`、`FeatureFlags`、`DuskUpdate` / `DuskUpdater`、`com.lzq.dusk.work.*`。
4. 移除宿主侧的 `Configuration.Provider` 与 `REQUEST_INSTALL_PACKAGES`（如果只为 2.1 能力添加）。
5. 宿主自己的 WorkManager 依赖保持原版本；2.0 不声明 WorkManager，不会与宿主冲突。
6. 全量编译并回归。

已经通过 2.1 入队的 WorkManager 任务在降级后由宿主自己的 WorkManager 接管；框架不再注册处理器，残留任务会因找不到处理器而失败。降级前应先调用 `DuskWork.cancelAll()` 或等待队列清空。

## 7. 发布前必须回填公开坐标

2.1 开发期，示例工程 `examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate` **留空**，通过 `includeBuild` 消费仓库内 `:dusk`，保证示例始终编译本地源码：

```properties
duskLocalCoordinate=io.github.asasa868:dusk-local:2.0.0
duskPublicCoordinate=
```

`2.1.0` 发布并通过 JitPack 校验后，必须把 `duskPublicCoordinate` 填回公开坐标，否则示例会继续消费本地复合构建：

```properties
duskPublicCoordinate=com.github.asasa868:DuskMVX:2.1.0
```

同时更新 README、CHANGELOG 与本文的版本说明；`:core:verifyPublishedCoordinate` 会校验当前解析到的依赖身份。

## 8. 相关文档

- [2.1 离线优先、应用内更新与后台任务](dusk-2.1-offline-first.zh-CN.md)
- [2.0 快速入门](dusk-2.0-quick-start.zh-CN.md)
- [1.7 → 2.0 迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)
- [发布执行手册](release.md)
