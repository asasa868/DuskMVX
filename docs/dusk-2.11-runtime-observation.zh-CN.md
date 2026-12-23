# 2.11 运行观测（开发中）

2.11.0 尚未发布，当前最新发布为 2.10.0。本页描述 A 线主库能力：运行面板位于 `:dusk`，不依赖 dusk-ui、暮光阅读或第二 UI 夹具，没有新增发布制品。B 线见[界面库](ui/README.md)，接入差异见[升级指南](dusk-2.11-upgrade-from-2.10.zh-CN.md)。

## 公开入口与启用层级

导入 `com.lzq.dusk.debug.panel.DuskRuntimePanel`，在开发页面显式调用 `DuskRuntimePanel()`。源签名为 `DuskRuntimePanel(modifier: Modifier = Modifier)`；宿主用 modifier 提供有界尺寸和安全区，不自动导航或弹出。真实调用见[独立主库宿主](../scripts/fixtures/consumer-runtime-observe/src/main/kotlin/com/lzq/dusk/runtimefixture/RuntimeObserveActivity.kt)。

启用须逐层满足：

1. 主库 Debug 变体 `DEBUG_TOOLS=true`；Release 变体为 false。
2. Debug 插件已安装，Core.debug=true。`DebugConfig.enabled: Boolean?` 默认 null，跟随 Core.debug；false 显式关闭，true 也不能越过 Core.debug=false。
3. 性能来源还要求遥测已安装且启用、用户同意；活动帧窗口另要求已有 jankStatsEnabled。未同意不当作正常零值。
4. 面板在 STARTED 中刷新当前分区；默认性能区、未暂停，所有可显露业务值默认遮罩。

Release 即使 Core.debug=true、DebugConfig.enabled=true，调试仍关闭。公开 ABI 保留，但面板实现为 Unit，不生成界面或采集资源；排序登记也无动作，没有激活后门。符号存在不代表运行能力启用。

旧 `DuskDebugPanel` 保留。新面板首版只读，只有选区、刷新、暂停/继续、本区值显隐，不提供清理、编辑、删除、任意 SQL、复制或导出。旧门面其他调试动作不属于本面板。

## 四个分区

| 分区 | 已实现来源 | 不可见范围 |
| --- | --- | --- |
| 性能与告警 | 启动插件累计安装耗时、宿主完整绘制、有限帧耗时趋势、帧数/卡顿/FPS、慢帧/主线程阻塞告警 | 未安装、未启用、未同意或 TTFD 未报告时按实际状态展示 |
| 本地缓存 | 已有网络磁盘缓存、抓包文本估算、图片处理临时文件、诊断包、其它分享临时文件、下载 .part、持久分享文件 | 通用图片缓存统计未提供；持久分享文件明确不是缓存 |
| 本地数据 | 已登记且已打开的 Room 库、业务表/行数/受限行预览；已创建 DataStore 的名称/键/类型/值 | 不主动建库、打开库或搜索磁盘数据库；未登记与空表分开 |
| 后台状态 | 插件状态/阶段/耗时、遥测安装/启用/同意/下游、抓包数量、已有功能开关及覆盖/刷新时刻、VM 堆/PSS/数据卷容量 | WorkManager 任务、全局协程队列和遥测持久缓冲当前均为 NOT_PROVIDED |

原始请求 URL、头、正文不展示。文本估算不等于对象真实内存；数据卷可用空间不等于应用目录大小。后台区首次完整读取后每 5 秒只更新进程数值，其它快照由手动刷新更新；插件列表无实例值。

## 状态与空值

以下是内部状态模型及界面含义，不是新增公开 DTO：

| 枚举 | 含义 |
| --- | --- |
| AVAILABLE | 当前读取可用，字段仍可能为空 |
| DISABLED | 未启用、未同意或当前不采集 |
| NOT_INSTALLED | 对应插件/性能来源不可用 |
| NOT_INITIALIZED | 尚未初始化或尚无快照 |
| NOT_PROVIDED | 宿主或当前实现未提供 |
| UNSUPPORTED | 当前结构/类型不支持 |
| LOADING | 模型支持的加载中分类，不表示每次刷新都会发布中间态 |
| ERROR | 读取失败，可结合分类重试 |
| PARTIAL | 预算、条数/层数限制或局部错误导致部分可用 |

null 保留为未知，显示“—”或“未报告”，不换成 0。空表、未登记、无排序、读取失败分开。失败只更新目标区，可能保留上次数据，应同时看状态和单调时刻。

## Room 最近行登记

新增 `com.lzq.dusk.debug.DuskDebug.registerRoomPreviewOrder(database: String, table: String, column: String)`。宿主已登记并打开合成数据库 orders 后，可在调试启用时调用 `DuskDebug.registerRoomPreviewOrder("orders", "orders", "created_at")`；只登记排序元数据，不创建库或执行任意 SQL。

