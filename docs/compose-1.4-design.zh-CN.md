# 1.4 Compose 渐进接入最小设计

> 发行范围：1.4.0 交付页面示例、配方和独立对照消费者；Dawn 框架源码与公开接口相对 1.3.0 零改动。本文保留设计时点的待验证表述，实际实现及验证以[接入配方](compose-progressive-integration.zh-CN.md)和[接入记录](integration.md#已验证组合与已知限制)为准，不把设计清单当成运行证据。

日期：2026-12-04。阶段：E1，立项前置设计。核对基线：master@3482c93cab2408d7b635c1cf03458b615d7bc39f，研究开始时工作区干净。本轮只新增本文，不实施页面、改依赖、增加公开接口或执行构建、设备测试、提交、推送、发布及远端流水线；不涉及 DuskKMP。

**推荐先交付真实列表页面和生命周期配方，新增 Dawn 公开接口为零；Compose 及其生命周期依赖仅由示例和主动选择 Compose 的消费者声明。** 页面业务组合现有 PageController，不继承旧页面基类。1.3 唯一状态、效果与任务契约仍见 [既有设计](state-effect-task-strategy-design.zh-CN.md) 和 [实现说明](state-task-1.3-implementation.zh-CN.md)，本文只定义 1.4 示例业务及接入方式。

## 一、立项依据与现状核实

| 对象 | 当前事实与证据 | 对设计的约束 |
|---|---|---|
| Compose 页面 | examples/modules/main-compose/src/main/java/com/example/main_compose/MainActivity.kt:39 的 ComponentActivity 入口只调用 Greeting；SearchBar 仅编辑本地文本，出现在预览中 | 当前没有业务列表、PageController、状态及效果收集，输入框不等于 Dawn 接入 |
| 示例依赖 | examples/modules/main-compose/build.gradle.kts 是 Android library，启用 Compose 插件，依赖 dawn、activity-compose、Compose 平台、Material、工具与两个 Accompanist 库 | 是宿主打包的业务模块，不是独立应用或既有发布制品；不顺带清理主题依赖 |
| 版本目录 | gradle/libs.versions.toml：Compose 平台 2026.11.01；Activity/Activity Compose 1.13.0；Lifecycle 2.11.1；Kotlin 2.4.21；协程 1.11.0 | 沿用已固定版本；没有 lifecycle-runtime-compose、lifecycle-viewmodel-compose 别名或直接声明 |
| Compose 平台 | 官方该平台 POM 的 runtime、ui、foundation、material、ui-test-junit4 为 1.13.0，material3 为 1.5.0；目录另有带显式版本的别名 | 平台不控制 Lifecycle；声明版本不等于最终解析版本，发布前保存依赖图 |
| 官方生命周期适配 | 从 Google Maven 取得 lifecycle-runtime-compose:2.11.1、Android 变体 POM 和源码归档，均返回 200；源码 StateFlow 重载以当前 value 为初值，默认阈值 STARTED | 可使用官方函数；资料可下载不表示候选消费者已经编译运行 |
| Dawn 边界 | dawn/build.gradle.kts:95 起已有 Lifecycle、协程等 api 依赖，未启用 Compose 或声明 Compose 依赖；当前唯一公开框架制品为 dawn | 不把 Compose 类型带入 dawn 公开签名；现有传统消费者也不是完全没有 Lifecycle 成本 |
| 传统页面 | examples/modules/app/src/main/java/com/lzq/dusk/mainMvvm/MainActivity.kt:21 使用 ViewBinding、ViewModelProvider 和旧基类；MainViewModel.kt:16 用旧回调入口与 LiveData | 保留旧演示，新对照页显式采用 1.3 控制器，不自动转换旧模型 |
| 1.3 组合案例 | statetask/ManagedScenarios.kt:24 组合控制器；ManagedScenariosActivity.kt:63 以 STARTED 重复收集，但页面用代码创建控件 | 可复用组合及恢复思路，不能冒充 ViewBinding 对照已经完成 |
| 已有业务数据 | app/network/MainApi.kt:17 有 banner/json；MainService.kt:14 提供宿主网络适配；statetask/CachedBannersViewModel.kt:30 演示不可变横幅及刷新 | 真实横幅列表可复用；首版标题搜索在本地完成，不虚构已有远端搜索接口 |
| 1.3 稳定性证据 | 实现验证记录载有修复后 578 项通过；.claude/workflow/evidence/release-1.3.0/completion-report.md 另有候选、公开消费者及模拟器记录 | 已具备继续设计的历史证据；不同快照的计数不相加，本轮未重跑，不宣布 1.4 已通过 |

上述 app 路径均位于 examples/modules/app/src/main/java/com/lzq/dusk/。代码通过现有代码图及定向读取核实。旧 CLAUDE.md 中工具链、测试、版本描述已有过时内容，实际值以当前目录及脚本为准：ProjectConfigs 声明最低系统 26、编译系统 37.2、目标系统 37、Java 虚拟机目标 17；这些不是已验证兼容范围。

可追溯需求是负责人提出的“既有应用仅替换一个页面，继续使用 1.3 状态与任务能力”。把它落到现有内容浏览业务：查看列表、按标题查找、主动更新、失败重试、打开内容。当前问候语和输入预览没有覆盖这些路径，1.3 页面也尚未证明重组行为。

这构成可实施的消费者用例，尚不等于已有外部产品采用，或需要新增框架适配。负责人确认该业务覆盖真实需求后才进入页面实现；完成本文行为及消费者门禁后才形成发布候选。配方满足需求就交付配方，不把组件数量当成版本价值。

## 二、V140-01：真实页面与业务契约

### 2.1 页面流程与数据来源

页面展示横幅标题列表，以内容编号作稳定条目键；图片不是验收前提，不因此新增图片库。输入即按标题过滤，清空恢复全部内容；刷新重新获取整个列表。首屏失败显示整页错误和重试，有旧内容时保留列表并显示局部错误。请求成功为空与搜索无匹配、请求失败分别展示。

首次加载在视图模型初始化时触发一次。重试复用刷新入口，刷新成功产生一次轻量提示；点击条目通过宿主回调打开内容。生产仓库借用 MainService.getApiService().getBanner()，将 DawnHttpResult 失败映射为业务错误，复制可变实体为不可变条目。测试注入可控仓库，覆盖延迟、失败、空结果与取消；公网连通另记，不作为稳定断言。

首版是本地标题搜索，编辑不产生网络访问，不新增服务器接口、分页或缓存体系。受控延迟及错误仅用于测试和显式调试入口，不用随机数据冒充真实业务。真实需求若必须远端搜索，应调整本节契约及竞争测试。

### 2.2 示例状态模型

以下是示例类型的设计签名，不是新增 Dawn API 或已实现代码。集合必须复制，不能暴露外部可变实体或可变列表。

~~~kotlin
data class ContentItem(val id: Int, val title: String, val url: String)

data class ContentListState(
    val query: String = "",
    val sourceItems: List<ContentItem> = emptyList(),
    val visibleItems: List<ContentItem> = emptyList(),
    val sourceRevision: Long = 0,
    val visibleQuery: String = "",
    val visibleRevision: Long = 0,
    val hasLoaded: Boolean = false,
    val loadError: String? = null,
    val searchError: String? = null,
    val lastSuccessAt: Long? = null,
)

sealed interface ContentListEffect {
    data class Message(val text: String) : ContentListEffect
}

interface ContentRepository {
    suspend fun load(): List<ContentItem>
}
~~~

模型组合 PageController<ContentListState, ContentListEffect>，暴露只读 state、effects、tasks；页面事件为 onQueryChanged(query: String)、refresh()、retry()，初始化只调用一次 refresh()。筛选异常只重试当前筛选，不因此刷新网络。query 是编辑内容，visibleQuery、visibleRevision 标识已呈现结果所属查询与数据版本；新筛选完成前保留旧列表，显示“正在筛选”，不能把 A 的结果标为 B。成功空列表保留 hasLoaded=true。

加载提示按 tasks 的相应键计数派生，错误和成功时间归业务状态。任务快照包含已取消但尚未物理退出的任务，不能把取消请求等同于加载已经结束。

### 2.3 任务键与竞争设计

| 操作 | 键及策略 | 字段所有权与行为 |
|---|---|---|
| 首次加载、刷新、数据错误重试 | content:refresh，IGNORE_WHILE_RUNNING | 连续触发只访问数据源一次，结束后可再次触发；修改原始列表、数据版本、加载错误、成功时间，随后启动最新筛选 |
| 输入、清空、刷新后重筛、筛选错误重试 | content:search，LATEST | 捕获查询及原始列表版本，旧任务失去提交权限；修改可见列表、对应查询与版本、筛选错误 |
| 未来真正独立区域 | 首版不新增；需要时使用各自 region:<name> 与 PARALLEL | 不同区域独立字段、错误和取消句柄；复用 1.3 并行例子，不为展示策略增加无业务价值请求 |

运行中同键不能交替使用策略。1.3 搜索与刷新例子的结果字段各自独立，不能直接照搬成同一列表的两个任意写入者。跨键竞争由业务补全，因为控制器最新保护只作用于同键：

1. 请求成功后经当前 TaskContext.updateState 提交不可变原始列表并递增 sourceRevision；成功提交后，在归约器外启动当前查询的筛选。归约器不得提交任务、访问仓库或嵌套更新。
2. 筛选捕获 query、sourceRevision 和原始列表快照；必要计算切到后台，回主线程经任务上下文提交。归约时还比较当前 query 与 sourceRevision，不匹配则保留原状态，防止旧数据上的筛选覆盖刷新结果。
3. 输入同步更新 query 并启动 LATEST 筛选；刷新成功读取当时的 query，不使用刷新开始时的旧查询。主线程事件串行加版本检查覆盖输入与刷新两种到达顺序。
4. 刷新失败只更新 loadError，保留数据、筛选结果及成功时间；筛选失败只更新 searchError。请求回写必须走任务上下文，不能直接捕获控制器写状态绕过守卫。
5. 数据提交及重筛启动后再发送刷新成功提示，避免慢订阅者阻碍数据落地。背压仍可能让刷新任务暂未结束，此时重复刷新继续被忽略；不得依赖提示处理完成才显示结果。

筛选成功、失败都检查所捕获查询和数据版本，旧失败不能给新数据挂上错误。刷新或筛选开始时清理其所属错误应放在被接受的任务块内，不能让被忽略提交清除当前错误。取消保持中性，不映射为业务失败；不在取消后的 finally 中直接更新控制器。onQueryChanged 对相同查询不再提交任务，显式筛选重试仍允许同查询重新执行。

首版不加防抖，本地小列表立即筛选；可控延迟仅用于验证最新策略。未来确需防抖时放到模型事件处理内并测试时钟和取消，不能靠重组重建输入流。

### 2.4 Dawn 接入完成判据

真实仓库由控制器任务管理；页面从 PageStateSource 展示内容、从 tasks 展示工作状态、从 PageEffectSource 接收一次提示；搜索与刷新竞争有断言；同业务传统界面对照、生命周期、重建及外部候选消费者全部通过第七节。声明依赖、调用工具类、显示静态列表或仅编译通过均不满足。

## 三、V140-02：生命周期收集与所有权

采用官方 StateFlow.collectAsStateWithLifecycle(lifecycleOwner = owner, minActiveState = Lifecycle.State.STARTED)，状态源是模型内稳定实例；tasks 同样收集。官方函数已处理初值、重启和组合退出，不另造 rememberPageState、页面父类或自动请求钩子。

模型由 ViewModelProvider 从明确的 ViewModelStoreOwner 获取；控制器借用 viewModelScope。首次请求属于模型，不能放在组合函数体、状态 getter、条目或普通 remember 中。也不依赖 LaunchedEffect(Unit) 发请求，因为组合离开再进入会重启；宿主若需主动初始化，调用模型内有防重的 ensureLoaded()，不能用页面局部布尔值替代。

| 生命周期事件 | 状态收集与任务 | 契约 |
|---|---|---|
| 初次组合但未 STARTED | 读取 StateFlow.value 作初值，尚无活跃收集 | 首次请求由模型决定，与重组次数无关 |
| 达到 STARTED | 收集 state、tasks | 保证最新值，允许合并中间更新，不是事件日志 |
| 普通重组 | 复用状态源与 owner | 不创建请求、控制器、仓库、数据库或连接 |
| 低于 STARTED | 取消对应收集 | 模型任务继续，停止观察不等于取消数据加载 |
| 恢复 STARTED | 重新订阅并呈现最新值 | 在稳定绘制后断言，不承诺每个中间值或零帧过渡 |
| 移出组合 | 释放组合收集协程 | 保留返回栈或 Activity 模型可继续存活，不在模型留视图回调 |
| 配置重建 | 旧组合销毁，新组合读取同一保留模型 | 进行中任务继续，已完成请求不重发，旧效果不重播 |
| 真正结束并清理模型所有者 | viewModelScope 取消，控制器自动关闭并清键 | 不在 DisposableEffect 关闭共享模型，也不取消宿主其他任务 |

owner 应代表业务页面：单 Activity 示例用 Activity；Fragment 用 viewLifecycleOwner；返回栈由宿主提供入口 owner。Activity 仍 STARTED 不表示其隐藏标签停止收集，标签需移出组合或采用宿主页面生命周期；不为此引入导航库。

配置重建保留 query、原始及筛选内容、错误、成功时间和进行中任务。恢复输入只呈现已有查询，不能再次提交搜索；传统界面设置文本时比较值或临时屏蔽监听。真正关闭 Activity 后再进是新模型，应重新加载；不同 Activity 默认不共享实例。进程死亡默认初值并重载，不承诺 SavedStateHandle、持久缓存、任务恢复；滚动、光标、键盘属局部界面状态，按需使用官方保存机制，不等于业务跨进程持久化。

自研 produceState 加 repeatOnLifecycle 会重复拥有初值、重启键、取消和调度责任。只有多个实际页面出现官方配方无法清楚表达的稳定重复负担，才先在示例内部提取辅助函数；本轮不发布未经需求证明的转换容器。

## 四、V140-03：一次性提示与宿主导航

效果不 collectAsState，不缓存最后效果后在组合体执行，不随每次重组启动 collector。每个逻辑页面只设一个处理器，回调变化用 rememberUpdatedState；模型或 owner 变化才重启。

以下为配方核心，不是已实现页面；onMessage 是主线程快速非挂起宿主回调，不存入模型：

~~~kotlin
val owner = LocalLifecycleOwner.current
val currentOnMessage by rememberUpdatedState(onMessage)
val source = model.effects

LaunchedEffect(source, owner) {
    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        source.collect { effect ->
            when (effect) {
                is ContentListEffect.Message -> currentOnMessage(effect.text)
            }
        }
    }
}
~~~

