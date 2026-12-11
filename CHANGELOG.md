# Changelog

当前公开版本为 2.0.0，于 2026-12-11 发布，公开坐标为 `com.github.asasa868:DuskMVX:2.0.0`（JitPack）。1.x 已封版于 1.7.0。Maven Central 渠道仍未核验。

## 2.0.0 — 2026-12-11

> 2.0 是与 1.x 不兼容的大版本。升级按[1.7 → 2.0 迁移对照表](docs/dusk-2.0-migration-from-1.7.zh-CN.md)逐项替换，暂时回退见[回退 1.7.0 指南](docs/dusk-2.0-rollback-to-1.7.zh-CN.md)。

### 制品与坐标

- 整个框架只发布唯一制品 `:dusk`，公开坐标为 `com.github.asasa868:DuskMVX:2.0.0`（JitPack）。仓库级坐标与 1.x 相同，只变版本号；移除的是 1.x 的 `ksp` 分类器与子模块坐标，不再需要 KSP 插件、`@AutoService` 服务文件或模块代理链。
- 包名由 `com.lzq.dawn.*` 改为 `com.lzq.dusk.*`，与 1.x 彻底隔离，迁移期可在同一进程共存并逐项替换；最低系统仍为 `minSdk 26`。
- 生产 POM 不含 Gson、RxJava、EventBus、MultiDex、AppCompat、Fragment、ViewBinding 与任何测试库；消费者混淆规则由 AAR 自带，宿主无需为框架新增规则。

### 初始化引擎

- 新增双槽合并的初始化引擎：内置插件默认全部添加并使用安全默认值，宿主自定义优先——`install` 覆盖同标识的默认配置，`replace` 整件接管内置实现，`disable` 摘除不需要的插件；`autoInstallDefaults = false` 进入全手动模式。
- 单层 `DuskApplication` 直接继承 `Application`，不覆写任何方法即可使用，只覆写 `configureDusk` 做增量定制；既有 `Application` 可调用 `DuskMVX.initialize`。初始化幂等且线程安全，按 `InitStage`（`STARTUP` / `DEFERRED`）两阶段与 `ProcessPolicy` 装配：插件默认在启动阶段安装，声明为延迟阶段的插件由宿主调用 `Dusk.activateDeferred()` 激活。
- `Dusk.snapshot()` 返回脱敏初始化快照，可读取每个插件的注册来源与耗时。

### 能力包

- core：`Dusk` 门面与可替换的 `DuskContainer`、零反射依赖容器 `DuskDI`（`put` / `lazyPut` / `factory` / `find`）、`DuskViewModel<S, E>`（不可变状态、一次性效果与 `SavedStateHandle` 进程恢复）、`PageController` / `PageListController`、强类型页面契约 `DuskActivityContract`、`PermissionRequester` 与 `NetworkMonitor`。
- network：组合式 `DuskNetwork` 取代继承式 `DawnNetWork`；信封字段由 `DuskEnvelopeFields` 声明，结果分为 `Success` / `ApiFailure` / `NetworkFailure` / `SerializationFailure`；JSON 改用 kotlinx.serialization；提供 `DuskSseClient`、`DuskWebSocketClient`、`DuskFileTransfer` 与并发单飞刷新的 `DuskTokenAuthenticator`。
- storage：`KeyValueStore` 与 `DataStoreKeyValueStore`（DataStore Preferences）、`EncryptedKeyValueStore`（Tink AEAD）与加密 Cookie 会话；Room 经 `DuskStorageRuntime.roomBuilder` / `configureRoom` 注册，Release 禁止主线程查询；存储实例在首次取用时才创建。
- compose：`DuskComposeActivity` 与全局浮层宿主 `DuskOverlayHost`，`Dusk.snackbar` / `dialog` / `showLoading` 统一投递；主题模式、逐应用语言与多 Activity 跳转走 `Dusk.themeMode` / `Dusk.setLocale` / `Dusk.to` 等门面。
- webview：`DuskSafeWebView` 由 Compose `AndroidView` 承载，`DuskWebViewPolicy` 默认拒绝混合内容、SSL 错误一律取消；提供 `DuskJsBridge`、渲染进程崩溃恢复与 `DuskCustomTabs` 兜底。
- testing：`com.lzq.dusk.testing` 是纯 Kotlin 测试基座，`DuskTestHarness` 按用例隔离全局状态，配套 `FakeKeyValueStore`、`FakeNetworkMonitor`、`FakePermissionRequester`、`FakeDuskClock` 与 `DuskEventRecorder`；该包随同一制品发布，但不带任何测试库依赖，宿主未引用时 R8 会整包裁掉（外部消费夹具实测 mapping 里 0 条），JUnit 4 规则与 JUnit 5 扩展的写法见快速入门。

