# DuskMVX 并发与线程安全契约

> 适用版本：2.12.0。范围覆盖 `:dusk` 与 `:dusk-ui` 的公开 API、公开回调、初始化配置冻结和线程安全注册表。AndroidX 线程注解是编译期与 Lint 契约，不改变 JVM 方法签名、二进制兼容性或运行时行为；同一入口以源码注解和 KDoc 为准。

## 一、线程标注约定

| 标注 | 含义 | 典型入口 |
| --- | --- | --- |
| `@AnyThread` | 可在任意线程调用；要么实现本身线程安全，要么对象是不可变只读快照 | `DuskMVX.initialize`、`DuskDI`、`DuskDefaultPlugins`、`DuskUriRouters`、`DuskCallCancellation`、`DuskPushClient`、`DuskStorageRuntime`、`DuskStorageOptions`、`DuskSession`、`DuskCookieJar`、`DuskTink`、`DuskRoomFactory`、`DuskWebViewSettings`、`DuskH5AccessPolicy`、`MemoryKeyValueStore`、`DuskErrorText`、`DuskUiErrorText` |
| `@MainThread` | 必须从 Android 主线程调用，通常与 Activity、生命周期、系统弹窗或主线程状态机绑定 | `DuskApplication`、`DuskComposeActivity`、`PermissionRequester`、`DuskCamera`、`DuskPlayer`、`DuskNavController`、`DuskWebViewController`、`DuskWebViews` 的真实 WebView 操作、`DuskAuth` 的凭据调用 |
| `@UiThread` | 必须在 Android UI 线程调用；Compose 组合入口统一使用该标注 | `DuskAppTheme`、`DuskSafeWebView`、`DuskH5Destination`，以及 `:dusk-ui` 中全部公开与内部 `@Composable` 函数 |
| `@WorkerThread` | 需要后台线程，或框架明确在后台串行执行期回调 | `DuskUpdater.install`、`DuskImages.readExif`、`DuskFrameAnalyzer.analyze`、`DuskOperationHandler.execute`、`DuskDebug.roomTables/roomRows`、`DuskStorageRuntime.debugTables/debugRows`、日志与埋点下游回调 |

公开配置对象和构建器不是线程安全对象时，不添加 `@AnyThread`：

- `DuskConfiguration.Builder`、`DuskNetwork.Builder`、`NetworkConfig` 以及各插件配置类只能在单一线程串行修改。
- `build()`、`snapshot()`、`install()` 读取配置后生成不可变快照；此后继续修改原 Builder 或配置对象，不会改变已构建客户端或已安装运行时。
- `DuskRoomFactory` 与 `DuskStorageRuntime.roomBuilder` 本身无状态，可按任意线程调用；它们传入、返回或经 `DuskStorageRuntime.configureRoom` 操作的 `RoomDatabase.Builder` 必须由单一线程串行持有，不能把 Builder 误当成跨线程共享对象。
- 多线程共享的应是构建产物、配置快照或只读数据对象，不应共享正在修改的 Builder。

`@AnyThread` 只描述线程安全边界，不承诺非阻塞。`DuskStorageRuntime.dataStore/keyValueStore` 首次取用可能创建目录与 DataStore，`DuskSession.encrypted` 与 `DuskTink.openAndroidKeyset` 首次访问 Android Keystore/SharedPreferences 也可能阻塞；对首帧或主线程延迟敏感时，宿主应把首次创建调度到后台线程，之后的实例可按各自契约复用。

### suspend 与 Flow

挂起函数和冷流入口通常不强制固定线程：调用与收集可以从调用方选择的上文发起，内部 I/O 或阻塞点由框架切换到对应调度器。因此不把普通 `suspend`、`Flow` 入口机械标成 `@MainThread` 或 `@WorkerThread`；确需线程约束的接口按实际契约单独标注并在 KDoc 说明。

示例：

