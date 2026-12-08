# 接入路径与能力目录

当前公开接入坐标是 JitPack 的 `com.github.asasa868:DuskMVX:1.4.0`。Maven Central 的 `io.github.asasa868:Dusk:<候选版本>` 仍为配置目标，未核验该渠道上传、解析和产物字节。本地 Maven 候选使用显式隔离仓库，不能冒充任一公开渠道。[插件初始化中文用法](api/usage/plugin-initialization.zh-CN.md)对应公开 1.4.0；[文件工具中文用法](api/usage/file-remaining.zh-CN.md)、[加密/时间中文用法](api/usage/public-encrypt-time.zh-CN.md)、[DawnBridge 余量 API 中文用法](api/usage/bridge-extras.zh-CN.md)保留其 1.0.1 专项验证身份，索引见[中文用法指南](api/usage/README.md)。过程日志与机器报告仅保存在本地维护环境。

## 新建 Android 项目

希望从完整业务了解接入时，使用[暮光阅读真实示例](../examples/wanandroid/)及其[可点击用法模块](../examples/wanandroid/usage/)。独立工程仅消费公开 1.4.0，接入玩安卓全部 53 个开放接口；五个一级页面覆盖推荐、体系、公众号、导航和个人中心，支持服务端搜索、登录会话、收藏、分享、待办、积分、消息及网页阅读。活动通过视图绑定承载组合界面，页面状态与任务由公开控制器驱动；55 个用法条目可逐项执行并展开中文代码，构建门禁校验公开归档摘要。

复制[快速开始目录](../examples/quick-start/)即可得到带独立设置文件、应用入口及标准 Gradle Wrapper 的 Android 根项目，无需复制框架源码。已验证工具链为 JDK 21、Gradle 9.9.2、Android Gradle Plugin 9.5.3、Kotlin 插件与编译器 2.4.21、SDK 37.2、Build Tools 37.0.0，最低系统为 API 26。这是本消费者的验证环境，不代表所有历史宿主都应升级。

设置文件保留 Google、Maven Central 和 JitPack 仓库，应用模块直接声明：

    dependencies {
        implementation("com.github.asasa868:DuskMVX:1.4.0")
    }

需要自动注册模块时，在声明模块实现的模块应用 `com.google.devtools.ksp` 插件，并添加 `ksp("com.github.asasa868:DuskMVX:1.4.0:ksp")`。处理器与运行库是同一个坐标，不要声明独立的 `auto-service-ksp` Maven 模块，也不要把处理器放入 `implementation`。`@AutoService(BaseApplicationLifecycle::class)` 会生成 `META-INF/services/com.lzq.dawn.base.app.BaseApplicationLifecycle`；注解由运行库传递提供。也可使用 `src/main/resources/META-INF/services` 显式注册模块实现。

[应用入口](../examples/quick-start/app/src/main/java/com/example/duskmvx/quickstart/QuickStartApplication.kt)继承 BaseApplication；[页面入口](../examples/quick-start/app/src/main/java/com/example/duskmvx/quickstart/QuickStartActivity.kt)读取框架应用并实际校验字符串资源重载。启动后的预期文本是“DuskMVX 已初始化：com.example.duskmvx.quickstart”。应用及启动页面已登记在示例清单，不需要在既有页面层之外安装其他容器。

在复制出的独立目录中，Windows 使用 `gradlew.bat :app:verifyPublishedCoordinate :app:testDebugUnitTest :app:assembleDebug`，其他平台标准入口为 `bash gradlew`。本仓库开发验证一律使用后文的 Windows 构建入口。

## 既有项目渐进接入

先在既有项目添加相同仓库和公开依赖，再按需参考[渐进目录](../examples/gradual-integration/)，无需整套复制其工程配置。示例保留 [ExistingApplication : Application](../examples/gradual-integration/app/src/main/java/com/example/duskmvx/gradual/ExistingApplication.kt) 和[原生页面](../examples/gradual-integration/app/src/main/java/com/example/duskmvx/gradual/ExistingDashboardActivity.kt)，仅在原初始化序列后调用 DawnBridge.init(this)，在需要的页面查询网络连接状态。

