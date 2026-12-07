# Compose 渐进接入：横幅列表与本地搜索

1.4.0 已交付本配方、Compose 页面、ViewBinding 对照与独立消费者；Dawn 框架源码及公开接口相对 1.3.0 零改动。公开 1.4.0 验证完成前，本配方消费者默认使用已发布的 `com.github.asasa868:DuskMVX:1.3.0` 页面状态、效果及任务接口。没有新增 Dawn 接口或制品；业务位于示例模块。公共接口约束仍见[页面状态与任务实现](state-task-1.3-implementation.zh-CN.md)，本次唯一业务契约见[设计](compose-1.4-design.zh-CN.md)。

## 运行与页面入口

主示例中点击「Compose」进入横幅列表；长按同一按钮进入传统视图对照页。两页都使用现有横幅服务，支持标题包含匹配、忽略大小写、清空、刷新与失败重试。搜索是本地过滤，不请求服务器。旧请求、缓存页、登录页和旧模型均保留。

`main-compose/content/ContentListViewModel.kt` 定义不可变条目、状态、仓库接口与同一模型；`app/content/BannerContentRepository.kt` 复用现有服务并复制网络实体。宿主应用实现 `ContentDemoDependencies`，工厂只捕获应用资源；不得传入活动、视图、绑定或导航回调。两种页面分别获取自己的模型，分享业务实现和仓库类型，并非跨活动单例。

独立消费者在 `examples/compose-migration`，是独立 Gradle 根工程。`business` 引用公开坐标，两种应用只复用示例源码；传统应用没有 Compose 依赖。消费者使用受控仓库隔离公网，不能用它证明生产服务器可达。

```bash
WBUILD_ROOT=C:/dev/DuskMVX-compose-1.4 bash gradlew :examples:modules:app:assembleDebug
WBUILD_ROOT=C:/dev/DuskMVX-compose-1.4-consumers bash gradlew -p examples/compose-migration :compose:assembleDebug :viewbinding:assembleDebug :business:verifyDawnIdentity
```

消费者 `release` 启用压缩，使用调试签名便于隔离模拟器安装，只作为验收应用，不是框架发布配置。可通过 `-PdawnCoordinate=...` 和隔离的 `-PcandidateRepository=...` 核验候选，默认固定公开 1.3.0；`-PdawnSha256=...` 对真实解析归档做可失败校验。

## 页面、任务与竞争

首次请求放在模型初始化中，仅执行一次。不要在组合体、重组、状态收集、预览或恢复输入时请求。同一个模型内状态与任务源保持稳定：

```kotlin
val modelOwner = this
val model = ViewModelProvider(modelOwner, dependencies.contentViewModelFactory())
    .get(ContentListViewModel::class.java)
```

`content:refresh` 始终采用 `IGNORE_WHILE_RUNNING`，覆盖首次请求、刷新、加载错误重试；运行中再点不会清错、再请求或取消原任务。`content:search` 始终采用 `LATEST`，覆盖编辑、清空、刷新后的重筛及筛选重试。筛选错误只重试本地筛选。

控制器的最新保护只比较同键任务身份。因此刷新仅提交原始数据并递增 `sourceRevision`，随后在归约器外读取当前查询重筛。筛选捕获查询与数据版本，成功和失败均比较当前查询及版本后提交。`query` 是输入值，`visibleQuery`、`visibleRevision` 标识当前列表真正对应的值；后台筛选期间保留旧列表并提示正在筛选。刷新失败保留旧数据与成功时间。

列表复制为不可修改集合；归约器不启动任务、不访问仓库。普通异常更新所属错误，取消继续传播，不映射为业务失败。模型作用域拥有控制器；仓库借用的网络客户端和数据库不随页面结束关闭。

## 生命周期状态配方

Compose 页面采用官方 `collectAsStateWithLifecycle`，状态和任务均以页面收集所有者的 `STARTED` 为阈值：

```kotlin
val collectionOwner = LocalLifecycleOwner.current
val state by model.state.collectAsStateWithLifecycle(
    lifecycleOwner = collectionOwner,
    minActiveState = Lifecycle.State.STARTED,
)
val tasks by model.tasks.collectAsStateWithLifecycle(
    lifecycleOwner = collectionOwner,
    minActiveState = Lifecycle.State.STARTED,
)
```