- `DuskSseClient.events`、`DuskWebSocketClient.connect`、`DuskFileTransfer.download/upload`：返回冷流，取消收集即取消底层连接；流本身不绑定调用线程。
- `DuskImages.compress/rotateByExif`：可在任意线程进入，内部切换到 IO 调度器完成编解码与写盘；同步的 `readExif` 明确标为 `@WorkerThread`。
- `DuskAuth.signIn/signOut`、`DuskBiometric.authenticate`：虽然为挂起函数，但依赖前台 Activity 与系统界面，契约要求主线程发起。
- `DuskOperationHandler.execute`：由 WorkManager 的 Worker 在后台发起，标为 `@WorkerThread`；实现仍可在挂起函数内切换上下文。

## 二、初始化与配置边界

### 初始化

- `DuskMVX.initialize` 幂等且线程安全，可在任意线程调用；并发调用只会真正装配一次，并返回一致的脱敏快照。
- `DuskMVX.activateDeferred` 与 `DuskMVX.snapshot` 可在任意线程调用；初始化、延迟激活与快照共用全局互斥。
- 初始化失败时按逆序执行已登记回滚动作，回滚异常作为 suppressed 附加，随后复位容器状态，允许宿主修复配置后重试。
- `DuskDefaultPlugins` 使用锁保护注册表并按不可修改列表发布；`DuskUriRouters` 使用写时复制列表；`DuskDI` 使用并发映射与同步懒加载。
- 普通 `DuskPlugin.install` 在初始化线程执行，不能假设固定为主线程；插件应自行处理所接系统 API 的线程要求。

### 配置冻结

框架对公开配置统一采用「防御性复制 + 构建后可丢弃原配置」策略，不启用额外的 fail-fast 开关：

| 配置入口 | 冻结策略 |
| --- | --- |
| `DuskConfiguration.Builder` | `build()` 冻结操作列表、插件条目、来源、阶段与禁用清单；后续 Builder 修改不影响已构建配置 |
| `DuskNetwork.Builder` / `DuskNetworkOptions` | 复制成功码集合、拦截器列表与容灾策略中的 URL/失败类型集合；`build()` 后修改 Builder 不影响客户端 |
| `StorageConfig` / `DuskStorageOptions` | 安装时复制为不可变选项对象，不保留原配置引用 |
| `DuskMediaConfig` / `DuskWorkOptions` / `DuskCameraConfig` | `snapshot()` 复制为内部不可变选项，后续修改配置不影响运行时 |
| `DuskAuthConfig` | 安装时把允许的认证方式转换为位掩码，不保留可变集合引用 |
| `DuskNavigationConfig` | 复制深链列表、守卫列表与 H5 白名单；页面注册表是例外，它本身是线程安全可变注册表，按设计允许安装前后继续注册 |
| `WebViewConfig` | 复制允许协议集合为不可变策略 |
| `TelemetryConfig` | 安装时复制启停、同意、阈值与下游列表；之后修改配置或列表不影响运行中状态 |
| `DebugConfig` / `PushConfig` / `CrashConfig` / `FileLogConfig` | 安装时复制有效值；Crash 处理器与文件日志出口不读取原配置对象 |

需要重新配置运行时，应重新安装插件或重建对应客户端，而不是修改已安装的配置对象。初始化前的校验错误可能在尚无应用上下文时发生，此时资源解析回退稳定键，不读取可变全局 Locale。

## 三、能力线程规则