现有页面、网络请求和仓库层可以继续使用。需要框架网络时另外创建 [NetworkExampleService](../examples/gradual-integration/app/src/main/java/com/example/duskmvx/gradual/NetworkExample.kt)，该实例不会替换宿主已有请求客户端。只接入数据库、状态管理或 UI 时同样可以单独引入相应公开类型。渐进目录本身也是带标准 Wrapper 的独立消费者，可用于隔离依赖兼容问题。

宿主已有客户端和认证配置时，参见[宿主网络复用配方](network-reuse-recipes.zh-CN.md)：普通请求通过现有覆写点复用客户端；1.3.0 已发布并纳入 1.2 开发周期完成的 SSE 与 WebSocket 客户端借用工厂，独立消费者默认使用公开 1.4.0。

首次 DawnBridge.init 保存应用、初始化 ToastUtils 并注册生命周期回调，随后提前返回；CrashUtils、LogUtils 的初始化仍在后续分支，不会在首次初始化执行。对同一应用重复初始化也不会重新应用调试标记。示例只读网络状态不需危险权限；Dawn 清单不再合并注入定位和通知权限，Wi-Fi、存储、通知等工具各自的系统等级、运行时权限和调用线程限制由宿主按实际功能声明和请求。调用 `NotificationUtils.notify` 的宿主需自行声明 `POST_NOTIFICATIONS`；该方法的 `@RequiresPermission` 会让接入方 lint 给出提示，未授予时方法静默返回。

## API 范围与边界

清单涵盖应用初始化与模块生命周期、公共页面及状态、MVVM、MVI、网络与自定义响应、Room、工具、加载 UI、WebSocket、SSE 和生成绑定类型。完整签名保留类型、构造器、函数重载、属性、接收者、空值、默认参数、弃用、可见性与 JVM 对应项，没有按显式 public 关键字筛选源码。

既有 1.0.x 公开 API 专项清单为二千二百九十四项，包括套接字客户端公开构造器和关闭握手回调；1.1.0 新增插件入口的用法与运行验证单独列于本文末尾，不沿用旧清单数量作为新版本全量结论。默认参数桥接和私有字段合成访问器仅作为字节码表示单列。三个枚举的取值数组、名称查找及项集合方法仍可由消费者直接调用，不能免除示例。

- 原始 JVM 声明保留描述符、继承、泛型、注解、常量和编译标记。
- 语言元数据声明保留所有可见与不可见候选；完整消费者目录补齐枚举项、Java 额外重载和 Java 可见但不属于 Kotlin 公开契约的实现。
- 逐 JVM 分类区分属性访问器、默认参数桥接、合成成员、文件门面与真正声明。数据类合成成员必须有元数据证据，普通声明不能冒充生成项。可调用的合成复制、解构和比较方法仍须真实示例，仅字节码表示层桥接不重复计算。
- 继承表将本库父类声明和外部依赖边界分开列出。AndroidX、Room、OkHttp 等父类能力不重复算作本库自有 API；构造、线程、权限和生命周期契约仍适用。
- 公开 1.4.0 使用同一坐标的 `ksp` classifier 生成服务描述文件；仍须在最终安装包中验证 `ServiceLoader` 真实发现模块。继承 `BaseApplication` 时会自动分发模块生命周期；保留既有 `Application` 且仅调用 `DawnBridge.init` 时不会自动改造成模块代理链。空的导航、网页和 Compose 目录不算已提供能力。

查询按模块、类或完整方法签名进行；属性标识包含接收者及完整返回类型：

机器查询脚本与覆盖表仅用于本地维护，不随仓库交付；使用者按上述中文用法指南、示例源码与测试入口定位 API，不以机器清单替代真实调用证据。

查询输出保留所有匹配重载的完整标识、语言可见性、内联标记、对应声明与覆盖条目；无结果返回非零。查询仅提供盘点与示例定位，不能充当实际调用或通过证据。

## 完整可执行案例

每个链接都指向可编译源码中的实际准备、调用和独立断言。表格是已实施场景索引，全部声明的逐签名状态仍以覆盖表和门禁结果为准。

