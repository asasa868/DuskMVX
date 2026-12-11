# 接入路径与能力目录

2.0 的单一制品坐标为 `io.github.asasa868:dusk-local:2.0.0-rc01`，尚未发布；示例默认用复合构建引用仓库内 `:dusk`，发布后只改 `examples/wanandroid/gradle.properties` 的 `duskPublicCoordinate`。1.x 的 `com.github.asasa868:DuskMVX` 坐标与 KSP 分类器在 2.0 已移除。Maven Central 的 `io.github.asasa868:Dusk:<候选版本>` 仍为配置目标，未核验该渠道上传、解析和产物字节。本地 Maven 候选使用显式隔离仓库，不能冒充任一公开渠道。[插件初始化中文用法](api/usage/plugin-initialization.zh-CN.md)对应公开 1.5.0；[文件工具中文用法](api/usage/file-remaining.zh-CN.md)、[加密/时间中文用法](api/usage/public-encrypt-time.zh-CN.md)、[DawnBridge 余量 API 中文用法](api/usage/bridge-extras.zh-CN.md)保留其 1.0.1 专项验证身份，索引见[中文用法指南](api/usage/README.md)。过程日志与机器报告仅保存在本地维护环境。

## 新建 Android 项目

希望从完整业务了解接入时，使用[暮光阅读真实示例](../examples/wanandroid/)。2.0 起只有一个 `io.github.asasa868:dusk-local:2.0.0-rc01` 制品：示例默认通过复合构建直接引用仓库内 `:dusk`，切到公开坐标只需改 `gradle.properties` 里的一个开关。示例接入玩安卓全部 53 个开放接口；五个一级页面覆盖推荐、体系、公众号、导航和个人中心，支持服务端搜索、登录会话、收藏、分享、待办、积分、消息及 WebView 网页阅读。活动继承 `DuskComposeActivity`，页面状态由 `DuskViewModel` 与统一分页状态驱动；2.0 的可编译配方与迁移对照见[2.0 快速入门](dusk-2.0-quick-start.zh-CN.md)。

可将[暮光阅读独立示例](../examples/wanandroid/)作为带独立设置文件、应用入口及标准 Gradle Wrapper 的 Android 根项目参考，无需复制框架源码。已验证工具链为 JDK 21、Gradle 9.9.2、Android Gradle Plugin 9.5.3、Kotlin 插件与编译器 2.4.21、KSP 2.3.14、SDK 37.2，最低系统为 API 26。这是该消费者的验证环境，不代表所有历史宿主都应升级。

设置文件保留 Google、Maven Central 和 JitPack 仓库，应用模块直接声明：

    dependencies {
        // 2.0.0-rc01 尚未发布：本地用 includeBuild 复合构建，
        // 发布后把这一行换成 io.github.asasa868:dusk-local:2.0.0-rc01
        implementation("io.github.asasa868:dusk-local:2.0.0-rc01")
    }

2.0 不再需要 KSP、`BaseApplicationLifecycle` 服务文件或模块代理链：继承 `DuskApplication` 即装载全部内置插件，模块化接入改为插件配置与 `DuskDI` 绑定。1.x 的 `ksp` 分类器与 `@AutoService` 路线仅保留在历史文档中。

2.0 的模块入口就是[暮光阅读宿主 Application](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt)：继承 `DuskApplication` 即装载全部内置插件，读取初始化快照使用 `Dusk.snapshot()`；既有 `Application` 也可在 `onCreate` 中调用 `DuskMVX.initialize`。

1.x 升级到 2.0 的逐项映射见[迁移对照表](dusk-2.0-migration-from-1.7.zh-CN.md)，暂时回退见[回退 1.7.0 指南](dusk-2.0-rollback-to-1.7.zh-CN.md)；外部消费夹具 `scripts/fixtures/consumer-2.0` 只依赖单坐标，可作为最小迁移样例。

在复制出的暮光阅读目录中，Windows 使用 `gradlew.bat :core:verifyPublishedCoordinate :core:testDebugUnitTest :app:assembleDebug`，其他平台标准入口为 `bash gradlew`。本仓库开发验证一律使用后文的 Windows 构建入口。

## 既有项目渐进接入