| 能力域 | 线程约定与关键入口 |
| --- | --- |
| 根门面与 DI | `Dusk.container/di`、DI 注册/查找/移除、`activateDeferred/snapshot` 可任意线程调用。Activity 跳转与返回、全局 Toast/浮层投递、主题与语言设置作为 UI 门面要求主线程；底层事件流与内部 Toast 兜底本身支持跨线程安全投递。 |
| 初始化与注册表 | `DuskMVX`、`DuskDefaultPlugins`、`DuskInitializationSnapshot`、`DuskCapabilityResetRegistry` 可任意线程读取或调用；插件配置 Builder 不属于线程安全对象。 |
| 存储 | `DuskStorageRuntime` 的策略查询、`keyValueStore/dataStore` 缓存获取、登记与 `reset` 使用进程内锁/原子量协调，可在任意线程调用；`DuskStorageOptions` 为不可变快照。`MemoryKeyValueStore`、`DataStoreKeyValueStore`、`EncryptedKeyValueStore` 可跨线程调用；`KeyValueStore` 的挂起与 Flow 入口不固定线程。`debugTables/debugRows` 同步读取 Room，标为 `@WorkerThread`；Room Builder 仍须单线程持有，Release 禁止主线程查询。`DuskTink` 的注册与原语/密钥集入口可跨线程调用。`ScopedStorageUriHelper` 的同步查询/拷贝必须后台调用。 |
| 会话 | `DuskCookieJar` 标为 `@AnyThread`，契约线程安全：内存快照读取、异步落盘、`loadForRequest/saveFromResponse` 与多域清除可并发；`loadForRequest/saveFromResponse` 在主线程不等待磁盘水合，挂起 `hydrate/flush` 用于确定性水合与关闭前确认。`DuskSession.encrypted` 可跨线程调用并创建独立会话容器，不共享内存 Cookie；首次打开 Keystore/DataStore 可能阻塞。 |
| 网络与流式 | `DuskNetwork`、`DuskNetworkOptions`、`DuskNetworkRuntime`、`DuskTokenAuthenticator`、`DuskSseClient`、`DuskWebSocketClient`、`DuskFileTransfer`、`DuskOkHttpUpdateDownloader` 可任意线程调用。HTTP 同步执行、SSE 读取、WebSocket 投递与文件传输的阻塞部分由内部或配置的 IO 调度器承担；取消从收集协程传播到连接。 |
| 安全与更新 | 更新编排器的 `check/download` 是挂起入口；`DuskUpdater.install(file[, info])` 会同步重算整包摘要并读取包信息，必须 `@WorkerThread`。校验失败只清理框架自有下载文件，宿主传入文件保持原样。 |
| 媒体 | `DuskMedia.createPlayer` 与 `DuskPlayer` 状态机方法要求主线程；`DuskPlayerSurface`、`DuskPlayerControls` 与 `DuskScanPage` 等 Compose 入口为 `@UiThread`。播放状态通过线程安全 `StateFlow` 发布。 |
| 相机 | `DuskCameraProvider.createCamera` 与 `DuskCamera` 的启动、停止、镜头、闪光、缩放、对焦、拍照、录像、分析器切换要求主线程；内部 `CameraXDuskCameraEngine` 与 `DuskUseCaseBinding` 的主线程状态由引擎独占，`DuskCameraCaptureOutput` 的输出选项与地址转换沿用主线程路径，EXIF 补齐挂起函数不绑定线程并在内部切到 IO。`DuskFrameAnalyzer.analyze` 在配置的分析执行器线程回调，标为 `@WorkerThread`。相机状态通过 `StateFlow` 发布。 |
| 导航 | `DuskNavigation` 的解析、配置刷新、配置状态与注册表查询可任意线程调用；挂载控制器、深链分发与 `DuskNavController` 返回栈操作遵守主线程约定。`DuskNavHost`、`rememberDuskNavController` 为 `@UiThread`；`DuskH5Destination` 等 Compose 入口统一为 `@UiThread`，`DuskH5AccessPolicy` 为不可变 `@AnyThread` 策略，`createDuskH5Bridge` 及其处理器在主线程执行。守卫在控制器的主线程协程作用域内串行执行，迟到结果按栈版本与关闭状态丢弃。 |
| WebView | `DuskWebViews.create/applySettings/release` 与内部 `createManaged` 的真实 WebView 操作必须在主线程执行；`policyFor` 可任意线程读取。`DuskSafeWebView` 等 Compose 入口为 `@UiThread`；JS 桥消息、文件选择与下载钩子回到主线程；`DuskWebViewPolicy` 与不可变 `DuskWebViewSettings` 为 `@AnyThread`，`DuskWebViewRecoveryBudget` 仅由主线程访问。 |
| 认证 | `DuskAuth.signIn/signOut` 与 `DuskBiometric.authenticate` 需要主线程和可用前台 Activity；`DuskBiometric.canAuthenticate` 可任意线程查询。`DuskAuthRuntime` 注册表可任意线程读取，未安装时返回安全不可用实现。 |
| 推送 | `DuskPush`、`DuskPushClient` 与 `PushRuntime` 可任意线程调用；注册、注销、令牌更新和关闭由锁保护。适配器 `register/unregister` 在主线程协程作用域执行；消息、点击事件通过 `Flow` 发布，回调线程由收集方调度器决定。 |
| 埋点 | `DuskTelemetry` 与 `TelemetryRuntime` 可任意线程调用；同意门控、代次与队列关闭保证旧状态不继续派发。`DuskAnalyticsSink.track` 与 `DuskCrashReporter.report` 在后台串行队列执行，标为 `@WorkerThread`，单出口异常不会阻断后续事件。 |
| 后台任务 | `DuskWork` 与 `DuskWorkRuntime` 可任意线程调用；`DuskOperationHandler.execute` 在 Worker 后台执行，标为 `@WorkerThread`。排队任务的幂等去重、取消、进度写入与通知由 WorkManager 和框架运行时协调。 |
| 调试 | `DuskDebug` 的状态查询、抓包清理、开关覆盖、Base URL 覆盖与诊断导出可任意线程调用；同步读取 Room 表/行的 `roomTables/roomRows` 标为 `@WorkerThread`。异步本地数据读取在 IO 调度器执行。 |
| 日志 | `DuskLog` 可在任意线程调用；`DuskLogSink.log` 由框架后台串行队列回调并标为 `@WorkerThread`。队列入队有序，慢出口不阻塞业务线程，队列满时丢弃新日志，关闭时可排空已接受任务。 |
| Activity 与 Compose | `DuskComposeActivity`、`DuskApplication` 的生命周期入口按主线程约定；所有 Compose 组合入口为 `@UiThread`。跨 Activity 跳转、关闭、返回、全局 UI 事件与主题/语言切换按主线程门面调用。 |
| 界面库 | `DuskUiErrorText.resolve`、主题快照导出与纯令牌计算可任意线程调用；`DuskFormController` 按主线程创建和更新；`:dusk-ui` 全部 `@Composable` 组件均为 `@UiThread`。 |
| 测试基座 | `DuskTestHarness` 的重置、快照、关闭与事件记录器可跨线程调用，重置和初始化共用进程级互斥；测试替身的进度时钟、内存存储与网络监视器线程安全。 |