| 场景 | 完整源码 | 输入与固定预期 |
| --- | --- | --- |
| 空值、空白、比较、大小写、反转、宽窄字符和格式化 | [字符串测试](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/QuickStartApiTest.kt) | 空值长度为零；Dusk 反转为 ksuD；宽窄字符往返一致 |
| 框架应用启动、页面重建、重复初始化和资源释放 | [快启生命周期](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/QuickStartLifecycleTest.kt) | 门面应用为宿主；重建后没有旧页面；后台通知一次；销毁后活动列表为空 |
| 保留宿主应用与页面基类 | [渐进生命周期](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/GradualLifecycleTest.kt) | 保留既有包名；重建及销毁及时释放旧页面 |
| 整数信封与自定义嵌套信封 | [网络测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/NetworkExampleTest.kt) | 成功实体编号七；嵌套实体标题“嵌套” |
| 业务、HTTP、空响应和非法响应错误 | [网络测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/NetworkExampleTest.kt) | 业务处理器收到四零一；HTTP 五零三保留错误体；空及非法正文进入指定错误分支 |
| 请求/响应转换器、自定义响应契约、调用适配器与Java可见辅助入口 | [公开契约消费者示例](../examples/gradual-integration/catalog/public-contracts/使用说明.md)、[网络契约测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/contracts/NetworkConverterContractsTest.kt)、[Java辅助测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/contracts/JavaVisibleHelpersContractTest.java) | 请求固定JSON与媒体类型；成功/401响应解析、解析器错误、关闭响应体；Java输入固定异常、制式映射及版本阈值 |
| 请求取消与受控超时 | [网络测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/NetworkExampleTest.kt) | 到达服务后取消请求；一百毫秒读取超时抛 I/O 异常；均不误报业务错误 |
| 多行事件、标识、默认事件名与正常结束 | [流式测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/StreamingExampleTest.kt) | 标识为七；数据以换行连接；正常结束只请求一次 |
| 空流、未闭合帧、错误状态和错误媒体类型 | [流式测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/StreamingExampleTest.kt) | 不虚构事件；非法响应通过异常通知 |
| 取消、截取一条、传输重试与回调异常 | [流式测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/StreamingExampleTest.kt) | 取消及截取释放连接；最多重试一次；回调异常传播给收集者 |
| 套接字配置 | [流式测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/gradual/StreamingExampleTest.kt) | 连接超时单位秒，重试间隔单位毫秒；自定义队列容量十六 |
| 文件、路径、线程、命令、日志与网络工具 | [输入输出组](../examples/gradual-integration/catalog/io/使用说明.md) | 每个输入与断言见贡献表；失败、部分语义和设备待验项保持未完成 |
| 算法、转换、日期、正则与摘要 | [算法组](../examples/quick-start/catalog/algorithm/README.md) | 固定输入及预期见各测试；Android 环境条件单独列出 |
| 状态、双模型、仓库、页面重建与模块服务 | [架构组](../examples/gradual-integration/catalog/architecture/README.md) | 状态逐分支分发；两种页面分别显示模型视图和意图结果四十二；服务描述文件实际发现模块 |
| 数据库配置、真实读写、迁移、事务及设备行为 | [数据库组](../examples/gradual-integration/catalog/room/README.md) | 两代真实数据迁移保留行；事务异常回滚；自动关闭后重开、独立实例失效通知 |
| 片段重建、事件交付、粘性事件和解除订阅 | [片段测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/architecture/FragmentCatalogTest.kt)、[事件测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/architecture/EventBusCatalogTest.kt) | 销毁视图后旧绑定失效；重建后保留模型并只交付一次；解除后不再接收事件 |
| 加载视图、形状和弹窗构造配置 | [加载测试](../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/architecture/LoadingUiCatalogTest.kt) | 两个兼容视图名称及各构造器可用；精确配置文本；隐藏并释放；弱独立断言仍保留部分语义 |
| 图像、资源、尺寸、剪贴板和真实清单元数据 | [平台工具组](../examples/gradual-integration/catalog/android-platform/README.md) | 固定像素、完整字节、恢复系统度量和剪贴板；真实安装双包验证七个元数据重载；相册仍未执行 |
| Java根应用、模块代理与标准服务发现 | [Java初始化测试](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/JavaRootApplicationTest.java) | 由Root自动分发模块回调；前台任务执行、后台完成后断言、配置/低内存/终止及上下文释放 |
| 三个枚举的九个生成方法 | [枚举测试](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/EnumApiTest.java) | 完整固定顺序；数组副本；合法及非法名称；entries完整内容及不可变性 |
| AAR内生成视图绑定 | [绑定测试](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/GeneratedBindingApiTest.java) | 两个dialog inflate重载、merge挂载、bind/getRoot及四个公开字段身份；绑定后文本可见 |
| 默认模块、基础应用及Provider初始化 | [初始化测试](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/InitializationApiTest.java) | 网络回调和监听释放；前台任务精确返回；Provider与模块将门面从先前应用切换为宿主 |
| 根UI初始化顺序与释放 | [UI生命周期测试](../examples/quick-start/app/src/test/java/com/example/duskmvx/quickstart/RootUiLifecycleTest.java) | Activity先ready再view/data/request/observer；Fragment先owner再view/data/request；视图销毁释放弹窗及网络监听 |