演示采用即时提示并断言回调计数。若在 collect 内挂起显示 Snackbar，下一条交接会背压，必须照契约测试；不通过无界队列、后台永久订阅、buffer 或 collectLatest 暗改顺序和取消。TaskFailure 是非挂起回调，更新错误状态即可，不能在其中直接调用挂起 emitEffect 或另开脱离任务寿命的协程。

- 无订阅者丢弃；停止期间的提示不在返回后补发，不进入保存状态。
- 向投递开始时活跃订阅快照广播，不是竞争消费。两个界面订阅同模型会各收到一次；统计者不能额外执行提示或导航。
- 慢订阅者形成发送背压，快订阅者可独立收到该条；发送返回代表交接，不代表提示展示或业务处理完成。
- collector 离开解除自己的交接，发送者取消继续传播；临界停止与投递相撞不承诺恰好一次，已交接行为不可撤回。重组不重复不能扩写成所有竞争下绝不丢失。
- 必须返回后补办的工作应成为可恢复业务状态与确认流程，不修改本版零重放契约。

内容点击直接在事件内调用宿主 onOpenItem(id, url)，宿主决定现有 Activity、浏览器或自身导航并校验目标；不根据组合体中的“选中项”自动导航，不为点击虚构任务。后续确需异步检查后导航，才增加示例级 OpenContent 效果，通过同一处理器转调宿主，仍遵循停止期丢弃。首版用提示证明效果路径，用点击回调证明宿主边界，不新增导航控制器、路由注解或全局导航框架。