## 四、回调线程、取消与关闭

### 回调线程保证

| 回调 | 线程约定 |
| --- | --- |
| `DuskLogSink.log`、`DuskAnalyticsSink.track`、`DuskCrashReporter.report` | 框架后台串行队列，标为 `@WorkerThread`；同一队列按入队顺序执行 |
| `DuskOperationHandler.execute` | WorkManager Worker 后台线程，标为 `@WorkerThread` |
| `DuskFrameAnalyzer.analyze` | `DuskCameraConfig.analyzerExecutor` 或框架单线程分析执行器，标为 `@WorkerThread` |
| `DuskPushChannelAdapter.register/unregister` | 主线程协程作用域，标为 `@MainThread`；具体挂起实现可自行切线程 |
| `PermissionRequester.request/onResult` | 主线程，与 `ActivityResultLauncher` 约束一致 |
| `DuskWebViewFileChooserHandler.onShowFileChooser` | 主线程；交给宿主的结果回调绑定当前视图实例且只能结算一次，新请求、替换客户端、释放或销毁会先以 `null` 结算底层 WebView 请求，迟到调用被忽略 |
| `DuskWebViewDownloadHandler.onDownloadRequest` | 主线程，与 `WebView.setDownloadListener` 回调一致 |
| `DuskNavGuard.intercept`、导航事件回调 | 控制器主线程协程上下文；回调抛错不破坏导航事务 |
| `DuskAuth` / `DuskBiometric` 系统交互 | 主线程发起，结果回到调用协程 |
| `DuskSseClient` / `DuskWebSocketClient` / `DuskFileTransfer` | 事件由冷流发射，收集线程由调用方上下文决定 |

### 取消、迟到回调与关闭