先在既有项目声明 2.0 依赖，再参考[暮光阅读宿主 Application](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt)：继承 `DuskApplication`，只增量覆盖需要调整的插件。[活动页面](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/MainActivity.kt)继承 `DuskComposeActivity`，全局弹层由 `DuskOverlayHost` 托管。1.x 的 `DawnBridge.init` 与 ViewBinding 入口已无运行示例。

现有页面、网络请求和仓库层可以继续使用。暮光阅读的 [WanRepository](../examples/wanandroid/core/src/main/java/com/example/duskmvx/wanandroid/core/WanRepository.kt) 通过 WanService（DawnNetWork<WanApi>）接入网络封装；它不替代宿主已有请求客户端，也不再提供原独立接入目录的逐项兼容测试。只接入数据库、状态管理或 UI 时同样可以单独引入相应公开类型。

宿主已有客户端和认证配置时，参见[宿主网络复用配方](network-reuse-recipes.zh-CN.md)：普通请求通过现有覆写点复用客户端；1.3.0 已发布并纳入 1.2 开发周期完成的 SSE 与 WebSocket 客户端借用工厂，暮光阅读默认使用公开 1.5.0。

1.x 首次 `DawnBridge.init` 会保存应用、初始化 ToastUtils 并注册生命周期回调，随后提前返回；2.0 由 `DuskApplication` 与 `DuskMVX.initialize` 取代，下列 1.x 行为仅作历史说明：CrashUtils、LogUtils 的初始化仍在后续分支，不会在首次初始化执行。对同一应用重复初始化也不会重新应用调试标记。暮光阅读用法条目 network.status 只读取网络状态，不需危险权限；Dawn 清单不再合并注入定位和通知权限，Wi-Fi、存储、通知等工具各自的系统等级、运行时权限和调用线程限制由宿主按实际功能声明和请求。调用 `NotificationUtils.notify` 的宿主需自行声明 `POST_NOTIFICATIONS`；该方法的 `@RequiresPermission` 会让接入方 lint 给出提示，未授予时方法静默返回。

## API 范围与边界

清单涵盖应用初始化与模块生命周期、公共页面及状态、MVVM、MVI、网络与自定义响应、Room、工具、加载 UI、WebSocket、SSE 和生成绑定类型。完整签名保留类型、构造器、函数重载、属性、接收者、空值、默认参数、弃用、可见性与 JVM 对应项，没有按显式 public 关键字筛选源码。

既有 1.0.x 公开 API 专项清单为二千二百九十四项，包括套接字客户端公开构造器和关闭握手回调；1.1.0 新增插件入口的用法与运行验证单独列于本文末尾，不沿用旧清单数量作为新版本全量结论。默认参数桥接和私有字段合成访问器仅作为字节码表示单列。三个枚举的取值数组、名称查找及项集合方法仍可由消费者直接调用，不能免除示例。

- 原始 JVM 声明保留描述符、继承、泛型、注解、常量和编译标记。
- 语言元数据声明保留所有可见与不可见候选；完整消费者目录（已随示例移除）补齐枚举项、Java 额外重载和 Java 可见但不属于 Kotlin 公开契约的实现。
- 逐 JVM 分类区分属性访问器、默认参数桥接、合成成员、文件门面与真正声明。数据类合成成员必须有元数据证据，普通声明不能冒充生成项。可调用的合成复制、解构和比较方法仍须真实示例，仅字节码表示层桥接不重复计算。
- 继承表将本库父类声明和外部依赖边界分开列出。AndroidX、Room、OkHttp 等父类能力不重复算作本库自有 API；构造、线程、权限和生命周期契约仍适用。
- 2.0 只有一个 AAR，没有 `ksp` 分类器、`ServiceLoader` 模块发现或 `BaseApplication` 代理链；能力由内置插件与 `DuskConfiguration` 决定。空目录或未安装的插件不算已提供能力。

查询按模块、类或完整方法签名进行；属性标识包含接收者及完整返回类型：

机器查询脚本与覆盖表仅用于本地维护，不随仓库交付；使用者按上述中文用法指南、示例源码与测试入口定位 API，不以机器清单替代真实调用证据。

查询输出保留所有匹配重载的完整标识、语言可见性、内联标记、对应声明与覆盖条目；无结果返回非零。查询仅提供盘点与示例定位，不能充当实际调用或通过证据。

可执行示例见[暮光阅读独立工程](../examples/wanandroid/)，示例单测与 `androidTest` 覆盖网络信封、会话过期、分页并发与恢复；2.0 配方见[2.0 快速入门](dusk-2.0-quick-start.zh-CN.md)。