表和列经真实元数据检查，顺序固定为登记列 DESC 并附主键次序。只有结构支持时 recentRows 才可用；未登记、列不存在或不支持排序时显示前 N 行并标明“不保证最近”。登记只保存在进程内，调试重置后失效；Release 无动作。不接受 SQL 片段或路径。

新快照默认每表 20 行、最多 100 行；库/存储各最多 16，每库最多 32 表、每表 64 列，每存储 100 键值。BLOB 只读长度，NULL 保留，键值截断。旧 `DuskDebug.roomRows(..., limit=100)` 最多 500 行的行为未改，不能当成新面板默认值。

## 性能采样语义

- 启动值是初始化快照 STARTUP 阶段插件 durationMs 的和，不是进程完整冷启动，也不含全部业务加载。
- TTFD 是进程起点至宿主首次报告完整绘制；未报告显示“未报告”，面板不自动补报。
- 面板每 500ms 读取，来源最多每半秒发布一次变化。撤销同意、暂停、关闭立即清空，不等待节流；相等快照不重复发布，时刻不是持续心跳。
- 120 个 500ms 环桶保留约 60 秒墙钟窗口。FPS=帧数×1000/有效毫秒，不是帧耗时均值的倒数；有效时间无帧可为 0，零时长未定义。无帧桶均值/最大值为 null，趋势画到基线不表示真实耗时零。
- 告警环保留最近 100 条分类/时刻/耗时/阈值；慢帧及阻塞累计计数属于本次打开窗口，不因环覆盖减少，不是永久历史。其口径与帧趋势时间窗不同。
- 暂停、切区、后台、退出释放性能窗口；恢复开启新窗口，不补录暂停帧。最近打开的面板持有窗口，旧面板退出不会清空新面板数据。

复用既有帧/告警出口，不创建新 JankStats、不新增无限帧驱动或告警心跳。面板有布局、绘制、采样、IO 开销，显示数值包含自身成本；按[操作文档](dusk-2.11-operations.zh-CN.md)比较隐藏/打开/暂停三组。

## 只读、遮罩与释放

查询只读已有实例，不为展示创建 OkHttpClient、WorkManager、Room 或 DataStore，不刷新远端开关。抓包与异步结果按调试会话代次隔离，停用后拒绝旧回调。

本地行值、DataStore 值和开关值默认全值遮罩“••••”，不只遮敏感键名。显露后 NULL 显示为 NULL，界面值最多 256 字符；库表名、键名、类型和数值指标仍可见，遮罩不是匿名化。显隐集合只用 remember 存当前会话内存，不用 rememberSaveable 或磁盘；退出、重建、后台/销毁、停用后恢复遮罩。新面板不把这些值写日志、剪贴板或导出文件；宿主截图须用合成数据。

刷新互斥且仅针对当前分区；切区/暂停取消手动刷新，生命周期退出取消任务。DisposableEffect 移除观察者、取消刷新、清空快照，close 释放性能窗口。目录/本地数据 IO 使用 2 秒预算及分区上限，游标/句柄按 finally/use 关闭；目录默认最多 4096 条、4 层，不跟随末段链接，超限 PARTIAL。

预算不是硬实时保证：单个阻塞系统调用无法被协程强杀；不配合 CancellationSignal 的数据库驱动仍占全局最多两个在途槽直至退出。API26–29 复制 fd 只有 finally 关闭，没有 FD_CLOEXEC 保证；API30+ 另设标志。正常取消用例不证明全部竞态安全。

## 验证现状

前序 P2 有 API26/34/37 上目录各 10 项、Debug/Release 宿主各 1 项，共 36 项证据；主库 Debug 789 项（跳过 7）、Release 684 项（跳过 7）零失败，跳过为 Windows 上 POSIX FileProvider 路径用例。这是前序快照，合流后完整验证仍交 P4c。

未穷尽换链接/重命名竞态，未模拟 /proc/self/fd 不可用、close 抛错或真实 4096 条压力；快速停用重装、暂停后撤销同意、切区取消交错缺独立设备回归。空/错误区和性能图缺独立设备截图；长时功耗、帧开销、真机 GPU、完整启动基准未验。CI/release 实际运行待验证，见[门禁](ui/verification.md)。

源码：[Debug 面板](../dusk/src/debug/kotlin/com/lzq/dusk/debug/panel/DuskRuntimePanel.kt)、[来源与快照](../dusk/src/debug/kotlin/com/lzq/dusk/debug/observe/)、[主门面](../dusk/src/main/kotlin/com/lzq/dusk/debug/DuskDebug.kt)、[本地数据](../dusk/src/debug/kotlin/com/lzq/dusk/storage/plugin/RuntimeLocalData.kt)、[Release 空入口](../dusk/src/release/kotlin/com/lzq/dusk/debug/panel/DuskRuntimePanel.kt)。