### 移除的 1.x 能力

- 删除 `DawnBridge`、`RootApplication` / `BaseApplication` / `BaseApplicationLifecycle`、`ModuleApplicationProxy` 与 `:auto-service-ksp`。
- 删除 XML + ViewBinding 页面基类、Fragment 基类与 `BaseRepository`，页面改为 Compose + 多 Activity。
- 解除对 Gson、RxJava 3、EventBus、MultiDex、AppCompat / ViewBinding 的绑定；设备指纹、反射、Shell 与通知等工具不再内置，文件工具收敛为 `ScopedStorageUriHelper` 与标准库。逐项替代路径见迁移对照表第 8、11 节。

### 示例与文档

- 暮光阅读示例全量迁移到 2.0：单层 `DuskApplication` 只增量覆盖核心调试开关、日志、崩溃与网络，页面基于 `DuskComposeActivity` 与 `DuskOverlayHost`，接口经 `DuskNetwork` 执行，会话写入 Tink 加密存储，图片加载复用网络插件的 `OkHttpClient`。
- 新增 2.0 中文文档：[快速入门与迁移配方](docs/dusk-2.0-quick-start.zh-CN.md)、[1.7 → 2.0 逐项迁移对照表](docs/dusk-2.0-migration-from-1.7.zh-CN.md)、[从 2.0 回退到 1.7.0 指南](docs/dusk-2.0-rollback-to-1.7.zh-CN.md)；其中的代码块经 `scripts/doc_snippets.py --check` 与仓库内可编译源码同源绑定。
- 文档按 2.0 重写：README、接入路径与能力目录、发布执行手册与版本策略只描述 2.0；1.x 只保留迁移与回退两座桥，以及本文末尾的一段说明。

### 发布门禁

- 新增外部消费夹具 `scripts/fixtures/consumer-2.0` 与发布门禁 `scripts/release_gate.py`：候选清单绑定同提交的制品摘要、各模块测试报告与消费者证据。
- 受控发布工作流先完成候选校验、Android 17（API 37.2）设备回归与外部消费验证，经 `release` 环境人工审核后才创建同提交标签，并校验 JitPack 产物可下载。

### 验证

- 2.0.0-rc01 已于同日发布，标签指向提交 `128bf70`：JitPack 的 `pom` / `aar` / `-sources.jar` 可下载，不提供 `.module`，消费端回退到 POM；公开 AAR 的 SHA-256 为 `e0a36eccf60f906b1619f415d540a0c055221b6e329f62c8c9b233f4108e6c39`。
- rc01 的外部消费验证在隔离目录完成：外部消费夹具以 `https://jitpack.io` 为唯一 Dusk 仓库解析 `com.github.asasa868:DuskMVX:2.0.0-rc01`，单元测试、Debug 组装、R8 Release、单坐标、消费者混淆规则与 R8 裁剪校验全部通过，解析到的 AAR 与 JitPack 字节一致；POM 声明 27 条直接依赖，另在 `dependencyManagement` 导入 Compose BOM。
- R8 裁剪实测：`com.lzq.dusk.testing` 在 `mapping.txt` 中 0 条，未引用的 SSE / WebSocket / CustomTabs 被裁剪，映射到真实类名的 `com.lzq.dusk.` 框架类保留 63 个；`Dusk` 门面被 R8 内联后移除，不作为保留对照。
- 正式版 2.0.0 随本次提交发布；Android 17（API 37.2）设备回归由发布工作流在持续集成上执行，rc01 提交的候选作业通过。

## 1.x

1.x 已封版于 1.7.0：公开坐标 `com.github.asasa868:DuskMVX:1.7.0`，模块注册需要同坐标的 `ksp` 分类器；1.8 / 1.9 不再发布，`release/1.x` 冻结维护，只接受严重缺陷与安全修复。1.0.0 至 1.7.0 的逐版本条目保留在标签 `1.7.0` 处的 CHANGELOG，主线不再维护 1.x 的用法、验证与发布记录。