原网络示例在随机本地端口启动受控服务，测试结束关闭；该示例已移除。默认错误处理器会使用 Android 日志，相关测试使用已初始化宿主的模拟运行环境；不能以没有 Android 桩的纯虚拟机运行结果代替。

SseClient.connect 返回冷流，每次收集独立建连。回调会在网络或收集协程线程执行，更新界面须切换主线程；响应必须为二百状态和标准事件流媒体类型；正常结束不重试，取消收集会取消当前请求。暮光阅读 sse.connect 条目需要自备 HTTPS 服务端，并限制等待时间后取消收集。

正式版允许直接调用 `WebSocketClient(url, config = WebSocketConfig(), strategy = DefaultWebSocketStrategy())`。构造后立即连接，策略注册发生在连接之前；应在打开连接回调后发送消息，文字与二进制接收分别交给策略。连接、读取和写入超时单位为秒，重试间隔单位为毫秒，最大重试次数为零时关闭重试。持有者在对应生命周期结束时调用 `close()`，该方法可重复调用并永久停止重连，关闭后的发送被忽略。策略回调在后台协程执行，允许挂起等待认证回复；界面更新须切主线程。对端关闭帧会被应答并完成握手。

## 其他能力的准备条件与剩余范围

Room 使用前注册 DawnRoom 配置并先初始化应用。数据库首次构建后相应迁移配置冻结，默认 enforceReleaseSafety 会禁用主线程查询及破坏性迁移。暮光阅读的 database.roundtrip 条目只演示内存数据库注册、读写和关闭，不覆盖原先消费者测试中的迁移、事务及全部配置边界。1.0.1 重复注册会保留安全开关、查询观察器等配置。

MVVM/MVI 需要相应 Repository、ViewModel、ViewBinding、状态观察和宿主生命周期；视图销毁后不能保留旧 binding。正式版取消请求不会进入业务失败回调，取消等待中的加载状态以中性状态结束。暮光阅读只展示部分页面状态与任务调用，事件交付只有用法条目 `events.delivery` 的一次发送演示；当前没有可运行的对应消费者测试覆盖片段重建和加载后恢复。

## 验证与防漂移

在仓库根目录对暮光阅读的固定公开坐标和摘要执行复验：

    bash gradlew -p examples/wanandroid :core:verifyPublishedCoordinate :core:testDebugUnitTest :app:assembleDebug

暮光阅读不接受本地候选参数；2.0 的本地候选由发布工作流复制 scripts/fixtures/consumer-2.0 验证：夹具只声明单坐标 com.github.asasa868:DuskMVX:<版本>，从本地演练仓库解析并记录归档 SHA-256、POM 依赖树与 R8 裁剪结果。历史公开 1.0.1 的快速开始 79 项、渐进接入 1841 项测试结果仍只属于该版本。历史 1.1.0 执行了两条普通路径的 Debug/R8 构建与真机冷启动，以及插件三配置共 9 项单测和六包真机断言，当时未重跑两个普通示例的完整单测或全量 `androidTest`；这些示例工程已移除，当前仓库内不保有相同测试工程。当前 1.5.0 与历史版本的结果分别记录如下，启动与插件探针不代替完整设备测试。

Kotlin 源码的 internal 与 JVM 公开边界分别记录。`RootApplication` 构造器和 `ModuleApplicationProxy` 在 Kotlin 源码里是 internal，在公开 AAR 中可由 Java 直接调用；演示这一点的原 Java 根应用和标准服务模块示例已移除，目前没有可运行的对应 Java 示例；调用者需依据公开签名与宿主集成要求实现自己的入口。

入库 CI 配置唯一制品 `:dusk` 的构建/测试、Lint、包边界与 `:dusk:duskApiCheck`，对暮光阅读运行固定坐标校验、单元测试及 Debug/Release 组装，并用外部消费夹具验证单坐标解析、R8 裁剪与消费者混淆规则。1.5.0 已于 2026-12-08 发布；提交 CI 与公开消费者验收分别记录，精确范围见下文 1.5.0 验证记录。本地 2294 行为验收与 ABI 检查分列，不互相替代。真实发布、Central 交接、标签和发布后文档切换顺序见[发布执行手册](release.md)。

## 已验证组合与已知限制