## 五、V140-04：渐进迁移与模块安排

| 层 | 推荐位置与职责 | 边界 |
|---|---|---|
| 业务类型及模型 | main-compose 的 content 包，放 ContentItem、ContentRepository、ContentListState、ContentListViewModel；只导入 Dawn、Lifecycle、协程 | 不导入 Compose 或 ViewBinding，不进入 dawn 稳定接口；两类界面引用同一类及业务方法 |
| 生产仓库 | examples/modules/app 借用现有 MainService，复制实体 | app 已依赖 main-compose，不能反向依赖 app；不搬迁或改写旧缓存页 |
| 工厂注入 | main-compose 定义仅示例使用的 ContentDemoDependencies，由宿主 Application 提供 ViewModelProvider.Factory | 两类页面取得同类模型和同仓库实现；工厂只捕获应用资源，不能捕获 Activity、binding、View、导航回调 |
| Compose 页面 | main-compose/MainActivity 和内容 Route，替换 Greeting 主入口；展示 Screen 接收状态及事件 | 不继承旧页面基类，预览传静态状态，不启动模型和网络 |
| ViewBinding 对照 | app 新增对照 Activity 和布局，复用同一模型类、工厂、仓库 | 以 STARTED 收集状态、任务、效果；绑定及监听由页面持有；Fragment 版本按视图生命周期清空绑定 |