首次组合可读当前初值，但未达到阈值不活跃收集。低于阈值取消收集；模型任务继续。恢复后重新订阅最新状态，在稳定绘制后核验，不承诺观察全部中间值或每个过渡帧。移出组合释放订阅，不主动关闭可能仍由返回栈持有的模型。

传统页面使用 `lifecycleScope.launch { repeatOnLifecycle(STARTED) { ... } }`，分别启动状态、任务、效果的子收集协程。恢复编辑框时先比较已有文本，监听器也比较模型查询，防止恢复输入变成新搜索。

### Fragment 必须区分两种所有者

模型所有者决定模型跨视图重建的保留范围；收集所有者只决定当前视图何时订阅。二者不能混为同一变量：

```kotlin
val modelOwner: ViewModelStoreOwner = this
val collectionOwner: LifecycleOwner = viewLifecycleOwner
val model = ViewModelProvider(modelOwner, dependencies.contentViewModelFactory())
    .get(ContentListViewModel::class.java)
composeView.setViewCompositionStrategy(
    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
)
composeView.setContent {
    ContentListRoute(
        model.state, model.tasks, model.effects, model::onQueryChanged,
        { model.refresh() }, { model.retry() }, onMessage, onOpenItem,
        collectionOwner = collectionOwner,
    )
}
```

这里 `this` 是 Fragment，也可按宿主契约显式选择活动或返回栈的模型所有者。`viewLifecycleOwner` 的类型是生命周期所有者，不能直接交给 `ViewModelProvider` 充当模型所有者。传统绑定在 `onDestroyView` 清空；不要把回调、绑定或旧视图存入模型。

活动仍处于启动状态不代表隐藏标签已经停止。隐藏页面应移出组合，或传入宿主为该页面提供的独立生命周期；本示例不引入导航框架。

## 一次性效果与导航

每个逻辑页面只安装一个效果处理器，源和所有者作为键，变化的回调用 `rememberUpdatedState`：

```kotlin
val currentOnMessage by rememberUpdatedState(onMessage)
val source = model.effects
LaunchedEffect(source, collectionOwner) {
    collectionOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        source.collect { effect ->
            when (effect) {
                is ContentListEffect.Message -> currentOnMessage(effect.text)
            }
        }
    }
}
```

`onMessage` 是主线程快速、非挂起回调。普通重组不重新订阅、不重复提示；回调替换后只调用新回调。不要把效果转成状态，也不要保留最后效果在组合体执行。

效果继承 1.3 的零重放、零缓冲契约：没有活跃订阅者时丢弃，停止期间完成的刷新在返回时只更新内容，不补提示。效果向投递开始时的活跃订阅快照广播，两个页面会各收到一次；慢订阅者形成背压，快订阅者可独立交接。发送返回不代表提示已经展示，取消临界竞争不承诺恰好一次。

数据提交和重筛启动发生在提示发送前，提示背压不能阻止列表更新；背压期间刷新任务仍可能占键。若改为挂起展示消息，需自行验证其背压和退出语义，不得添加无界队列、永久后台收集或 `collectLatest` 改写契约。必须返回后补办的动作应建模为业务状态及确认流程。

点击条目直接从事件回调调用宿主 `onOpenItem(id, url)`。宿主验证目标并决定导航；模型不持有导航控制器、活动或回调。组合体不根据选中项自动跳转。

## 恢复基线与依赖边界

配置重建时同一所有者的模型保留查询、内容、错误、成功时间和进行中任务。已完成请求不重发，进行中任务继续，旧提示不重播。不要在组合释放时关闭模型。

真正结束页面并清理模型所有者后，作用域取消、任务键清空。再次进入创建新模型，查询回空值并重新加载。进程终止后重新启动也回默认业务状态并重新加载。输入不是保存状态中的持久业务数据；本配方不承诺进程级查询、缓存或任务恢复。关闭重进和进程终止重启均有强制验收，不能用配置重建替代。

Lifecycle 固定为 2.11.1，Compose 平台固定为 2026.11.01。生命周期的 Compose 适配只在主动接入的示例和消费者声明；没有增加 Dawn 依赖、公开签名或接口基线。使用 `ViewModelProvider`，无需额外引入模型的 Compose 适配。

验收原始证据保存在 `.claude/workflow/evidence/compose-1.4-impl/`，最终以其中的非零测试报告、设备身份、归档摘要和门禁结果为准；文中配方不代替未运行的验收。