网络例在随机本地端口启动受控服务，测试结束关闭。默认错误处理器会使用 Android 日志，相关测试使用已初始化宿主的模拟运行环境；不能以没有 Android 桩的纯虚拟机运行结果代替。

SseClient.connect 返回冷流，每次收集独立建连。回调会在网络或收集协程线程执行，更新界面须切换主线程；响应必须为二百状态和标准事件流媒体类型；正常结束不重试，取消收集会取消当前请求。示例用五秒总截止时间防止悬挂。

正式版允许直接调用 `WebSocketClient(url, config = WebSocketConfig(), strategy = DefaultWebSocketStrategy())`。构造后立即连接，策略注册发生在连接之前；应在打开连接回调后发送消息，文字与二进制接收分别交给策略。连接、读取和写入超时单位为秒，重试间隔单位为毫秒，最大重试次数为零时关闭重试。持有者在对应生命周期结束时调用 `close()`，该方法可重复调用并永久停止重连，关闭后的发送被忽略。策略回调在后台协程执行，允许挂起等待认证回复；界面更新须切主线程。对端关闭帧会被应答并完成握手。

## 其他能力的准备条件与剩余范围

Room 使用前注册 DawnRoom 配置并先初始化应用。数据库首次构建后相应迁移配置冻结，默认 enforceReleaseSafety 会禁用主线程查询及破坏性迁移。完整示例涵盖插入、查询、迁移、事务、清理和关闭，以及配置构建器与配置对象的独立非默认值及完整文本。1.0.1 重复注册会保留安全开关、查询观察器等配置。

MVVM/MVI 需要相应 Repository、ViewModel、ViewBinding、状态观察和宿主生命周期；视图销毁后不能保留旧 binding。正式版取消请求不会进入业务失败回调，取消等待中的加载状态以中性状态结束；片段销毁和重建、事件交付、加载后恢复分别由生命周期及设备例验证。

## 验证与防漂移

外部复制消费者目录后使用其自带标准 Wrapper（Windows 为 `gradlew.bat`，其他平台为 `bash gradlew`）：

    bash gradlew :app:verifyPublishedCoordinate :app:testDebugUnitTest :app:assembleDebug

公开层核验实际渠道坐标和固定 AAR 摘要；本地候选层使用 `-PcandidateRepository`、`-PcandidateVersion`、`-PcandidateSha256`、`-PcandidateAar` 四个显式参数。公开与候选参数不可混用。

渐进消费者在公开与本地候选模式下均编译 `src/test` 和 `src/testCandidate`，并加载对应测试资源；目录名称不改变实际依赖身份。历史公开 1.0.1 的快速开始 79 项、渐进接入 1841 项测试结果仍只属于该版本。历史 1.1.0 执行了两条普通路径的 Debug/R8 构建与真机冷启动，以及插件三配置共 9 项单测和六包真机断言，当时未重跑两个普通示例的完整单测或全量 `androidTest`。当前 1.4.0 与历史版本的结果分别记录如下，启动与插件探针不代替完整设备测试。

Kotlin 源码的 internal 与 JVM 公开边界分别记录。`RootApplication` 构造器和 `ModuleApplicationProxy` 在固定 AAR 中可由 Java 直接调用，见 [Java 根应用](../examples/quick-start/app/src/main/java/com/example/duskmvx/quickstart/RootOnlyApplication.java) 与 [标准服务模块](../examples/quick-start/app/src/main/java/com/example/duskmvx/quickstart/CacheModuleLifecycle.java)。`RootOnlyApplication` 是可选接入入口；选用时在宿主 Manifest 的 application.name 配置它，默认快启仍使用 `QuickStartApplication`。