本节各版本记录里提到的独立示例工程（快速开始、渐进接入、插件初始化、Compose 对照）已在示例瘦身时移除，仓库内只保留暮光阅读；历史路径对应的验证结果保留作记录。

### 1.5.0 验证记录（2026-12-08）

本版交付暮光阅读独立示例与可点击用法模块，并移除四个独立消费者工程，Dawn 框架源码与公开接口相对 1.4.0 零改动。公开坐标为 com.github.asasa868:DuskMVX:1.5.0；AAR 摘要为 b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666，KSP 摘要为 dc7c791ac5989341b4e1137e828c1a03751b4313d5e1512e68e497aa46d5d9f7。运行库、处理器和源码均与 GitHub Release 对应附件逐字节一致，POM 与模块元数据的渠道差异单列。

库零改动的字节依据：1.5.0 的候选产物与公开 1.4.0 逐压缩条目比对，运行库 17 个条目里 16 个逐字节一致，含编译产物 classes.jar；唯一不同的 annotations.zip 是六份 lint 注解 XML，内容逐行相同，只差换行符（Windows 构建机写出 CRLF，JitPack 写出 LF）。处理器 10 个条目里 9 个一致，只差清单里的实现版本号。

暮光阅读在构建机隔离目录消费公开 1.5.0：固定坐标校验通过，实际解析归档的摘要与上列一致；完整单测 88 项，失败、错误、跳过均为 0；调试包、启用 R8 的发布包与测试包均构建通过。构建机 Android 14 / API 34 模拟器上以受控服务运行十四个设备测试类共 73 项，完整重跑一次得到 OK (73 tests)；用法模块 55 条中 53 条通过，2 条需要自备外部服务（sse.connect、websocket.connect）。

设备测试的经过如实记录：同一台模拟器上第一次完整运行在第 36 项首页分页用例 ReaderDeviceTest.realReaderSupportsPagingRefreshChannelsDetailAndSharedModel 挂起约 13 分钟，此前 35 项通过；线程栈显示测试线程停在该用例等待条件里的 ActivityScenario.onActivity 空闲同步上，画面停在首页列表末尾。挂起后只补跑尚未开始的 37 项，得到 OK (37 tests)。其后两次完整运行都被测试脚本自身的监控错误中断（看门狗漏计、读输出文件遇到共享冲突），分别停在第 37 项与第 2 项，其中前者已通过上述用例；这两次不计为完整运行。最后把运行与监控拆成两个进程后再完整运行一次，得到 OK (73 tests)，独立观察进程未发现挂起。各次原始输出、线程栈与截图均保留。公开运行库与 1.4.0 逐字节相同，同一用例在当天示例交付验收的两次 74 项整套运行（含真实网络用例）中通过；首次挂起的根因未确认，测试辅助代码在等待条件里使用不带超时的空闲等待是待排查点，不计为已解决。

这一轮没有重跑：真实网络用例 LiveNetworkDeviceTest、发布压缩包的真实首页冒烟、其余系统与工具链矩阵，原因是这轮发布验证不调用玩安卓真实接口。四个已移除示例工程的 1.4.0 及更早结果保留为历史记录，不计入本轮。未发布 Maven Central。

JitPack 模块元数据的源码变体仍引用不存在的 DuskMVX-1.5.0.jar（实测 HTTP 404）；真实 DuskMVX-1.5.0-sources.jar 可下载，且与 Release 源码附件一致。运行库和处理器消费已通过，需要源码时使用 com.github.asasa868:DuskMVX:1.5.0:sources@jar 手动附加；IDE 自动附加源码未计为通过，既有标签与资产不覆盖。

补记（2026-12-09）：上段第 36 项首页分页用例的挂起已查明并加固，改动只在暮光阅读的测试代码（`examples/wanandroid/app/src/androidTest/`），示例应用与公开运行库不需要改。

根因：测试辅助经 ActivityScenario 读写主线程时，框架先等主线程空闲，没有超时。首页列表滑到底后，底部拉伸效果停在拉动状态，静止画面每帧重绘，主线程始终不会空闲；释放拉伸要等下拉刷新的一个零时长动画，这一帧只能由测试线程推进，而测试线程正卡在等空闲上，两边互相等待。清空应用数据后运行前六个类，同一用例连续三次复现；100 份线程栈里测试线程都停在空闲等待上，卡住期间主线程每秒重绘约 60 帧。生产环境的帧由真实刷新信号提供，一帧即收尾，不受影响。