ContentDemoDependencies 的方法可为 contentViewModelFactory(): ViewModelProvider.Factory，仅解决示例依赖方向，不是新依赖注入系统。独立消费者按自己的结构创建模型与仓库，无需依赖示例模块或实现该接口。示例跨模块所需 public 可见性不等于新增 Dawn 对外接口承诺。

对照页提供相同列表、搜索、刷新、失败和重试输入，同受控数据得到同业务状态。两个 Activity 默认各有模型实例，这是共享业务实现，不承诺自动跨 Activity 保留查询。若需演示同一实例即时换 UI，在单宿主中切换 ComposeView 与绑定布局，保留模型所有者；无需全局单例。

收集器及界面回调属于页面，控制器属于模型，仓库资源由模型或应用借用；旧页面销毁后取消对应收集。构造、主动更新、launchTask、显式 close 均在主线程；耗时计算与阻塞工作显式切调度器，归约快速无副作用；句柄可任意线程取消。借用网络客户端或数据库不随页面结束关闭。只有模型存活期内保留业务状态，不意味着新所有者或进程重启自动恢复。

## 六、V140-05：依赖与接口评审

### 6.1 三种候选方案

| 方案 | 依赖与兼容影响 | 成本与触发条件 | 结论 |
|---|---|---|---|
| A，仅配方，零新接口 | dawn 依赖图及 JVM 接口不因适配变化；主动使用 Compose 的消费者声明官方依赖 | 维护真实页面、配方、对照与生命周期测试 | 推荐，已覆盖本页需求 |
| B，dawn 内按需调用薄适配 | 公开签名若出现 Compose State、Composable 等，需暴露正确编译依赖；implementation 不能消除运行时传递，所有消费者可能承担 Compose 及版本对齐成本 | 需 Compose 插件、接口快照、二进制和生命周期测试；不调用不等于无依赖 | 暂不采用；compileOnly 也不是无需用户补依赖的兼容方案 |
| C，独立可选制品 | 原 dawn 可不增加 Compose 依赖，适配消费者主动选新坐标并对齐 dawn | 新增模块、元数据、发布、版本与支持边界，需额外隔离消费者矩阵 | 有实测体积或重复接入负担再专项提案，不预占坐标 |