- **结构化并发**：内部协程作用域绑定调用方或组件生命周期；取消会向底层 HTTP、WebSocket、文件流与缓存读取传播，子失败不静默吞掉取消。
- **代次/epoch 丢弃旧结果**：`OfflineFirstResource`、`DuskTestHarness`、`TelemetryState`、导航恢复与 WebView 重建使用代次、栈版本或 epoch 识别迟到结果，旧结果不得覆盖新状态。
- **once / close 幂等**：`DuskCallCancellation`、`DuskPushClient`、播放器/相机释放、WebView 恢复预算、任务队列关闭和事件收集器均保证重复关闭或重复回调无副作用。
- **错误回滚**：插件初始化、下载临时文件、文件目标替换、测试基座重置采用补偿或回滚；补偿失败作为原错误的 suppressed 保留，不覆盖首要错误。
- **关闭后行为**：日志与埋点关闭时拒绝新任务并按策略排空已接受任务；推送关闭后注销已启动适配器并清空令牌；Flow 取消后不再向已取消收集者投递迟到事件。

## 五、并发测试矩阵与门禁

并发测试按风险分层，既有单测与新并发测试共同覆盖：

| 范围 | 测试关注点 | 主要位置 |
| --- | --- | --- |
| 初始化与配置 | 并发初始化只安装一次；并发 build/snapshot/install；构建后修改 Builder/配置/集合隔离；Crash/Logging 安装后引用隔离 | `ConfigurationConcurrencyTest`、`DuskInitializationConcurrencyTest`、现有插件测试 |
| 注册表 | `DuskDI`、`DuskUriRouters`、`DuskDefaultPlugins`、`DuskRouteRegistry` 并发读写与幂等 | `ConfigurationConcurrencyTest`、`DuskCoreConcurrencyTest` |
| 网络与取消 | 单飞刷新、取消释放等待者、`DuskCallCancellation` 注册/注销/触发竞态、流式传输取消 | `DuskNetworkConcurrencyTest`、`DuskCoreConcurrencyTest`、网络单测 |
| 状态与缓存 | `OfflineFirstResource` 同步启动/强刷、取消后的代次隔离、分页控制器单飞 | `DuskStateConcurrencyTest`、现有状态测试 |
| 推送、会话与观测 | 多通道注册/注销、Cookie 并发读写、日志/遥测有序派发与关闭排空 | `DuskPushClientConcurrencyTest`、`DuskCookieJarConcurrencyTest`、`DuskObservabilityConcurrencyTest` |
| 界面库 | 翻译解析并发、重组合成与主机生命周期约束 | `DuskUiErrorTextConcurrencyTest` 与 Compose UI 测试 |
| 文档与边界 | 文档代码块同源、相对链接、翻译键一致、UI/包边界 | `scripts/doc_snippets.py`、`scripts/check_translations.py`、`scripts/check_ui_boundaries.py`、脚本单测 |

本地提交与合流前至少执行以下门禁：

```bash
python3 scripts/check_ui_boundaries.py
python3 scripts/check_translations.py
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
python3 scripts/doc_snippets.py --check

# Windows 构建机转发
WBUILD_OWNER=<会话唯一标识> WBUILD_XMX=2g WBUILD_WORKERS=3 WBUILD_DAEMON_IDLE=7200000 \
  bash gradlew :dusk:testDebugUnitTest :dusk-ui:testDebugUnitTest \
  :dusk:duskApiCheck :dusk-ui:duskApiCheck
```

`duskApiCheck` / `dusk-ui:duskApiCheck` 必须保持零非预期 ABI 差异。AndroidX 线程注解使用 BINARY retention，不进入 Java 运行时反射结构，也不改变公开方法描述符；若 BCV 输出把注解记录为差异，应逐行确认仅为新增线程标注，不得顺手改动既有公开签名。

## 六、多进程边界

线程安全只解决**同一进程内**的并发访问，不等于跨进程共享内存。`DuskStorageRuntime`、`DuskSession`、`DuskCookieJar` 与 `DuskTink` 的 `@AnyThread` 契约都只在当前进程内有效；框架默认按进程隔离存储、会话密钥集与 DataStore 实例，`ProcessPolicy.MAIN_ONLY` 的插件不会在子进程重复装配。非主进程隔离路径、宿主自定义工厂责任、`DuskCookieJar` 的进程边界与 WorkManager 约束见[多进程边界与默认存储隔离](multi-process.zh-CN.md)。

跨进程共享登录态、配置或数据库时，应由主进程作为唯一所有者，通过 Binder/AIDL、`Messenger`、`ContentProvider` 或其他 IPC 路由请求；不要多个进程同时打开同一个 Preferences DataStore、Cookie 密文文件或 Room 数据库。