加固：新增 `DeviceTestSupport.kt`。主线程读写改为限时投递并等结果；等待界面条件超时时落盘全部线程栈；收尾先推进一段有限的虚拟时间，再结束并确认页面销毁；每个用例外层加 300 秒看门狗，超时取证并结束本轮。15 个测试类的 172 处等待、47 处主线程读写、12 处关闭和 5 处成对使用改走新辅助，原有用例的断言、条件与时限未改；另新增回归用例 1 项（持续重绘下限时读写与收尾可用）和看门狗自检 3 项。阅读页超时用例改为启动后显式推进测试时钟：应用的 20 秒超时在界面测试里是虚拟时间，原来与受控服务的 24 秒真实延迟赛跑，机器一慢就失败，与本次挂起无关。

验证（同一台模拟器）：修复前上述配方三次全部挂起；加固后同一配方累计运行 10 次，目标用例每次都通过；16 个类 77 项的整套运行 4 次，均为 OK (77 tests)。这两组里各有 2 次用的是最终测试包，其余来自加固过程中的早期测试包。另在两种卡住下验证了兜底：主线程被占用时，限时读写在 1 秒时限处失败并留下线程栈；在持续重绘下直接调用不带超时的入口，看门狗在 300 秒结束本轮并带回线程栈。这一段没有重跑真实网络用例 LiveNetworkDeviceTest 与其余系统、工具链矩阵，原因同上。ActivityScenario 的启动、重建等框架入口内部仍是不带超时的空闲等待，由看门狗兜底为 300 秒后超时失败并留下线程栈，不再无限挂起。

### 1.4.0 验证记录（2026-12-07）

本版交付 Compose 页面、配方及对照消费者，Dawn 框架源码与公开接口相对 1.3.0 零改动。公开坐标为 com.github.asasa868:DuskMVX:1.4.0；AAR 摘要为 b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666，KSP 摘要为 c48c4d4aa7bee438e2534b7be2f3015b4a83738be70a5e7d46d56f181ba2aab6。运行库、处理器和源码均与 GitHub Release 对应资产逐字节一致，POM 与模块元数据的渠道差异单列。

| 消费者 | 实际完整单测 | Debug 与 R8 构建 |
| --- | ---: | ---: |
| 新建项目示例（已移除） | 79 | 2 包 |
| 渐进接入示例（已移除） | 1854 | 2 包 |
| 插件初始化示例（已移除） | 9 | 6 包 |
| Compose 对照示例（已移除） | 17 | 4 包 |

合计 1959 项测试，零失败、错误或跳过。测试在仓外隔离源码和独立 Gradle 缓存下消费真实公开归档；对照消费者复用共享业务模型的完整单测，界面模块无独立单测时不计为空任务通过。普通消费者的压缩配置、对照消费者的测试来源及版本覆盖保留在维护者验证补丁中。

构建机既有 xz_api34 模拟器（Android 14 / API 34）完成十四包安装回读与启动断言；插件六包验证真实服务、回调、日志与快照行为，两个对照消费者的 Debug/R8 均验证列表、搜索和真实进程重启。Compose 依赖边界逐配置核验，业务层与传统界面不引入 Compose。未执行全量设备测试、其他系统和完整工具链矩阵，未发布 Maven Central；历史测试数量不并入本轮。

首次界面转储存在空根节点与旧文件问题，维护者脚本已改为确认本次转储成功并等待当前应用断言。插件核心与日志开启调试包安装后曾因系统配置重建触发同进程重复校验，失败原始记录保留；分别核对原包并停止已确认的失败进程后，同一 APK 冷启动复验通过。启动等待超时的包不作为启动耗时达标证据。

JitPack 模块元数据的源码变体仍引用不存在的 DuskMVX-1.4.0.jar（实测 HTTP 404）；真实 DuskMVX-1.4.0-sources.jar 可下载，且与 Release 源码附件一致。运行库和处理器消费已通过，需要源码时使用 com.github.asasa868:DuskMVX:1.4.0:sources@jar 手动附加；IDE 自动附加源码未计为通过，既有标签与资产不覆盖。

### 1.3.0 验证记录（2026-12-04）

公开坐标为 `com.github.asasa868:DuskMVX:1.3.0`。AAR SHA-256 为 `b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666`，KSP 分类器为 `1956a74947011a52e6172a2ebb34688c20aa5407d37cc5c41cd7666ef25fb099`；AAR、KSP 与源码附件均与 GitHub Release 对应资产逐字节一致。POM 与模块元数据包含渠道坐标差异，分别记录摘要。