B 或 C 只要新增制品或改变依赖边界，就必须另验 Kotlin、Java、纯传统界面与 Compose 消费者，不能只依靠主工程 project 依赖。新制品还需明确 Kotlin、Compose 插件、平台和 Lifecycle 组合；Maven 可下载不代表任意混配兼容。

实施阶段仅在目录增设 androidx-lifecycle-runtime-compose 别名，复用 Lifecycle 2.11.1，仅 main-compose 和外部 Compose 消费者 implementation 引用。模型从 Activity 的 ViewModelProvider 获取，因此无需 lifecycle-viewmodel-compose；以后选择 viewModel() 时才显式加依赖及所有者契约。测试侧沿用 Compose 平台 ui-test-junit4，必要时补 ui-test-manifest，不进 dawn 生产依赖。

固定版本 POM 及源码可取得；POM 的依赖管理条目不是全部直接传递依赖。最终记录 debug/releaseRuntimeClasspath、编译类路径、dependencyInsight、POM、模块元数据；不拿目录声明代替真实解析。

### 6.2 公开接口、语言及二进制

首版新增 Dawn 类型 0、函数 0、签名修改 0，不提公开 remember、collect 或效果辅助接口。不得更新 dawn/api/dawn.api 掩盖变化；实施后从实际归档运行 dawnApiCheck，保存与 1.3 比较。示例源码及配方不增加 Dawn 的 JVM 方法描述符。