入库 CI 已配置两个发布库的构建/测试与 lint、两个独立消费者工程的 assemble，以及 `:dawn:dawnApiCheck` 与 `:auto-service-ksp:checkKotlinAbi`；ABI 检查与公开坐标的行为回归分别记录。1.4.0 已于 2026-12-07 发布；提交 CI 与公开消费者验收分别记录，精确范围见下文 1.4.0 验证记录。本地 2294 行为验收与 ABI 检查分列，不互相替代。真实发布、Central 交接、标签和发布后文档切换顺序见[发布执行手册](release.md)。

## 已验证组合与已知限制

### 1.4.0 验证记录（2026-12-07）

本版交付 Compose 页面、配方及对照消费者，Dawn 框架源码与公开接口相对 1.3.0 零改动。公开坐标为 com.github.asasa868:DuskMVX:1.4.0；AAR 摘要为 b5bb8cda45e598d670a47d3d614a2df7eed6d53d934368099aea01cdb5309666，KSP 摘要为 c48c4d4aa7bee438e2534b7be2f3015b4a83738be70a5e7d46d56f181ba2aab6。运行库、处理器和源码均与 GitHub Release 对应资产逐字节一致，POM 与模块元数据的渠道差异单列。

| 消费者 | 实际完整单测 | Debug 与 R8 构建 |
| --- | ---: | ---: |
| quick-start | 79 | 2 包 |
| gradual-integration | 1854 | 2 包 |
| plugin-initialization | 9 | 6 包 |
| compose-migration | 17 | 4 包 |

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

2026-12-03 对公开 `com.github.asasa868:DuskMVX:1.1.0` 完成仓库外、独立 Gradle 缓存验证，框架产物直接由 JitPack 解析。运行库 AAR 的 SHA-256 为 `4ded6e3984b1fd4b6d3337e8d5a6631bd34b4d65174940abf30daf97dd38ec2d`；处理器 `ksp` 分类器为 `ea00eac9bae5e75e60ccd892d3fa13933b812479864cfd3e93ebdb9d60313122`。这是 1.1.0 的历史记录；三个独立示例当前默认依赖已切至 1.4.0。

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

CI 只执行检查，不自动更新基线：

    ./gradlew :dawn:dawnApiCheck :auto-service-ksp:checkKotlinAbi

确认公开契约变更符合预期后，人工更新原生 `.api` 并随变更审查提交：

    ./gradlew :dawn:dawnApiUpdate
    ./gradlew :auto-service-ksp:updateKotlinAbi

`dawn` 使用 BCV 0.18.2 官方任务类型显式绑定 release AAR 的 `classes.jar`（AGP9 自动注册不可用，属已验证适配），检查前会验证 AAR、唯一 `classes.jar`、ZIP 有效性与 `.class` 存在，并拒绝空基线与空生成结果。范围是 BCV 原生 Kotlin/JVM 公开契约：`SDCardInfo` 的 `internal` 构造器虽然 Java 可调用，仍会被官方元数据过滤；因此不能宣称全部 Java 可见 JVM 面都已保护。二进制 API 检查不替代 2294 项本地行为验收。

## 公开 1.4.0：Kotlin 插件初始化

1.1.0 基于 1.0.1 兼容新增且 1.4.0 继续提供 DuskMVX.initialize(application) 的显式 install 入口；核心负责宿主和状态，日志只在安装后应用实际总开关。完整代码、幂等与冲突处理、脱敏快照及旧入口共存见[插件初始化中文用法](api/usage/plugin-initialization.zh-CN.md)，实际可运行工程见[独立插件示例](../examples/plugin-initialization/)。该工程默认排他解析公开 JitPack 坐标，校验运行库和处理器摘要；只有显式提供完整候选参数时才使用本地 Maven 候选。

仅核心、不安装日志与安装日志后关闭是不同配置；首次显式成功后改变插件集合或值会明确冲突，不做热替换。普通 Application 不会因核心插件自动成为业务模块代理，示例的服务回调验证为显式发现和分发。新增 Java 专用入口不属于本轮范围。

## Compose 渐进迁移

横幅列表的两种界面、生命周期收集、一次性效果、所有者与恢复基线见[Compose 渐进接入配方](compose-progressive-integration.zh-CN.md)。
