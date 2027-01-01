# Changelog

当前公开版本为 [2.11.5](https://github.com/asasa868/DuskMVX/releases/tag/2.11.5)，可从 JitPack 获取。Maven Central 渠道仍未核验。

## 2.12.0（候选，尚未发布）

当前源码候选继续提供主库和可选界面库。已发布坐标及示例默认依赖仍为 2.11.5。宿主调整见 [2.11 → 2.12 升级指南](docs/dusk-2.12-upgrade-from-2.11.zh-CN.md)。

- **多语言**。库内维护默认中文和全量英文。新增可本地化异常与双库文案解析。初始化配置校验在应用未绑定时报告诊断键和动态参数。取消原四项内置德文译文，保留资源名及宿主覆盖能力。
- **启动和会话**。示例异步恢复会话。Cookie 主线程读取已发布快照，写入进入队列，后台首次访问可等待恢复。
- **内部边界和可靠性**。清理根门面依赖豁免，按职责拆分大文件，收紧流式请求、媒体调用工厂、导航结果、认证和文件选择的生命周期，日志与遥测采用有界后台队列。
- **构建维护**。整理告警和翻译校验，以发布产物校验主库 AAR 压缩。继续沿用现有工具链和双制品布局。
- **并发与进程**。配置在初始化阶段构建并冻结，回调遵循各能力的线程约定。明确识别的子进程默认隔离 DataStore 和加密 Cookie。补充有界并发和双进程回归覆盖。

## 2.11.5 — 2026-12-29

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.5) 于 2026-12-29T03:40:36Z（北京时间 2026-12-29 11:40）完成，非草稿、非预发布、最新 Release，归档 8 个附件。标签 `2.11.5` 指向 `7ccc17f5fd78bee192e10db5c29c08f219f70e89`（当前 master 在其后含门禁修复提交 `b4647ae0`）。[受控发布工作流 52432172145](https://github.com/asasa868/DuskMVX/actions/runs/52432172145)（提交 `7ccc17f5`）的 candidate-linux、ui-consumers-windows、starter、candidate 作业均成功，`release` 环境人工审批通过；release 作业创建同提交标签后，因门禁尚未忽略 JitPack 注入的 `inceptionYear` 元数据而在模块 POM 字段比对处失败。标签受规则集保护且已指向候选提交 `7ccc17f5`，未移动标签；修复提交 `b4647ae0`（`fix(release): 忽略 JitPack 注入的 POM 起始年份`）修正归一化与测试后，使用修复后的 `release_gate.py jitpack` 对同一候选证据和标签 `2.11.5` 复核通过，随后通过草稿上传 8 个候选附件并公开 Release，附件 SHA-256 与候选逐字节一致。JitPack 构建状态 `ok`，模块 `dusk`、`ui`；两个 AAR 与源码包和 Release 附件逐字节一致。详见[发布记录](docs/release.md#2115--2026-12-29)。

本次补丁收口 2.11.x 的正确性与发布可信度，公开 API/ABI 不变。

- **会话与存储**：统一 Cookie 快照、入队与落盘回执的顺序，旧快照不能覆盖登出状态；DataStore 批量提交并传播 IO 异常，flush 等待最新修改落盘。
- **相机与后台任务**：相机启动按代次隔离，stop/release/取消后旧启动不再发布 Ready；Work 补入队回执、按业务键取消与缺处理器/永久失败分类。
- **插件与推送**：安装前按进程校验有效依赖图；推送按绑定身份隔离解绑与回滚，部分注册至多注销一次。
- **示例**：深链、编号链接、旧入口与宽屏详情统一阅读会话归属；离线正文按结构判定验证/登录/错误页，拦截结果不写缓存、不覆盖有效缓存。
- **界面库**：修正 RTL 滑块拇指二次镜像；高对比自定义皮肤在构造时校验六个底色，保留合法透明色。
- **发布**：JitPack 双库 AAR/源码/模块 POM 同物校验、独立公钥验签与 Central staging 检查、性能证据绑定候选 SHA、Maven Central 429 有限退避重试。

## 2.11.4 — 2026-12-28

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.4) 于 2026-12-27T21:46:35Z（北京时间 2026-12-28 05:46）完成，非草稿、非预发布。标签 `2.11.4` 指向 `9136b4a19599c139f336e81333d658e67564f798`。[受控发布工作流 52158509984](https://github.com/asasa868/DuskMVX/actions/runs/52158509984) 的 attempt 1、2 因 Maven Central 限流（HTTP 429）失败，attempt 3 全部作业通过；设备门禁（相机权限分轮与自检）、候选清单、JitPack 校验与发布均通过。JitPack 构建状态 `ok`，模块 `dusk`、`ui`；两个 AAR 与源码包和 Release 附件逐字节一致。详见[发布记录](docs/release.md#2114--2026-12-28)。

本次补丁汇总自 2.11.3 以来的方案 A 内部重构。主库与界面库的公开 API/ABI 未变，现有宿主无需迁移。

- **主库**统一 WebView 视图生命周期管理，在视图销毁时取消待执行任务。网络层共享配置快照和默认调用工厂，统一登记流式请求与下载的取消操作。抽出 Worker 未就绪时的处理策略、失败编码和相机录像状态机，隔离迟到回调。调试模块拆分诊断遮罩与抓包缓存。
- **界面库**解耦主题与设计令牌的对比度计算，弹窗与页面骨架通过组件插槽复用布局。
- **暮光阅读示例**用收藏状态机隔离不同会话，以 `FeedReducer` 统一列表状态更新。阅读路由共用文章引用，支持进程重建后恢复阅读。离线正文缓存增加容量上限与淘汰策略，拒绝缓存验证页和登录页。相机实验页补齐首次授权流程。
- **构建与验证**增加依赖边界门禁，合并双库发布产物校验逻辑。持续集成和发布候选分别检查示例的公开坐标和源码依赖，补齐源码单测、界面库 Release 单测与设计令牌导出校验。

## 2.11.3 — 2026-12-25

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.3) 于 2026-12-25T12:44:59Z（北京时间 2026-12-25 20:44）完成，非草稿、非预发布。标签 `2.11.3` 指向 `905b38ed33bba343670fe787d659ad0dc833db60`。[受控发布工作流 51778467424](https://github.com/asasa868/DuskMVX/actions/runs/51778467424) 的 candidate-linux 首次因 Maven Central 限流（HTTP 429）失败，重跑失败作业后全部通过。2423 项测试零失败、零错误、零跳过。JIT 与 Baseline Profile 启动中位数分别为 2260.644379 ms 和 2222.523481 ms，均低于预算。`release` 环境经人工审批后完成标签创建、JitPack 校验与发布，归档 8 个附件。发布后 JitPack 门禁通过，7 个公开制品 URL、聚合依赖与构建状态均已核验，详见[发布记录](docs/release.md#2113--2026-12-25)。

2.11.3 为 2.11.2 的缺陷修复与网络/示例写法升级版本，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.2 兼容。

### 网络与示例

- 默认 Retrofit 服务支持直接声明 `suspend fun banners(): DuskHttpResult<List<Banner>>` 和 `Call<DuskHttpResult<T>>`，原有 `Call<T>` 和直接返回 `T` 的挂起函数仍可使用。新写法复用现有 `callFactory`、域名容灾、调试 Base URL、信封解析、错误分类和运行时观测。取消挂起请求会取消底层传输并向调用方传播取消。自定义 `retrofitFactory` 仍由宿主配置。
- HTTP 2xx 响应中，若业务码表示失败且 `data` 不符合成功模型，声明式接口优先返回 `ApiFailure`。手工调用 `DuskNetwork.execute` 保留原行为，继续校验 `data` 并返回 `SerializationFailure`。补充了 CallAdapter 回归测试和接入文档。
- 新增运行时依赖 `org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0`，用于读取 Kotlin 泛型及嵌套类型的可空信息，替代开发阶段使用的完整 `kotlin-reflect`。相同构建配置下，玩安卓示例的 Release APK 从 6,892,483 字节增至 6,991,223 字节，增加 98,740 字节（约 99 KB）。
- 玩安卓示例的 54 个接口及其调用点迁移到强类型结果。只有路径动态指定的 `get(path)` 保留 `JsonElement` 作为结果中的数据类型。

### 缺陷修复

- `PageListController.close()` 只取消控制器自己的任务，保留宿主作用域。加载任务在启动前取消或启动失败时也会复位忙态。重试沿用失败时的动作和目标页，刷新失败后重试仍执行刷新。补充分页控制器和界面回归测试，启用 `dusk-ui` 的 Release 单元测试。
- `DuskCookieJar` 恢复会话时，任一域读取失败或取消都保留原有完整快照，并向调用方传播取消。内置 `PermissionRequester` 支持撤销排队中的挂起请求，启动异常会回传给对应等待者，后续请求可继续执行。
- 更新下载与普通文件下载共用写入流程，每次请求独占同目录临时文件，优先原子替换目标，文件系统不支持时回退到普通替换。移除常驻锁表，保留 `PART_SUFFIX` 常量的二进制兼容性。更新示例、消费夹具和教程将安装前的整包复验移至后台线程。
- 测试基座在重置或关闭时默认释放已安装的调试、推送、埋点、后台任务和认证运行时，避免状态跨用例残留。主题导出改用内部密封类型，两种格式的导出字节与既有基线一致。
- 玩安卓与 starter 的阅读业务模板逐条跳过损坏记录，兼容读取旧分区，仅在显式更新时迁移到具名字段。外层数据损坏或版本未知时仍报错，读取不会覆盖原快照。

## 2.11.2 — 2026-12-24

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.2) 于 2026-12-25T02:59:13Z（北京时间 2026-12-25 10:59）完成，非草稿、非预发布。标签 `2.11.2` 指向 `ed3b92525f99cbddc13c367a493b155c375132f7`。[受控发布工作流 51705656964](https://github.com/asasa868/DuskMVX/actions/runs/51705656964) 的 candidate-linux 首次因 Maven Central 返回 HTTP 429 失败。重跑失败作业后，candidate-linux、ui-consumers-windows、starter、candidate 与 release 均成功。2335 项测试零失败、零错误、零跳过（主库 1892、dusk-ui 154、buildSrc 19、候选消费者 16、Android 17 示例设备回归 120、UI 夹具 52、运行观测宿主 82）。JIT 与 Baseline Profile 两项启动基准中位数分别为 1647.88 / 1623.63 ms，均低于 3400 / 3200 ms 预算。`release` 环境经人工审批后完成标签创建、JitPack 校验与发布，归档 8 个附件。发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0）。

2.11.2 为 2.11.1 的编译告警清理版本，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.1 兼容。

### 构建与清理

- Kotlin 编译告警：基线 211 个唯一告警点/128 文件，188 条通过迁移现行 API 修复；26 个唯一点/5 文件（必须覆写的弃用成员、CrashPlugin 的 Thread.id、TRIM_MEMORY 常量、Robolectric 旧 NetworkInfo 夹具）按「不强制压制」口径保留告警；未新增 `@Suppress`/`@SuppressLint`/`tools:ignore`，仅 6 处编译器要求的 `@OptIn(ExperimentalCoroutinesApi::class)`。
- Compose 测试规则迁移到 `junit4.v2`（dusk、dusk-ui、示例 app/core 与三个夹具）；键盘焦点用例显式配置 Keyboard 输入模式。
- 弃用 API 迁移：Adaptive 用 `currentWindowAdaptiveInfoV2()`、Exif 用 `getLatLong()`、Tink 用 RegistryConfiguration 与预定义 AES256_GCM 参数、Room 显式 `dropAllTables=true`、Slider 用 `rememberSliderState`、`DuskInputField`/`DuskPasswordField` 改状态式文本输入（公开 API/ABI 不变）、图标用 AutoMirrored 版本等。
- Gradle 构建脚本：dusk/dusk-ui 共 10 处 `val x by tasks.registering(...)` 改为显式 `tasks.register<T>(name)`，`--warning-mode all` 下本仓库来源弃用告警为零；AndroidManifest 合并告警 1 条保留（WorkManager 按需初始化的 `remove` 指令不可删）。

## 2.11.1 — 2026-12-24

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.1) 于 2026-12-24T12:53:24Z（北京时间 2026-12-24 20:53）完成，非草稿、非预发布。标签 `2.11.1` 指向 `795ece40e9ccb20e968eb70d1b3f5796409adac4`。[受控发布工作流 51569179521](https://github.com/asasa868/DuskMVX/actions/runs/51569179521) 的 candidate-linux、ui-consumers-windows、starter、candidate 与 release 作业均成功，包含 2335 项测试（主库 1892、dusk-ui 154、buildSrc 19、候选消费者 16、Android 17 示例设备回归 120、UI 夹具 52、运行观测宿主 82）与 2 项启动基准（预算 3400 / 3200ms，实测中位 1739.99 / 1495.84ms）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。发布后以同标签和完整提交运行 `release_gate.py jitpack`，7 个公开制品 URL、聚合依赖与构建状态门禁通过（退出码 0）。

2.11.1 为 2.11.0 的缺陷修复与行为收紧版本，公开 API 与 `dusk/api/dusk.api` 未变，保持与 2.11.0 兼容。

### 修复

- **核心与调试**：`FeatureFlags` 并发覆盖与刷新不再丢更新；初始化快照并发读取一致；手动模式不再丢失 `replace`；API 33+ 语言默认值以系统语言为准；旧调试面板本地数据读取异常隔离并限制展示数量；旧 Room 调试读取不再重开已关闭数据库并截断大字段；`DuskUpdater.check` 校验失败不推进检查时间；`DuskContainer.reset` 卸载活动追踪器；诊断导出脱敏覆盖路径令牌、fragment、更多敏感键名与多种正文格式；`reportCrash` 未同意时丢弃；抓包缓冲新增 8 MiB 载荷预算。
- **网络、认证与流式**：Base URL 改写保留原始编码查询串；401 并发刷新失败按入口序号共享，取消不记失败；WebSocket 慢消费改为背压且终态事件必达；SSE 保留 last event ID、清理事件类型并派发空 data；同目标并发文件传输按 `.part` 互斥；`DuskNetworkOptions.interceptors` 构造时冻结；`clearState` 不再吞取消；容灾与调试 Base URL 覆盖接入 SSE、文件传输、更新下载、后台下载与 WebSocket 握手。
- **存储、后台、下载、推送与会话**：系统任务路径新增初始化 Provider，Worker 未就绪时重试；取消协程立即取消 OkHttp 调用；206 响应校验 `Content-Range`；下载进度节流；`content://` 目标失败后清空已写入内容；下载失败日志脱敏；并发下载通知 ID 互不重复；首次 hydrate 前 `clear` 清理残留密文键；Cookie 匹配按路径长度降序；推送事件不再丢失、取消异常不再被吞；`KeyValueDecodeException` 消息不再含原始值；下载目标地址长度上限 2048。
- **相机与媒体**：对焦坐标按控件像素换算；播放器退后台暂停与回前台恢复；录像中切换镜头与更换分析器延后到录像结束；屏幕方向变化跟随；取景画面与播放画面离场解绑；`startWithPermission` 默认沿用最近一次镜头；启动前缩放延后生效；录像启动失败清理等待句柄；取景画面重组不再重建相机会话；录像失败回调按归属回报。
- **导航、Compose、WebView 与测试**：WebView 策略与回调对已有实例实时生效；H5 `dusk.finish` 字符串载荷保留 JSON 引号，结果解码失败跳过并上报；守卫导航串行化并随宿主作用域取消；渲染进程崩溃恢复上限；默认加载遮罩阻断交互；`applySettings` 沿用视图策略；`FakeNetworkMonitor` 状态一致；崩溃恢复遵守首帧门闩；测试基座重置覆盖导航、相机与媒体运行时。
- **运行观测面板**：相对时间与墙钟 `HH:mm:ss` 并列；零帧与少帧显示中性“样本过少”；趋势图无帧采样桶断开留空、图例回退到最近有帧桶；RTL 下数值单位固定从左到右；标题随内容滚动、页签与操作按钮吸顶，2.0 字号首屏可见 2 张指标卡；插件状态使用中文名；告警两行紧凑展示；缓存说明合并并保留标题括注；暂停时冻结快照、标注“已暂停”并禁用刷新，继续后重开采样窗口；本地数据与开关值默认遮罩并配本区显隐按钮。
- **暮光阅读示例**：离线阅读切篇正文串扰；可撤销提示被打断后重复执行；收藏离线队列并发读改写；深链文章页永久占位；正文离线资源驻留上限；收藏夹分页上限；调试面板页新增运行观测页签。
- **文档约束**：`DuskNetworkOptions`、`NetworkPlugin` 与 `DuskNetwork.Builder.retrofitFactory` 的 KDoc 明确传入自定义工厂后不经过框架默认 Retrofit 的 `callFactory` 包装，域名容灾切换、调试 Base URL 覆盖与默认转换器不生效；工厂另建客户端时 Cookie、超时、日志与抓包等默认 OkHttp 配置同样不应用，网络策略由宿主自行负责，更新下载等非 Retrofit 通道不经过该工厂。
- **构建、脚本与 CI**：`wbuild.py` 安装任务守卫识别 Gradle 缩写；`check_translations.py` 覆盖 `dusk-ui`；`Invoke-Wbuild.ps1` 参数不经 shell 二次解释；`release_gate` 策略校验限定 GitHub Actions 应用 ID、区分组织与个人仓库并校验仓库名条件；`fetch_jitpack` 永久失败立即返回；`verify_central` 解析 POM 坐标；`doc_snippets` 文档必须归类；`check_page_alignment` 按各装载段自身对齐检查；`release.yml` 候选门禁补齐译文、页对齐、视觉基线与 starter 作业。

### 安全

- 诊断导出脱敏名单扩充并遮罩 URL 路径令牌与 fragment，无法解析的 URL 整条隐藏。
- 更新下载关闭跨协议重定向，https→http 跳转不跟随并按下载失败处理。
- Cookie 容器新增容量上限：单域 100 条、总数 500 条、单条名称加值不超过 4096 字节，超限淘汰最旧并只记一条警告日志。
- `EncryptedKeyValueStore` 文档明确关联数据与键名直接拼接的边界，调用方不得让两者边界重叠（加密格式不变）。
- 发布标签必须与版本号完全一致，`v` 前缀一律拒绝；规则集校验限定 GitHub Actions 应用 ID 并校验仓库名条件。

### 行为变化

- Worker 在运行时未就绪时由立即失败改为按退避重试，最多 10 次后失败；插件显式关闭仍直接失败。
- 库清单新增 `DuskWorkInitProvider`：此前使用过后台能力的应用，冷启动时会在 `Application.onCreate` 之前初始化 WorkManager。
- 根 `clean` 与发布候选目录清理改走系统回收站，回收不可用时任务失败并保留目录。
- 发布标签必须与版本号完全一致（不再接受 `v` 前缀）。
- 相机帧分析器抛异常不再让相机进入 Error：记录一条警告并停止向该分析器投递帧，重新注册即可恢复。
- `examples/starter` 自带 `ui-modules` 副本，不再引用 `../wanandroid`。
- Cookie 容器新增上限与淘汰规则（见「安全」）。
- 更新下载不跟随跨协议重定向（见「安全」）。
- 206 响应校验更严格；`content://` 目标写入失败后清空内容且不保留原内容；下载进度通知改为每个下载一条、最多每 200 毫秒刷新一次。
- 推送事件有订阅者时改为背压，长期不消费的订阅者会阻塞后续分发；订阅前到达的事件在首个订阅者出现后补发一次。
- H5 `dusk.finish` 字符串载荷保留 JSON 引号；结果解码失败复用 `onDecodeError` 上报并跳过该条。
- 相机 Error 为粘性态；录像中 `setLens` 与需要重绑的 `setFrameAnalyzer` 延后到录像结束后生效；`startWithPermission` 不传镜头时沿用最近一次选择。
- 播放器缓冲中退后台同样暂停，后台中的显式播放/暂停/停止回前台后不被覆盖。
- 崩溃恢复待处理时首帧门闩最多等待 2000 毫秒。
- 调试面板页默认展示运行观测页签，旧调试面板保留为第二个页签。

### 构建与发布

- 根 `clean` 与 `dusk`/`dusk-ui` 候选目录清理改走系统回收站（Windows 使用 `IFileOperation` + `FOFX_RECYCLEONDELETE`，非交互会话同样进入回收站）。
- 发布标签必须与版本号完全一致；`release.yml` 候选门禁补齐译文、页对齐、视觉基线与 `starter` 作业。
- `examples/starter` 自带 `ui-modules` 副本，可独立复制与构建。
- `wbuild.py` 默认在构建成功后把闲置超过 7 天的历史快照送入系统回收站；`WBUILD_SNAPSHOT_KEEP_DAYS` 可改为正整数天数，或设为 `0`/`off`/`false`/`no` 关闭回收，非法值提示后跳过且不删快照；异常退出遗留的 `.part` 报告包送入回收站。
- 移除遗留 1.x 工具 `coverage_report.py` 及其离线单测（其依赖的 `dawn/api/dawn.api` 在 2.x 不存在）；2.x 接口基线以 `dusk/api/dusk.api` 与 `dusk-ui/api/dusk-ui.api` 为准。
- `check_translations.py` 默认同时检查 `dusk` 与 `dusk-ui`；`doc_snippets.py` 要求文档明确归类；`check_page_alignment.py` 按各装载段自身对齐校验。

## 2.11.0 — 2026-12-24

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.11.0) 于 2026-12-23T18:39:37Z（北京时间 2026-12-24 02:39）完成，非草稿、非预发布。标签 `2.11.0` 指向 `64b60f4269cdf687505cdf4807ce9eb31a0ef1d8`。[受控发布工作流 51383614172](https://github.com/asasa868/DuskMVX/actions/runs/51383614172) 的 candidate 与 release 作业均成功，包含 1910 项测试（主库 1473、dusk-ui 154、buildSrc 14、候选消费者 16、Android 17 示例设备回归 120、UI 夹具 52、运行观测宿主 81）与 2 项启动基准（预算 3400 / 3200ms，实测中位 2308.72 / 2166.36ms）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。

仅兼容新增，沿用 :dusk/:dusk-ui，不新增发布制品、不升大版本；SDUI 顺延 2.12。升级见[2.10 → 2.11](docs/dusk-2.11-upgrade-from-2.10.zh-CN.md)。

- 主库：新增 DuskRuntimePanel(modifier) 与 DuskDebug.registerRoomPreviewOrder(database, table, column)。四分区只读观测，复用既有采集与已创建实例；状态区分未提供/未初始化/错误/部分可用，默认全值遮罩且显隐仅会话内存。Release 保留公开 ABI、DEBUG_TOOLS=false 零激活，旧 DuskDebugPanel 保留。见[运行观测](docs/dusk-2.11-runtime-observation.zh-CN.md)。
- 界面库：新增 DuskSkin/DuskSkins、DuskTokenSet 及结构令牌、DuskSkinTheme/DuskUiSkinTheme、duskThemeTokens/duskThemeGlassColors；接线现有组件/模板的主题用途，旧公开常量仍代表默认值，旧主题与构造器保留。高对比/减少动效/48dp 下限及玻璃 opt-in/降级保持。见[主题](docs/ui/theme.md)。
- 设计与预览：DuskThemeExport.snapshot/toJson/toTokensStudioJson、只读 DuskThemeSnapshot、DuskThemePreviewConfig/DuskThemePreview；自有 schema v1 与 Tokens Studio legacy、确定性导出/check/golden。预览无容器/系统观察者、强制静态玻璃，内部画廊不公开。见[令牌](docs/ui/tokens.md)与[预览](docs/ui/preview.md)。
- 消费与门禁：第二个非阅读 consumer-ui-studio，完整皮肤/独立两格式 golden、36 项测试/16 张 Windows 图；core 扩展至 16 项并保留原 8 图。依赖正反例、ui_fixture_evidence、release_gate schema 2、CI/release Linux+Windows 证据及独立主库 Debug/Release 宿主接入，原归档消费/R8 门禁保留。见[验证](docs/ui/verification.md)与[操作](docs/dusk-2.11-operations.zh-CN.md)。
- 发布与消费：聚合坐标为 `com.github.asasa868:DuskMVX:2.11.0`；按需使用模块坐标 `com.github.asasa868.DuskMVX:dusk:2.11.0` 与 `com.github.asasa868.DuskMVX:ui:2.11.0`，版本统一为 `2.11.0`。两库的公开 AAR 和源码包均与 Release 附件逐字节一致，主库与 UI 的 AAR 摘要与发布候选清单一致；公开消费复验通过了 2.4、2.6、2.7 旧宿主，摘要见[渠道记录](docs/release.md#2110--2026-12-24)。
- 验证边界：发布候选与受控发布工作流已实际运行并通过，合流后的库测试、Lint、ABI、包边界、双平台 UI 证据、示例设备回归与启动基准均以同一发布提交完成；Tokens Studio 实际插件导入、真机 GPU 实时模糊、长时功耗/开销未验，API26–29 复制 fd 无 CLOEXEC，部分目录竞态/取消/异常专项未穷尽。详细限制随对应文档保留。

## 2.10.0 — 2026-12-22

[正式发布](https://github.com/asasa868/DuskMVX/releases/tag/2.10.0) 于 2026-12-22T09:53:23Z（北京时间 2026-12-22 17:53）完成，非草稿、非预发布。标签 `2.10.0` 指向 `c016cbdd8744a58141946dda69514f4c527aaf83`。[受控发布工作流 51020337921](https://github.com/asasa868/DuskMVX/actions/runs/51020337921) 的 candidate 与 release 作业均成功，包含 971 项测试（dusk 710、dusk-ui 111、buildSrc 14、候选消费者 16、Android 17 示例设备回归 120）与 2 项启动基准（预算 3400 / 3200ms，实测中位 1349.19 / 1356.74ms）；release 环境经人工审批后完成标签、JitPack 校验与发布，归档 8 个附件。

- 阅读业务解耦（P1）：`dusk-ui` 移除 `com.lzq.dusk.ui.modules.*` 下 35 个非生成 API 类型/容器、10 个顶层函数和 1 个 Compose 生成容器，不再提供业务兼容壳；账号、消息、收藏、历史、搜索、设置、`RecordStore` 与 96 张视觉基线迁到不发布的示例内部模块 `examples/wanandroid/ui-modules`，新包根为 `com.example.duskmvx.wanandroid.ui.modules`。迁移见[2.9 → 2.10 迁移指南](docs/dusk-2.10-upgrade-from-2.9.zh-CN.md)。
- 自绘组件与默认主题（P2）：标准组件改为 Compose Foundation 自绘的 Apple/HIG 风格，默认主题改为中性系统色，默认无玻璃、无暮光品牌；Material3 仅保留 `ColorScheme`、`MaterialTheme`、`LocalContentColor`、`Shapes`、`Typography`、`MotionScheme`、亮暗/动态色构造等数据与互操作白名单。`DuskTheme`、`DuskUiTheme`、`DuskBrandTheme`、`DuskBrandPalette` 与 `duskContrast` 保留核心入口。
- 玻璃主题显式 opt-in（P2/P3）：新增 `DuskGlassTheme(enabled = true)`，支持嵌套关闭；默认标准组件不绘制玻璃，需要恢复旧视觉时在主题外层显式启用。四种 `DuskGlassMaterial`、策略、背景取样、手动 `duskGlass`/`duskPressEffect` 和降级规则继续保留，未新增 `dusk-ui-skin` 或发布坐标。
- 桌面小组件（P2）：`DuskWidgetLink` 不再硬编码 `#14564D` 背景和白色内容色，新增可选 `backgroundColor`/`contentColor` 参数，省略时回退 `GlanceTheme.colors.surface` 与 `onSurface`；旧 3 参数 JVM 构造入口保持兼容。
- 布局修复与验证（P3）：修复 `DuskBottomBar` 在受高度约束槽内扩张并挤占正文的问题；新增独立的非阅读消费夹具 `scripts/fixtures/consumer-ui-core`（14 项测试、8 张中性/玻璃截图）及 `scripts/check_ui_boundaries.py`（8 项离线单测），锁定业务、示例、M3 控件与发布模块边界。
- 文档（P4）：新增通用界面库文档 [`docs/ui/`](docs/ui/README.md)、暮光阅读示范 [`docs/showcase/wanandroid/`](docs/showcase/wanandroid/README.md) 和[迁移指南](docs/dusk-2.10-upgrade-from-2.9.zh-CN.md)，并给 2.5–2.9 旧界面文档补充历史导航。
- 发布与消费：聚合坐标为 `com.github.asasa868:DuskMVX:2.10.0`；按需使用模块坐标 `com.github.asasa868.DuskMVX:dusk:2.10.0` 与 `com.github.asasa868.DuskMVX:ui:2.10.0`，版本统一为 `2.10.0`。两库的公开 AAR 和源码包均与 Release 附件、发布前候选逐字节一致；公开消费复验通过了 2.4、2.6、2.7 旧宿主，摘要见[渠道记录](docs/release.md#2100--2026-12-22)。

## 2.9.0 — 2026-12-19

- 界面库新增玻璃材质、主题与可读性选项、排版与动效令牌，并统一输入控件导航与七套页面模板；暮光阅读界面同步改版，详见[2.9 界面指南](docs/dusk-2.9-ui.zh-CN.md)。既有 DuskTheme、DuskUiTheme、DuskBrandTheme 和组件调用保持兼容。
- 聚合坐标为 `com.github.asasa868:DuskMVX:2.9.0`；按需使用模块坐标 `com.github.asasa868.DuskMVX:dusk:2.9.0` 与 `com.github.asasa868.DuskMVX:ui:2.9.0`，版本统一为 `2.9.0`。
- 标签指向 `7d23d60`。受控工作流 [50448829422](https://github.com/asasa868/DuskMVX/actions/runs/50448829422) 的 candidate 通过 970 项测试（库与界面库单测 710 / 110、buildSrc 14、候选消费者 16、Android 17 示例设备回归 120）与 2 项启动基准（预算 3400 / 3200ms，实测中位 2344.44 / 2160.43ms）；release 环境人工审批后发布成功。
- 两库的公开 AAR 和源码包均与 Release 附件、发布前候选逐字节一致，公开消费复验与摘要见[渠道记录](docs/release.md#290--2026-12-19)。

## 2.8.0 — 2026-12-17

- A 线补齐窗口分栏、折叠姿态、键鼠输入、字号和本地化能力，详见[适配指南](docs/dusk-2.8-adaptation.zh-CN.md)。B 线新增画廊、播放控件、扫码、通知、桌面小组件和快捷方式，详见[媒体与系统体验](docs/dusk-2.8-media.zh-CN.md)。
- [从 2.7 升级](docs/dusk-2.8-upgrade-from-2.7.zh-CN.md)可保留原页面和依赖入口。聚合坐标为 `com.github.asasa868:DuskMVX:2.8.0`；按需使用模块坐标 `com.github.asasa868.DuskMVX:dusk:2.8.0` 与 `com.github.asasa868.DuskMVX:ui:2.8.0`，版本统一为 `2.8.0`。
- 标签指向 `d79309f`。发布前本地收口通过 Android 14 库设备测试 11 项、示例设备测试 112 项，均零失败、零错误、零跳过；96 张截图逐像素一致，双渠道候选和五组旧宿主门禁通过。正式发布提交的受控工作流 [49978435560](https://github.com/asasa868/DuskMVX/actions/runs/49978435560) 通过 Android 17 设备回归与候选门禁，人工审批后发布作业成功。
- 两库的公开 AAR 和源码包均与 Release 附件逐字节一致，公开消费复验与摘要见[渠道记录](docs/release.md#280--2026-12-17)。

## 2.7.0 — 2026-12-15

- 界面库新增可独立接入的[业务模块](docs/dusk-2.7-modules.zh-CN.md)，涵盖账号、消息、收藏、历史、搜索和设置等页面。[晨读模板](docs/dusk-2.7-starter.zh-CN.md)演示登录、离线阅读和整页替换。
- 调试源码支持性能面板、灰度分流复现与脱敏诊断包。详见[问题定位](docs/dusk-2.7-operations.zh-CN.md)和[运行依赖与权限复核](docs/dusk-2.7-compliance.zh-CN.md)。
- [从 2.6 升级](docs/dusk-2.7-upgrade-from-2.6.zh-CN.md)可保留原页面和依赖入口。聚合坐标为 `com.github.asasa868:DuskMVX:2.7.0`，单独引入模块时统一使用 `2.7.0`。
- 标签指向 `165c8c3`。106 项设备回归全部通过。两库的公开 AAR 和源码包均与发布附件逐字节一致，旧宿主复验和摘要见[渠道记录](docs/release.md#270--2026-12-15)。

## 2.6.0 — 2026-12-14

- 主库新增可选的崩溃恢复页、调试版主线程阻塞与慢帧告警，并支持保存分页游标。配置与启动性能验证见[可靠性与启动预算](docs/dusk-2.6-reliability.zh-CN.md)。
- 界面库新增步骤与评分组件、表单校验与首个错误定位、品牌主题和骨架屏。示例及无障碍、截图测试见[进阶界面组件](docs/dusk-2.6-ui.zh-CN.md)。
- 2.5 项目可保留聚合入口或模块坐标，将版本统一改为 `2.6.0`。详见[升级指南](docs/dusk-2.6-upgrade-from-2.5.zh-CN.md)。
- 标签指向 `cae8ec3`。主库与界面库的公开 AAR 和源码包均与发布附件逐字节一致，摘要见[渠道记录](docs/release.md#260--2026-12-14)。

## 2.5.0 — 2026-12-14

- 主库新增页面四态、分页刷新和状态恢复能力。相较 2.4.0，主库接口基线新增 61 行，无删除。
- 可选的 [dusk-ui](docs/dusk-2.5-ui.zh-CN.md) 提供主题、组件和七个页面模板。暮光阅读新增组件画廊，列表、详情与设置页改用界面库。
- 沿用普通仓库级依赖的项目可升级至 `com.github.asasa868:DuskMVX:2.5.0`，该入口传递引入主库与界面库。仅需主库时选 `com.github.asasa868.DuskMVX:dusk:2.5.0`，单独声明 `com.github.asasa868.DuskMVX:ui:2.5.0` 会自动引入同版主库。使用 `@aar` 或禁用传递依赖时请按[升级指南](docs/dusk-2.5-upgrade-from-2.4.zh-CN.md)切换。
- 标签指向 `a774fdf`。两个模块的公开 AAR 与源码包均和发布附件逐字节一致，摘要见[渠道记录](docs/release.md#250--2026-12-14)。

## 2.4.0 — 2026-12-14

> 2.4.0 是 2.3.2 的次版本：公开 API 只增不减（`dusk.api` 相对 2.3.2 新增 522 行基线、0 删除），没有包移动或改名。公开坐标 `com.github.asasa868:DuskMVX:2.4.0`（JitPack）。

### 状态

- 已发布：2026-12-14（UTC 2026-12-13T18:17:45Z，北京时间 2026-12-14 02:17），标签 `2.4.0` 指向提交 `7fb7c7f`；GitHub Release 已发布（非草稿、非预发布），见 https://github.com/asasa868/DuskMVX/releases/tag/2.4.0 ，JitPack 构建通过。
- 发布验证：同提交 `7fb7c7f` 的发布运行 [49141695455](https://github.com/asasa868/DuskMVX/actions/runs/49141695455) 成功，候选与发布两个作业均通过；release 作业经人工审核后创建标签、轮询 JitPack 通过并创建 Release。
- 公开 `Dusk-2.4.0.aar` 1458030 字节，SHA-256 `f5e80a2ef291856dcbfed2e98a400cb58d58be1ca6e582e14379c9e5c2bf066d`；`Dusk-2.4.0-sources.jar` 352186 字节，SHA-256 `9817f7430a23d739df556e8fd41e20898a81ab01a13403d0d30dc80fb957cd6e`；二者与 JitPack 逐字节一致；JitPack 服务端不提供 `.module`（HTTP 404），消费端回退到 POM；POM 依赖 51 条（50 条直接依赖 + 1 条 Compose BOM 受管导入）与发布附件、仓库内候选三者一致。Release 附件归档 `Dusk-2.4.0.module`（15789 字节）与 `Dusk-2.4.0.pom`（11396 字节）。
- 发布前验证（本工作树，同提交）：`:dusk:test` 648 例（0 失败 / 0 错误 / 7 例 POSIX-only FileProvider 用例按设计跳过，macOS 本机补跑 13 例全通过）、Lint（0 错误，19 条 Warning / 4 条 Hint）、BCV（`duskApiCheck` 零漂移）、包边界（210 个源码文件）、`buildSrc:test`（9 例）、`assembleRelease`；`verifyCandidate` JITPACK 形态（20 个文件 / 51 条依赖）；`consumer-2.4` 外部消费夹具（单测 14 例、R8 与混淆规则校验）；examples 仓库内复合构建（`:core` 119 例、`:app` 7 例、Debug / R8 Release / Lint / 基准与配方模块）；文档同源校验（17 份文档，漂移 0、断链 0）与发布脚本测试（89 例）。
- 设备回归：Android 8.0 / 14 / 17（API 26 / 34 / 37）三台标准模拟器各 103 条用例零失败、零错误、零跳过。API 34 首轮受长时会话启动未稳干扰出现 2 条与本改动无关的时序失败，冷启动后整套复跑全通过。

### 新增能力

- session：加密 Cookie 会话 `DuskCookieJar`——密文落盘、密钥集在 Android Keystore、多域隔离，直接实现 OkHttp `CookieJar` 契约，取代宿主自建持久化。
- network：域名容灾 `DuskFailoverPolicy`——主域连接失败按声明顺序切备用域并保留路径 / 查询 / 请求头，切域强制 `Cache-Control: no-store`；非幂等请求不重放但仍开熔断，冷却期跳过主域并半开探测恢复。另有仅 Debug 生效的抓包观察者与 Base URL 覆盖钩子。
- core：通知渠道与分组 `Dusk.notifications()`；通用文件分享 `Dusk.share()`（独立 FileProvider 子类 + 临时读授权）；URI 路由注册表与导航深链桥。
- media：图片压缩与 EXIF 读取 `DuskImages`，输出统一写入 `cache/dusk-images`，原图只读不改写。
- telemetry：强类型埋点总线 `Dusk.telemetry()`——两阶段同意门控（同意前事件丢弃且不回填）、Compose 曝光统计、JankStats 与 TTFD（仅在已同意且前台时挂载）。
- push：厂商无关推送抽象 `Dusk.push()`——`DuskPushChannelAdapter` / `DuskPushMessage` / `DuskPushClient` 契约与 `DEFERRED` 插件，激活前零注册并按队列排队。
- debug：调试能力包 `Dusk.debug()`——脱敏导出、本地数据面板、DataStore 与 Room 登记枚举；`Core.debug=false`（Release）时全部关闭，不登记钩子、不建缓冲、枚举返回空。
- 工程配方（示例与文档，不进入制品）：Baseline Profile 与冷启动宏基准模板、MMKV `KeyValueStore` 基准与 16 KB 页对齐结论、Hilt + KSP `@IntoSet` 示范、定位 / 分享 / 支付 `DEFERRED` 插件模板、Bugly / Crashlytics 与推送适配器配方；暮光阅读示例接入全部 2.4 能力的可运行演示。

### 兼容性

- 公开 API 只增不减，`duskApiCheck` 基线新增 522 行、零删除；无包移动或改名，2.3.2 的调用点无需改动。
- 未配置任何 2.4 能力时行为与 2.3.2 一致：容灾关闭、埋点未同意即丢弃、推送未激活、调试仅在 Debug 变体生效。
- 无新增权限；通知权限仍由宿主在需要时声明并申请 `POST_NOTIFICATIONS`。
- 会话数据格式为 Tink 密文，回退到 2.3.2 后没有读取方，需要清空会话并让用户重新登录。

## 2.3.2 — 2026-12-12

> 2.3.2 是 2.3.1 的补丁版本：公开 API 零删除、零改名（`duskApiCheck` 基线不变），只修复评审总表遗留的 2 项 P2 缺陷。公开坐标 `com.github.asasa868:DuskMVX:2.3.2`（JitPack）。

### 状态

- 已发布：2026-12-12（UTC 2026-12-12T20:00:08Z，北京时间 2026-12-13 04:00），标签 `2.3.2` 指向提交 `cde8f84`；GitHub Release 已发布（非草稿、非预发布），JitPack 构建通过，公开 AAR 与 `-sources.jar` 与 Release 附件逐字节一致。
- 发布验证：同提交 `cde8f84` 的发布运行 [49015730638](https://github.com/asasa868/DuskMVX/actions/runs/49015730638) 成功，候选与发布两个作业均通过；release 作业经人工审核后创建标签、轮询 JitPack 通过并创建 Release。
- 变更范围：2 项 P2 缺陷修复——成功码集合在配置边界冻结；阿拉伯语等 RTL 语言随 `appLocales` 切换布局方向（示例清单 `supportsRtl` 与文档同步）。
- 发布前验证（本工作树）：`:dusk` 单测（523 用例，0 失败 0 错误，2 例仅 POSIX 的 FileProvider Uri 用例按设计跳过并在 macOS 本机补跑通过）、Lint（0 错误，20 条 Warning/Hint）、BCV（`duskApiCheck` 零 diff）、包边界（169 个源码文件）、`buildSrc:test`（9 用例）、`assembleRelease`；`verifyCandidate` JITPACK 形态（20 个文件，版本 `2.3.2`）；examples 仓库内复合构建 Debug；文档同源校验（14 份文档，漂移 0、断链 0）与发布脚本测试（89 用例）。
- 设备回归：Android 8.0 / 14 / 17（API 26 / 34 / 37）三台标准模拟器各 99 条用例零失败、零错误、零跳过；新增阿拉伯语 RTL 用例在 API 26 进程语言与 API 37 `LocaleManager` 两条路径均通过。API 34 首次整套运行受长时模拟器会话残留状态干扰出现 2 条与本改动无关的时序失败，冷启动后单路复跑 99 条全部通过。

### 缺陷修复

- network：`DuskNetworkOptions` 在构造边界把 `successCodes` 复制为独立集合，初始化后修改传入的可变集合不再改变运行时判定；`DuskNetwork.Builder`、`NetworkConfig.snapshot()` 与 `newBuilder()` 都经该边界，无需逐点重复拷贝。
- compose：`DuskAppTheme` 显式设置语言时按 `TextUtils.getLayoutDirectionFromLocale` 解析 `LocalLayoutDirection`，阿拉伯语等 RTL 语言随 `appLocales` 自动镜像；跟随系统时保持环境默认方向。示例清单声明 `android:supportsRtl="true"`，库清单不声明，避免与宿主清单合并冲突。

### 兼容性

- 公开 API 零删除、零改名，`duskApiCheck` 基线不变；布局方向解析为 `internal` 函数，不新增公开 API。
- 最低系统仍为 API 26；无新增权限。

## 2.3.1 — 2026-12-12

> 2.3.1 是 2.3.0 的补丁版本：公开 API 零删除、零改名（`duskApiCheck` 基线不变），只刷新依赖并修复评审发现的 19 项缺陷（评审清单中 Room 的 Builder 参数一项被重复提出，只计一次）。公开坐标 `com.github.asasa868:DuskMVX:2.3.1`（JitPack）。

### 状态

- 已发布：2026-12-12（UTC 2026-12-12T16:29:35Z，北京时间 2026-12-13 00:29），标签 `2.3.1` 指向提交 `d483513`；GitHub Release 已发布（非草稿、非预发布），JitPack 构建通过，公开 AAR 与 `-sources.jar` 与 Release 附件逐字节一致。
- 发布验证：同提交 `d483513` 的发布运行 [48994890483](https://github.com/asasa868/DuskMVX/actions/runs/48994890483) 成功，候选作业覆盖唯一制品编译 / 单测 / Lint / 包边界 / 接口基线、examples、Android 17（API 37.2）设备回归与 `consumer-2.3` 外部消费夹具。
- 发布前验证（本工作树）：`:dusk` 单测（523 用例，0 失败 0 错误，2 例仅 POSIX 的 FileProvider Uri 用例按设计跳过并在 macOS 本机补跑通过）、Lint（0 错误）、BCV、包边界（169 个源码文件）、`buildSrc:test`、`assembleRelease`；`verifyCandidate` Maven（25 个文件）与 JitPack（20 个文件）两形态；examples 本地复合构建 Debug + R8 Release；文档同源校验（14 份文档，漂移 0、断链 0）与发布脚本测试。
- 设备回归：Android 8.0 / 14 / 17（API 26 / 34 / 37）三台标准模拟器各 20 个套件共 98 条用例零失败、零错误、零跳过。
- 专项真机验证：API 35 上两个本地端口构造跨域 iframe 调用 JS 桥被拒（修复前 iframe 消息会进入桥）、`chrome://crash` 真实杀掉渲染进程后旧实例脱离视图树且重建实例可继续加载；API 26 上同一 iframe 用例验证老内核的 token 兜底通道（子框架拿得到原生对象但消息被拒）。

### 依赖刷新

- Kotlin 2.4.21 → 2.5.0（Compose 编译器与 serialization 插件同步），KSP 2.3.14 → 2.3.15。
- Compose BOM 2026.11.01 → 2026.12.00。
- kotlinx-serialization 1.9.0 → 1.13.0；Tink 1.18.0 → 1.24.0；androidx-webkit 1.14.0 → 1.18.0；androidx-browser 1.9.0 → 1.10.0。
- Retrofit 2.12.0 → 3.0.0（对 2.x 二进制前向兼容，最低 OkHttp 4.12，本仓库使用 5.5.1，调用点无改动）；Hilt 2.60.1 → 2.61。
- 示例：uiautomator 2.3.0 → 2.4.1、Coil3 3.6.3 → 3.7.0；Gradle Wrapper 9.9.2 → 9.9.4（发行包 SHA-256 校验通过）。

### 缺陷修复

> 评审清单共 20 条；其中 Room 的 `allowMainThreadQueries` / `fallbackToDestructiveMigration` / `autoCloseTimeoutMillis` 一项在第二批被重复提出（第一批已修复），去重后实际修复 19 项。

#### P1

- core：媒体与更新改用各自的 FileProvider 子类，同一 authority 下不再共用一个提供者。
- core：延迟激活失败后重试会重新安装已回滚的插件，不再把「已回滚」当成「已完成」。
- storage：命名 DataStore 按（应用上下文 + 名称 + 工厂）复用同一实例，重复获取不再各建一份。
- permission：并发权限请求按调用顺序排队、同一时刻只有一个请求在途，每个回调都能拿到自己那次请求的结果，先发起的协程不再永久挂起。
- webview：JS 桥拒绝跨域 iframe 冒充主页面——内核支持 `WebMessageListener` 时按消息真实来源校验，否则退化为「只有主框架持有随机 token」的通道；宿主页面 `DuskNative.postMessage(raw)` 写法不变。
- update：显式传入更新信息安装时先校验更新信息（https、摘要格式、版本号）并重算文件 SHA-256，四类非法输入一律以 `VERIFICATION_FAILED` 拒绝。
- network：`allowNullData` 只在目标类型可空时允许空业务数据，非空类型遇到空数据返回明确失败，不再把 null 塞进非空类型。

#### P2

- storage：Room 的 `allowMainThreadQueries` / `fallbackToDestructiveMigration` / `autoCloseTimeoutMillis` 真正落到 Builder（评审重复提出的同一项，复核后无需改动）。
- camera：解绑只摘除本引擎绑定的用例，不影响其他引擎。
- camera：录像终结失败时以异常完成并回报 `RECORDING_FAILED`，不再静默卡住。
- navigation：H5 拦截状态跟随白名单策略变化，拒绝↔允许都会真正卸载/重建。
- core：清除自定义语言时恢复最新系统语言。
- work：下载半成品按「地址 + 目标 Uri + 期望摘要 + 请求头」完整身份分文件，同一 `.part` 的并发写入串行化。
- webview：渲染进程崩溃后取消加载超时、摘掉客户端、脱离视图树并销毁旧实例，重复崩溃不再累积。
- compose：页面宿主重组后调用最新的 `onEffect` / `onExposure` 回调，曝光仍按页面键只上报一次。
- network：上传进度包装转发 `isDuplex`，双工请求体不再被降级成普通请求体。
- navigation：目的地结果 Saver 改用长度前缀编码，键与载荷含 NUL 也能完整往返。
- core：任意网络丢失都统一重算全局连通状态，仍有 Wi-Fi / 蜂窝 / VPN 可用时保持已连接并更新传输类型。

#### P3

- webview：清空自定义 UA 恢复系统默认值。

### 兼容性

- 公开 API 零删除、零改名，`duskApiCheck` 基线不变；新增行为均为内部实现或可选参数。
- 仅 `webview` 的 JS 桥在极老内核（支持不了 `WebMessageListener`）上要求页面脚本在文档加载完成后调用桥；常规宿主页面写法不变。
- 最低系统仍为 API 26；无新增权限。

## 2.3.0 — 2026-12-12

> 2.3 是源码级不兼容的次版本：`navigation` / `auth` / `media` / `work` / `camera` 五个能力包按功能拆分为子包（共 119 条公开类型、6 条顶层函数 FQCN 变化，只移动不改类名和成员签名），新增 `com.lzq.dusk.media` 与 `com.lzq.dusk.camera` 能力包。升级与包映射见[2.2 → 2.3 升级指南](docs/dusk-2.3-upgrade-from-2.2.zh-CN.md)与[2.2 → 2.3 包结构映射](docs/dusk-2.3-package-mapping.zh-CN.md)，新能力用法见[2.3 媒体播放与相机能力](docs/dusk-2.3-media-camera.zh-CN.md)。

### 状态

- 已发布：2026-12-12（UTC 2026-12-12T12:34:23Z，北京时间 2026-12-12 20:34），标签 `2.3.0` 指向提交 `2109e58`；JitPack 构建通过，公开 AAR 与 `-sources.jar` 与 Release 附件逐字节一致。
- 发布验证：同提交 `2109e58` 的候选作业在发布工作流内通过——`:dusk:verifyCandidate`（Maven 与 JitPack 两形态）、`consumer-2.3` 外部消费夹具（版本 `2.3.0`，含单测、Debug、R8 Release、单坐标、POM 依赖、消费者混淆规则与 R8 裁剪）、Android 17（API 37.2）设备回归与候选清单绑定（运行 [48971483661](https://github.com/asasa868/DuskMVX/actions/runs/48971483661) attempt 2）。
- 设备回归（M4 / M4fix）：Android 8.0 / 14 / 17（API 26 / 34 / 37）三台标准模拟器完成全套设备回归，每台 20 个测试套件共 98 条用例全部通过（0 失败、0 错误、0 跳过）；媒体设备验证改用纯音频样本（AAC LC / 44.1 kHz / 单声道 / M4A，Range 206）以规避无 GPU 模拟器 H.264 软解不稳定，保持播放状态机、503 错误映射与恢复、音频焦点抢占与恢复、SimpleCache 缓存复用及播放画面断言全覆盖；系统受保护广播 `ACTION_AUDIO_BECOMING_NOISY` 不在设备端保留必跳过用例，由 `:dusk` 的 Robolectric 单元测试 `DuskAudioFocusControllerTest.becomingNoisyBroadcastInterruptsPlayback` 覆盖。

### 新增能力

- media：基于 Jetpack Media3 的 `DuskPlayer` 不可变 `StateFlow` 状态机（`Idle` / `Buffering` / `Ready` / `Ended` / `Error`，错误态不再被内核后续回调覆盖）、倍速 0.5–3.0、进度夹取；强制复用宿主 `OkHttpClient` 透传请求头；进程级单例 `SimpleCache` 边播边缓（默认 256 MB，支持 MP4 / HLS / DASH）；音频焦点、`ACTION_AUDIO_BECOMING_NOISY` 拔耳机暂停与 `ProcessLifecycleOwner` 退后台自动暂停/恢复；统一五类错误映射 `DuskMediaError`；Compose 承载 `DuskPlayerSurface` 与后台会话服务基类 `DuskMediaSessionService`。
- camera：基于 Jetpack CameraX 的 `DuskCamera` 状态机与 Compose 取景 `DuskCameraPreview`（前后摄切换、闪光模式、设备范围缩放夹取、归一化点击对焦）；`start` / `startWithPermission` 联动 `PermissionRequester`，缺权限直接进入 `DuskCameraError.PERMISSION_DENIED`；拍照与录像写入 Scoped Storage `MediaStore`（`Pictures/Dusk` / `Movies/Dusk`）并在 API 26–28 走专属目录与 `${applicationId}.dusk.media` FileProvider（不申请旧存储权限），拍照自动补齐缺失 Exif 方向；零 SDK 帧分析 SPI `DuskFrameAnalyzer` / `DuskFrame`（单帧背压 YUV_420_888，不捆绑 ML Kit / ZXing 原生 `.so`）。

### 行为变化

- 包结构重排：`navigation` / `auth` / `media` / `work` / `camera` 五个平铺能力包按功能拆子包，包根只保留入口 facade（`verifyPackageBoundaries` 新增门禁校验）。
- `DuskBuiltInPlugins` 默认集合新增 `MediaPlugin` 与 `CameraPlugin`（`InitStage.STARTUP`），安装期只冻结配置，不创建播放器、缓存、相机提供方或分析线程；不需要时可显式 `disable`。
- POM 新增 `api` 依赖 `androidx.media3:media3-session:1.11.1`（供 `DuskMediaSessionService` 子类编译可见）；新增 `implementation` 依赖 `media3-exoplayer` / `hls` / `dash` / `datasource-okhttp` / `ui`、`lifecycle-process`、`camera-core` / `camera2` / `lifecycle` / `video` / `view` / `compose`、`androidx.exifinterface`（POM 中为 `runtime` 作用域）；`media3-transformer`、Cast、Cronet、ML Kit 与 ZXing 均不引入。
- 库清单新增合并项：`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`CAMERA`、`RECORD_AUDIO`、`<uses-feature android:name="android.hardware.camera.any" android:required="false" />` 与 `${applicationId}.dusk.media` FileProvider；只拍照不录像的宿主可通过 `tools:node="remove"` 移除 `RECORD_AUDIO`。

### 兼容性

- **源码级不兼容**：2.2 公开 API 仅在包路径上移动（119 条公开类型、6 条顶层函数，成员签名与语义未改），升级按[2.2 → 2.3 包结构映射](docs/dusk-2.3-package-mapping.zh-CN.md)替换 import；`duskApiCheck` 对既有成员保持稳定并增量纳入 media/camera 契约。
- 最低系统仍为 API 26；无新增旧存储权限。
- 回退到 2.2.0 按[升级指南第 5 节](docs/dusk-2.3-upgrade-from-2.2.zh-CN.md#5-回退到-220)执行。

### 示例与文档

- 暮光阅读示例落地媒体实验室与相机实验室验证页，并已把 `examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate` 回填为公开 `com.github.asasa868:DuskMVX:2.3.0`，examples 任务按公开坐标模式验证。
- 新增中文文档：[2.3 媒体播放与相机能力](docs/dusk-2.3-media-camera.zh-CN.md)、[2.2 → 2.3 升级指南](docs/dusk-2.3-upgrade-from-2.2.zh-CN.md)与[2.2 → 2.3 包结构映射](docs/dusk-2.3-package-mapping.zh-CN.md)；代码块同源绑定到外部消费夹具 `scripts/fixtures/consumer-2.3`。
- 发布工作流 `.github/workflows/release.yml` 候选消费夹具切换至 `consumer-2.3`。

## 2.2.0 — 2026-12-12

> 2.2 是源码级兼容的次版本：2.1 公开 API 零删除、零改名，新增 `com.lzq.dusk.navigation`、`com.lzq.dusk.auth` 与 `com.lzq.dusk.compose.media`。升级步骤见[2.1 → 2.2 升级指南](docs/dusk-2.2-upgrade-from-2.1.zh-CN.md)，新能力用法见[2.2 导航、H5、后端路由与认证](docs/dusk-2.2-navigation-auth.zh-CN.md)。

### 状态

- 已发布：2026-12-12（UTC 2026-12-11T23:56:24Z），标签 `2.2.0` 指向提交 `a5f21c0`；JitPack 构建通过，公开 AAR 与 Release 附件逐字节一致。
- 发布验证：同提交 `a5f21c0` 的候选作业在发布工作流内通过——`:dusk:verifyCandidate`（Maven 与 JitPack 两形态）、`consumer-2.2` 外部消费夹具（版本 `2.2.0`，含单测、Debug、R8 Release、单坐标、POM 依赖、消费者混淆规则与 R8 裁剪）、Android 17（API 37.2）设备回归与候选清单绑定。
- 设备回归：Android 8.0 / 14 / 17（API 26 / 34 / 37）三台标准模拟器各 10 个 instrumented 用例全部通过，覆盖深链冷启动、分栏、H5 互跳、后端配置门控、认证降级、无权限选图与语言切换持久化。

### 新增能力

- navigation：基于 Navigation 3 的强类型返回栈 `DuskRoute` / `DuskNavController` / `DuskNavHost`，默认列表-详情分栏；守卫链（`DuskNavGuard`，重定向上限 8、异常按取消处理）、结果回传（`DuskRouteResult` + `results(serializer)`）与进程重建恢复。
- navigation：零正则深链 `DuskDeepLink` 与 `DuskNavigation.handleDeepLink`，外部入口交给宿主 Activity；H5 一等目的地 `DuskH5Route` / `DuskH5Destination`，白名单与 WebView 策略取交集、域外默认拒绝，JSBridge `dusk.navigate` / `dusk.finish` 与原生互跳。
- navigation：后端路由配置 `DuskRouteConfigSource` / `DuskRouteConfig` 三级合并（远端 > 缓存 > 默认，每级独立校验、失败静默回退），页面开关与 `minAppVersion` 门控；「页面 + 参数」指令 `DuskRoutePayload` / `DuskRouteRegistry` / `DuskRoutePayloadDecoder`，有参、无参与未知页面收敛到同一解析器。
- auth：`DuskAuth.signIn` 凭据登录与 `DuskBiometric` 生物识别；公开契约只使用自有模型，`androidx.credentials` / `androidx.biometric` 为内部实现依赖；取消、无凭据、无提供方、锁定与安全更新缺失统一映射为结果，不抛异常。
- compose：`DuskPhotoPicker` 系统选图配方（单选 / 多选，不申请存储权限）；`Dusk.setAppLocales` / `Dusk.appLocales` 逐应用语言列表。

### 行为变化

- `DuskBuiltInPlugins` 默认集合新增 `NavigationPlugin` 与 `AuthPlugin`；安装期只冻结配置，不创建返回栈、不读磁盘、不发起请求，不需要时可显式 `disable`。
- `Dusk.setLocale` 语义保持，内部转调 `setAppLocales`；API 33 及以上写入 `LocaleManager`，低版本写进程默认语言并由 `DuskAppTheme` 的本地化资源处理。
- `DuskAppTheme` 的本地化实现不再替换 `LocalContext`，只提供本地化 `LocalResources` / `LocalConfiguration`，语言切换不再破坏 `ActivityResultRegistryOwner`。
- POM 新增 `api` 依赖 `androidx.navigation3:navigation3-runtime:1.2.2`、`androidx.navigation3:navigation3-ui:1.2.2`；`lifecycle-viewmodel-navigation3`、`adaptive-navigation3`、`androidx.credentials`、`androidx.biometric` 为内部实现依赖，POM 中为 `runtime` 作用域、不进入消费端编译类路径。
- 使用分栏 `ListDetailSceneStrategy` 的宿主需自行声明 `androidx.compose.material3.adaptive:adaptive-navigation3:1.3.0`。

### 兼容性

- 2.1 公开 API 零删除、零改名；`duskApiCheck` 二进制兼容基线只增不减。
- 最低系统仍为 API 26；无新增权限。
- 回退到 2.1.0 按[升级指南第 5 节](docs/dusk-2.2-upgrade-from-2.1.zh-CN.md#5-回退到-210)执行，无需数据迁移。

### 示例与文档

- 暮光阅读示例落地 Nav 3 分栏、`dusk://article/{id}` 深链、H5 帮助页互跳、后端路由与三种页面指令、无密登录降级、Photo Picker 与语言切换。
- 新增中文文档：[2.2 导航、H5、后端路由与认证](docs/dusk-2.2-navigation-auth.zh-CN.md)、[2.1 → 2.2 升级指南](docs/dusk-2.2-upgrade-from-2.1.zh-CN.md)；代码块同源绑定到新增外部消费夹具 `scripts/fixtures/consumer-2.2`。
- 设备用例加固：`AccountDeviceTest` 点击行内编辑/删除前先等该行进入语义树、编辑弹层关闭后才继续，删除后同时等界面行消失，消除「后端状态先于界面就绪」造成的偶发超时。
- 发布工作流的候选消费夹具切换到 `consumer-2.2`；`consumer-2.0` 与 `consumer-2.1` 继续保留兼容验证。

## 2.1.0 — 2026-12-12

> 2.1 是源码级不兼容的次版本：公开包按能力子域重排，168 个公开类型的 FQCN 变化（只移动，不改类名与成员签名）。升级按[2.0 → 2.1 升级指南](docs/dusk-2.1-upgrade-from-2.0.zh-CN.md)批量替换 import；新能力用法见[2.1 离线优先、应用内更新与后台任务](docs/dusk-2.1-offline-first.zh-CN.md)。

### 状态

- 已发布：2026-12-12（UTC 2026-12-11T16:46:44Z），标签 `2.1.0` 指向提交 `5574108`；JitPack 构建通过，公开 AAR 与 Release 附件逐字节一致。
- 制品与坐标不变，仍是唯一制品 `com.github.asasa868:DuskMVX`。

### 新增能力

- core：`OfflineFirstResource` 离线优先单资源加载器（`CACHE_FIRST` / `NETWORK_FIRST` / `STALE_WHILE_REVALIDATE` 三策略、TTL、单飞刷新、错误回退与缓存异常隔离）；`RetryPolicy` 指数退避与抖动（取消穿透、构造期 fail-fast、可重试判定）；`FeatureFlags` 多来源功能开关（调试覆盖 > 远端 > 本地缓存 > 默认值）。
- storage：新增 `KeyValueStoreFeatureFlagStore`，把开关快照整体编码为单键 JSON，`core` 仍不反向依赖存储实现。
- update：新增应用内更新契约与安全安装器 `DuskUpdate.updater(source)` / `DuskUpdater` / `DuskUpdateInfo` / `DuskUpdateSource` / `DuskUpdateDownloader` / `DuskUpdateException`；强制 SHA-256、包名与 `versionCode` 三重校验，失败删除文件并按 `DuskUpdateError` 分类；库清单内置 FileProvider（`${applicationId}.dusk.update`）。
- network：新增 `DuskOkHttpUpdateDownloader`，默认下载器复用网络插件冻结的 `OkHttpClient`。
- work：新增 `com.lzq.dusk.work` 能力包与 `WorkPlugin`：`DuskWork.enqueueDownload` 断点续传下载（`Range` + `.part` + 可选 SHA-256）、`DuskWork.enqueueOperation` + `DuskOperationHandler` 离线写队列（幂等键去重、指数退避、恢复网络重放）、`pendingOperations` 队列快照、前台服务 `dataSync` 进度通知。
- compose：新增 `Dusk.toast(message, long)`；`Dusk.snackbar` 在没有浮层订阅者且 `toastEnabled = true` 时自动降级为系统 Toast。

### 行为变化

- 公开包按能力子域重排：`core.di` / `core.plugin` / `core.plugin.builtin` / `core.state` / `core.system` / `core.ui` / `core.util` / `core.update`、`network.http` / `network.stream` / `network.transfer`、`storage.keyvalue` / `storage.crypto` / `storage.room` / `storage.plugin`、`compose.activity` / `compose.overlay` / `compose.screen` / `compose.theme`、`webview.core` / `webview.bridge` / `webview.tabs`、`testing.fakes` / `testing.harness`。根包 `com.lzq.dusk` 的门面与 `DuskApplication` 不变。
- `DuskUpdater` 的 `downloader` 为必填参数；便捷入口 `DuskUpdate.updater(source)` 自动装配 OkHttp 下载器与 `cacheDir/dusk-update` 暂存目录。
- WorkManager 改为按需初始化：库清单移除 `androidx.work.impl.WorkManagerInitializer`，`Work` 插件安装期零 `WorkManager` 实例；宿主实现 `Configuration.Provider` 时框架自动让位。
- 库清单新增合并项：`FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` 权限、FileProvider、`SystemForegroundService` 的 `dataSync` 服务类型。
- POM 新增 `api` 依赖 `androidx.work:work-runtime-ktx:2.12.0`，对消费端可见。

### 弃用与删除

- 2.1 开发期内短暂存在的 JDK `HttpURLConnection` 下载器 `HttpUrlConnectionUpdateDownloader` 已删除，默认与唯一内置实现为 `DuskOkHttpUpdateDownloader`。该类型从未出现在 2.0 公开 API 中，不构成 2.0 → 2.1 的 ABI 破坏。
- 删除 2.0 的公开类型：无（除包重排外）。

### 示例与文档

- 暮光阅读示例接入离线阅读与断网收藏队列：正文缓存走 `OfflineFirstResource`（24h TTL），收藏走 `DuskWork.enqueueOperation`，并新增离线阅读功能开关与断网设备用例。
- 新增 2.1 中文文档：[离线优先、应用内更新与后台任务](docs/dusk-2.1-offline-first.zh-CN.md)、[2.0 → 2.1 升级指南](docs/dusk-2.1-upgrade-from-2.0.zh-CN.md)；代码块同源绑定到新增的外部消费夹具 `scripts/fixtures/consumer-2.1`。
- `scripts/doc_snippets.py` 的受管文档清单纳入两篇 2.1 文档；持续集成的 consumer 作业同时编译并校验 2.0 与 2.1 两个夹具。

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