Kotlin 使用既有 PageStateSource.state、PageEffectSource.effects、PageController.launchTask，组合式函数属于 Kotlin 页面接入。Java 传统消费者继续调用 1.3 接口，挂起任务仍带续体，复杂异步业务沿用自己的 Kotlin 桥；不新增 Java 版 Compose 回调。控制器现有线程、资源所有权、取消及错误约束不变，候选二进制兼容仍待验。

## 七、验收映射与测试计划

### 7.1 执行环境与证据

本节全是待实施测试，当前通过数量为零。编译、单元、集成、设备验收统一在 Windows 构建机独立目录执行；分配独占模拟器，不占他人实例。远端操作经 ~/.wbuild/win，项目任务使用 bash gradlew；WBUILD_ROOT 建议 C:/dev/DuskMVX-compose-1.4，该路径尚未创建或占用。

同一候选提交绑定源码摘要、AAR/KSP 和元数据摘要，发布到隔离 Maven 候选仓库。项目外两个消费者分别为纯 Compose 页面应用、不引入 Compose 的 ViewBinding 应用，都解析候选坐标，不能用 project 依赖或公开旧版本代替。沙箱包名隔离，安装与测试绑定唯一设备序列；候选发布不等于授权正式发布。

最低声明 API 26 与目标 API 37 均安排构建机模拟器；镜像不可用则明确未验证，不能用 API 34 代替。沿用 JUnit4、协程测试、Robolectric 验证业务及生命周期，Compose 设备测试断言语义节点及计数，ActivityScenario 验证重建。可控仓库与调度器控制竞争，不靠长延迟碰运气。视觉判断用 ARTEMIS，截图只作辅证。

### 7.2 可失败用例清单

表内 01～05 对应 V140-01～V140-05，所有执行位置均为构建机隔离目录，设备项均在上述专用模拟器。