三个消费者在仓库外的隔离目录、独立 Gradle 缓存中解析公开产物，未以框架源码依赖替代。实际结果如下：

| 验证对象 | 结果 | 证据范围 |
| --- | --- | --- |
| 快速开始完整单测 | 79 项 | 原始 JUnit XML，零失败、错误或跳过；生命周期断言采用实际构建变体的 applicationId |
| 渐进接入完整单测 | 1,854 项 | 同时编译 `src/test`、`src/testCandidate`；原始 JUnit XML，零失败、错误或跳过，包含公开 1.3.0 宿主网络复用调用 |
| 插件三配置单测 | 每配置 3 项，共 9 项 | 仅核心、日志关闭、日志开启均通过；三消费者合计 1,942 项零失败、错误或跳过 |
| Debug 与 R8 构建 | 普通示例四包、插件六包，共十包 | 公开依赖与摘要校验通过；Release 启用混淆和资源压缩，并保存实际映射文件 |
| 构建机模拟器启动 | Android 14 / API 34，`sdk_gphone64_x86_64`，十包通过 | 安装后回读 APK 摘要一致；普通示例验证初始化和宿主包名，渐进示例另验证网络状态文本；进程存活后释放 |
| 插件真实运行 | API 34 模拟器，Debug/R8 六包共 460 项断言 | 每包发现 2 个服务、执行 8 个回调与任务、读取 50 次快照；仅核心每包 74 项，日志配置每包 78 项；核对日志格式化次数、控制台及文件标记、快照副作用 |
| 提交 CI | `eee7adf` 的 GitHub Actions 运行 `47290741849` 三任务均成功 | 两个发布库的构建、测试、lint、ABI，以及两个普通消费者的 Debug 组装；完整公开消费者测试和模拟器证据另行验证 |

模拟器首次启动快速开始 Debug 包时，`am start -W` 返回等待超时；随后在同一进程确认实际初始化页面和 APK 摘要，未重复安装或重启该包。此项证明功能启动，不作为启动耗时达标结论。切换构建机模拟器前，快速开始 Debug/R8 两包也已在 PESM10、Android 12 / API 31 真机通过；其余 1.3.0 设备结论来自上述 API 34 模拟器。

本轮未执行全量 `androidTest`、API 26、完整工具链矩阵或 Maven Central 验收；不将冒烟与插件断言扩展为这些结论。历史 2,294 项专项验收也不由当前 1,942 项消费者结果替代。

1.3.0 的 JitPack `.module` 源码变体仍引用 `DuskMVX-1.3.0.jar`，该地址实测返回 HTTP 404；实际 `DuskMVX-1.3.0-sources.jar` 可下载且与 Release 源码附件摘要一致。运行库 AAR 与 KSP 消费不受此源码附加问题影响；需要源码时，可在独立源码下载配置使用 `com.github.asasa868:DuskMVX:1.3.0:sources@jar` 后手动附加。未将 IDE 自动源码附加计为通过，已发布标签与产物保持不变。

### 1.1.0 历史记录（2026-12-03）

2026-12-03 对公开 `com.github.asasa868:DuskMVX:1.1.0` 完成仓库外、独立 Gradle 缓存验证，框架产物直接由 JitPack 解析。运行库 AAR 的 SHA-256 为 `4ded6e3984b1fd4b6d3337e8d5a6631bd34b4d65174940abf30daf97dd38ec2d`；处理器 `ksp` 分类器为 `ea00eac9bae5e75e60ccd892d3fa13933b812479864cfd3e93ebdb9d60313122`。这是 1.1.0 的历史记录；三个独立示例当时的默认依赖后来已切至 1.4.0，示例工程其后已在示例瘦身时移除。