| 编号／映射 | 刺激及断言 | 失败判据 | 执行环境 |
|---|---|---|---|
| C01／01 | 首次进入只调用仓库一次，真实编号及标题出现在列表，重新绘制计数不变 | 静态数据、无控制器或请求多次 | 单元及两类界面设备 |
| C02／01、02 | 至少 20 次由焦点、宿主计数等引发的重组，仓库与控制器创建数仍一 | 重组重建请求或控制器 | Compose 设备 |
| C03／01 | 挂起 A 筛选，B 先完成，再释放不合作 A，结果保持 B | A 覆盖 B，旧错误或效果进入页面 | 协程及设备 |
| C04／01 | 输入与清空只改本地列表，网络计数不增，清空恢复全部 | 本地搜索偷发网络或清空无法恢复 | 单元及两类界面设备 |
| C05／01 | 刷新中连点及重试只获取一次，结束后再点第二次 | 重复访问，忽略句柄取消原请求 | 协程及设备 |
| C06／01 | 旧数据筛选挂起，刷新得到新列表；覆盖输入与刷新两种顺序 | 旧数据或旧查询覆盖当前结果 | 可控仓库与调度器 |
| C07／01 | 首屏失败重试成功；有数据后刷新失败保留数据及成功时间 | 错误变空、清空旧数据或修改成功时间 | 单元及两类界面设备 |
| C08／01 | 空列表、无匹配、筛选异常分别展示并能重试 | 状态混淆，筛选失败误发网络 | 单元及设备 |
| C09／02 | 降至 CREATED 后订阅回基线；后台更新，恢复后稳定帧见最新值 | 停止仍收集或返回旧值 | 生命周期及设备 |
| C10／02 | 停止时模型任务继续；真正结束清理模型后任务取消、键清空 | 停止误关控制器或销毁后还能回写 | 生命周期及协程 |
| C11／02、03 | 已完成及进行中请求各 recreate；状态保留、请求不增、旧提示不播 | 误建模型、恢复输入重搜、旧提示重播 | 两类界面设备 |
| C12／03 | 一条提示后重组，回调累计一；替换回调后下一条只调用新回调 | 多 collector、重复提示或旧回调残留 | Compose 设备 |
| C13／03 | 完全停止且无订阅者时刷新完成，返回见最新数据但不补提示 | 重放、后台队列或持久效果 | 生命周期及设备 |
| C14／03 | 慢订阅挂起，快订阅收到下一条；发送等待慢交接，退出后可完成 | 全局顺序阻塞快订阅、吞取消 | 复用并回归 1.3 核心效果测试 |
| C15／03 | 用屏障制造投递与停止竞争，旧订阅释放、发送不永久挂起，新订阅无旧值 | 泄漏、重放；不要求竞争下恰好一次 | 协程与生命周期 |
| C16／03 | 点击条目宿主只记一次编号及地址，重组和返回不增加导航 | 组合体重复导航或模型持有 Activity | 两类界面设备 |
| C17／04 | 同仓库序列驱动两类界面得到同状态；若演示同所有者切换，模型实例不变 | 两套业务漂移或全局单例假共享 | 单元及设备 |
| C18／02、04 | 替换 owner／源后旧订阅归基线；销毁后无旧 Activity、binding、回调可达引用 | 模型或仓库持有旧视图，仅取消日志不算证明 | 字段审计、确定性订阅断言及设备堆分析，弱引用只作辅证 |
| C19／04 | 两个外部消费者按同候选构建运行列表、搜索、重试、生命周期；传统侧保留 Java 冒烟 | 解析旧版、只构建、Java 或旧页面失败 | 隔离 Maven／Gradle 缓存及设备 |
| C20／05 | 两外部消费者开启 release 压缩，安装运行，保留映射及摘要 | 未开 R8、仅组装、反射或服务发现失败 | 外部消费者及设备 |
| C21／05 | 比较候选与 1.3 编译／运行图、POM、模块元数据；传统侧无新增 Compose | 传递成本增长、只看声明版本 | 依赖报告及元数据 |
| C22／05 | 从归档运行 dawnApiCheck，Kotlin/Java 构建运行，保留 KSP 服务发现验证 | 未审接口增量、更新基线放行、处理器退化 | 接口门禁及外部消费者 |
| C23／全项 | 同候选在 API 26、37 跑生命周期、重建、列表、release 冒烟 | 替换系统或把未执行平台写通过 | 两类系统镜像 |

请求、订阅、回调计数和呈现内容必须有真实断言，截图不能替代。订阅数由测试代理统计，不为测试新增框架接口。进程死亡可以测试冷启动重载，不承诺持久恢复。

### 7.3 任务切分与门禁