| 验证对象 | 精确组合或结果 | 范围 |
| --- | --- | --- |
| 编译工具链 | JDK 21.0.13、Gradle 9.9.2、AGP 9.5.3、Kotlin 2.4.21、KSP 2.3.14、SDK 37.2、Build Tools 37.0.0 | 实际验证组合，不是最低版本升级要求或完整兼容矩阵 |
| 两个普通独立示例 | 快速开始与渐进接入各完成 Debug 和启用 R8 的 Release，共四包 | 隔离构建、公开坐标与 AAR 校验、安装包回读摘要一致；API 31 真机冷启动和进程存活通过，非全量页面交互验收 |
| 插件示例构建与单测 | coreOnly、loggingOff、loggingOn 三配置的 Debug/R8 六包构建通过；每配置 3 项单测，共 9 项 | 无失败、错误或跳过；KSP 服务注册生成检查通过 |
| 插件服务与初始化 | 六包均在 PESM10、Android 12 / API 31 真机通过；每包发现 2 个服务、执行 8 个回调及任务 | 普通 Application 显式初始化，探针自行发现并分发服务；含幂等、宿主及配置冲突、旧入口共存断言 |
| 插件日志开关 | 仅核心不触碰日志；关闭时消息不格式化且无日志文件；开启时控制台和实际文件标记均存在 | 核心调试值与日志开关独立；普通日志默认不额外写文件；Debug/R8 各自实际运行 |
| 插件只读快照 | 六包各读取 50 次；状态、文件与目录指纹、回调、崩溃处理器不变，读取区间无额外日志 | 不以截图文字或构建结果代替真实断言；不覆盖所有并发、失败补偿或多进程场景 |
| 其他环境与未运行项 | API 26 真机、其他工具链、普通示例完整单测/设备测试、本轮 Java 专用服务探针及源码附加未运行；Central 未核验 | 历史 1.0.1 的测试、Java 探针及源码结论不转记为 1.1.0；不由 API 31 推断完整系统矩阵 |

历史 JitPack 1.0.1 的 `.module` 源码变体错误引用不存在的 `DuskMVX-1.0.1.jar`，但真实的 `DuskMVX-1.0.1-sources.jar` 可下载且摘要正确。需要手动附加该旧版源码时，可在独立的源码下载配置使用 `com.github.asasa868:DuskMVX:1.0.1:sources@jar`，不要将它加入运行库依赖。该历史问题不因默认版本切换被追认为修复；1.1.0 的 Gradle/IDE 源码附加未在本轮复验。

## 二进制 API 防漂移（维护者）

2.0 只有一个制品，ABI 基线为 `dusk/api/dusk.api`。CI 只执行检查，不自动更新基线：

    ./gradlew :dusk:duskApiCheck

确认公开契约变更符合预期后，人工更新原生 `.api` 并随变更审查提交：

    ./gradlew :dusk:duskApiUpdate

`dawn` 使用 BCV 0.18.2 官方任务类型显式绑定 release AAR 的 `classes.jar`（AGP9 自动注册不可用，属已验证适配），检查前会验证 AAR、唯一 `classes.jar`、ZIP 有效性与 `.class` 存在，并拒绝空基线与空生成结果。范围是 BCV 原生 Kotlin/JVM 公开契约：`SDCardInfo` 的 `internal` 构造器虽然 Java 可调用，仍会被官方元数据过滤；因此不能宣称全部 Java 可见 JVM 面都已保护。二进制 API 检查不替代 2294 项本地行为验收。

## 公开 1.5.0：Kotlin 插件初始化

1.1.0 基于 1.0.1 兼容新增且 1.5.0 继续提供 DuskMVX.initialize(application) 的显式 install 入口；核心负责宿主和状态，日志只在安装后应用实际总开关。完整代码、幂等与冲突处理、脱敏快照及旧入口共存见[插件初始化中文用法](api/usage/plugin-initialization.zh-CN.md)；暮光阅读的[宿主初始化](../examples/wanandroid/app/src/main/java/com/example/duskmvx/wanandroid/WanApplication.kt)和 init.snapshot、init.repeat、init.ksp 用法条目演示其中读取初始化快照、同配置重复初始化和发现已注册的生命周期服务的写法。暮光阅读固定校验公开坐标与摘要；本地候选使用发布流程中的夹具消费者。

仅核心、不安装日志与安装日志后关闭是不同配置；首次显式成功后改变插件集合或值会明确冲突，不做热替换。普通 Application 不会因核心插件自动成为业务模块代理；暮光阅读用法条目 init.ksp 仅验证模块服务可被发现，不演示七类回调分发。新增 Java 专用入口不属于本轮范围。

## Compose 渐进迁移

横幅列表的两种界面、生命周期收集、一次性效果、所有者与恢复基线见[Compose 渐进接入配方](compose-progressive-integration.zh-CN.md)。