| 步骤 | 产物 | 依赖及并行边界 |
|---|---|---|
| E1 | 本文业务、生命周期、依赖及验收契约 | 1.4 项目级唯一设计，变更回写此处 |
| E2-A | 共享模型、宿主仓库适配及业务测试 | 先定搜索语义和跨键版本校验，不改 1.3 核心 |
| E2-B | Compose 真页面与 ViewBinding 对照及配方 | 依赖模型契约，两类界面可独立实现；本轮没有启动实施 |
| E3-A | 非零业务、重组及生命周期原始报告 | 依赖页面，先回归核心再跑新增竞争 |
| E3-B | 外部候选消费者、R8、依赖及接口比较 | 绑定同一候选身份；边界变化则扩大矩阵 |
| E4 | 发布价值与完整验收评审 | 必测通过后决定；提交、推送、标签、流水线、发布仍单独授权 |

设计门禁至少检查本文存在、非空、五项需求及验收表完整、来源路径可读、本任务仅改指定文档。实施门禁须解析非零 JUnit 报告并确认零失败、错误、跳过，核对用例及设备身份、源码及产物摘要、候选解析、R8 映射、依赖报告；不能只在文档勾选通过。按项目实际路径复用门禁，不改全局机制或自动更新接口基线放行。

## 八、开放问题（负责人裁决，最多三项）

1. 是否确认“现有横幅列表＋本地标题搜索”代表本次真实渐进需求？推荐确认；若要求远端搜索，需确定真实数据源并调整契约，不把本地过滤宣传为服务器搜索。
2. 是否接受 A 方案，即完整页面、对照消费者及配方，零新增 Dawn 接口？推荐 A；实际接入暴露稳定重复负担后才评估 B 或 C。
3. 是否采用同模型及配置重建保留、真正关闭和进程重启重新加载的基线？推荐采用；持久内容或可靠导航须另定状态及确认需求。

## 九、来源及本轮核验边界

项目依据为 .claude/workflow/roadmap.zh-CN.md 第七、九节；1.3 设计、实现及验证文档；发布阶段 completion-report.md；前述控制器、页面、网络和构建文件。1.3 设计中前置签名的历史表述以当前实现为准。

2026-12-04 只读核验以下官方来源，未安装工具或执行 Gradle。网络搜索工具未返回可用内容，改由原站直接读取；这些是项目固定版本，不声称是所有生态最新版本：

| 官方来源 | 核实用途 | 地址 |
|---|---|---|
| Android 状态指南 | 生命周期收集及显式依赖 | https://developer.android.com/develop/ui/compose/state |
| Android 副作用指南 | LaunchedEffect 寿命及键、rememberUpdatedState | https://developer.android.com/develop/ui/compose/side-effects |
| Lifecycle POM | 固定版本与变体存在 | https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-compose/2.11.1/lifecycle-runtime-compose-2.11.1.pom |
| Android 变体 POM | 依赖范围 | https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-compose-android/2.11.1/lifecycle-runtime-compose-android-2.11.1.pom |
| 固定版本源码归档 | FlowExt.kt 的初值、STARTED、repeatOnLifecycle | https://dl.google.com/dl/android/maven2/androidx/lifecycle/lifecycle-runtime-compose-android/2.11.1/lifecycle-runtime-compose-android-2.11.1-sources.jar |
| Compose 平台 POM | 本文模块版本映射 | https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/2026.11.01/compose-bom-2026.11.01.pom |

三场景脚本已执行：技能检查显示一致，场景解析未命中本仓库；记忆检查回落到其他项目并列出一条 130 天旧记录，不改不相关记忆。已读工作流入口、E1 底板与单栈设计要求，在指定路径承载产物，不额外创建 README 或项目规则。

已核实工作区基线、源码契约、依赖声明、历史验证记录及官方固定版本资料。未核实负责人最终裁决、1.4 页面实现、候选编译与解析、各平台运行、引用释放、外部消费者、R8 及本版兼容；本轮不把历史测试或下载成功作为 1.4 通过。

本轮实际设计检查通过：本文存在且非空，V140-01～05 全部出现，C01～C23 验收编号完整，开放问题三项，文内相对链接及主要来源路径存在，无异常控制字符；工作区检查仅有本文新增，提交基线未变。检查只证明设计产物完整，不代替第七节业务测试。

本轮没有新增终端窗口、服务、模拟器或后台守护资源，网络资料在内存读取；本文是唯一交付文件，没有发布动作。
