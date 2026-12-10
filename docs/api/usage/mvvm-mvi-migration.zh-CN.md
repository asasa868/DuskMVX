# MVVM / MVI 迁移指南（1.7.0）

> **适用范围**：`com.github.asasa868:DuskMVX:1.5.0` 及以上版本；本文代码块全部同源绑定至可编译源码片段。

## 目标读者

正在维护既有 `BaseMvvm*`、`BaseMvi*` 页面，或希望在不推翻现有页面继承关系的前提下渐进迁入 `PageController` 的宿主开发者。

## 覆盖公开成员清单

- MVVM 体系：`BaseMvvmActivity`、`BaseMvvmFragment`、`BaseMvvmView`、`BaseMvvmViewModel`、`IBaseMvvmViewModel`、`BaseMvvmRepository`、`IViewModelResultCallBack`（`OnSuccess`/`OnFailure`）
- MVI 体系：`BaseMviActivity`、`BaseMviFragment`、`IBaseMviView`、`BaseMviViewModel`、`IBaseMviViewModel`、`BaseMviRepository`、`BaseMviIntent`、`IMviFlowResult`、`IMviViewStateFlowResult`
- 公共状态与异常：`BaseViewState`（`Default`/`Loading`/`Success`/`Error`/`Empty`/`Result` + `doOn*` 扩展）、`ViewStateException`

## 1. 既有 MVVM 与 MVI 基线写法

### 1.1 MVVM 回调模型
`BaseMvvmViewModel` 内部持有单一 `MutableLiveData<BaseViewState>`；调用 `launchCallBackFlow` 或 `launchCallBackRxjava` 时由框架驱动加载弹窗与错误提示。注意状态扩展函数不包含 `doOnDefault`，需通过 `state === BaseViewState.Default` 判定。

<!-- snippet:begin id=migration.mvvm.legacy source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/MvvmMviMigrationSnippets.kt -->
```kotlin
class LegacyMvvmRepo : BaseMvvmRepository() {
    fun loadFlow() = flowOf("mvvm-ok")
    fun loadRx(): Observable<String> = Observable.just("rxjava-ok")
}

class LegacyMvvmVm : BaseMvvmViewModel<LegacyMvvmRepo>() {
    override fun createModel() = LegacyMvvmRepo()

    fun fetchWithFlow(onDone: (String) -> Unit, onFail: (Throwable) -> Unit) {
        launchCallBackFlow(
            mModel.loadFlow(),
            IViewModelResultCallBack.OnSuccess { value -> onDone(value) },
            IViewModelResultCallBack.OnFailure { error -> onFail(error) }
        )
    }

    fun fetchWithRx(onDone: (String) -> Unit) {
        // 注意：launchCallBackRxjava 不自动保存 Disposable，宿主需评估长订阅生命周期
        launchCallBackRxjava(
            mModel.loadRx(),
            IViewModelResultCallBack.OnSuccess { value -> onDone(value) }
        )
    }
}

fun renderViewState(state: BaseViewState): String {
    if (state === BaseViewState.Default) return "默认态"
    var label = "未知"
    state.doOnLoading { label = "加载中" }
        .doOnEmpty { label = "空数据" }
        .doOnSuccess { label = "成功" }
        .doOnError { code, msg -> label = "失败($code:$msg)" }
        .doOnResult { label = "数据=${state.data}" }
    return label
}
```
<!-- snippet:end id=migration.mvvm.legacy -->

### 1.2 MVI 意图模型
`BaseMviViewModel` 接收子类意图并在 `flowResult` 中依次发出 `Loading -> Result(data) -> Success`。

<!-- snippet:begin id=migration.mvi.legacy source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/MvvmMviMigrationSnippets.kt -->
```kotlin
sealed class LegacyMviIntent : BaseMviIntent() {
    data object LoadBanner : LegacyMviIntent()
}

class LegacyMviRepo : BaseMviRepository() {
    fun fetchBanner() = flowOf("banner-1")
}

class LegacyMviVm : BaseMviViewModel<LegacyMviIntent, LegacyMviRepo>() {
    override fun createModel() = LegacyMviRepo()

    override fun handleIntent(intent: LegacyMviIntent) {
        when (intent) {
            is LegacyMviIntent.LoadBanner -> {
                flowResult(intent, mModel.fetchBanner(), IMviFlowResult { value ->
                    intent.mViewState.data = value
                    intent
                })
            }
        }
    }
}

suspend fun collectMviOutputs(vm: LegacyMviVm, onData: (Any?) -> Unit) {
    vm.outputIntent(IMviViewStateFlowResult { intent ->
        intent.mViewState.doOnResult {
            // BaseViewState.Result 是全局可变单例，必须在回调内立即拷贝载荷
            val snapshot = intent.mViewState.data
            onData(snapshot)
        }
    })
}
```
<!-- snippet:end id=migration.mvi.legacy -->

## 2. 渐进迁移配方：在既有 ViewModel 内组合 `PageController`

无需一次性改写 Activity/Fragment 继承体系：可在保留的 `BaseMvvmViewModel` 或独立 `ViewModel` 内组合 `PageController`（详见 [页面状态与任务策略](page-state-task-policy.zh-CN.md)），优先把搜索、分页刷新等易并发错乱的接口逐个迁出。

<!-- snippet:begin id=migration.coexist.page-controller source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/MvvmMviMigrationSnippets.kt -->
```kotlin
data class MigratedUiState(val items: List<String> = emptyList(), val error: String? = null)

/** 共存迁移：保留原有 BaseMvvmViewModel，同时在其内部组合 PageController 承接并发安全任务。 */
class MigratingBannerVm : BaseMvvmViewModel<LegacyMvvmRepo>() {
    override fun createModel() = LegacyMvvmRepo()

    val page = PageController<MigratedUiState, String>(MigratedUiState(), viewModelScope)

    fun refreshSafely() {
        page.launchTask(
            key = "banner_refresh",
            policy = TaskPolicy.IGNORE_WHILE_RUNNING,
            onFailure = TaskFailure { ctx, err -> ctx.updateState { it.copy(error = err.message) } },
            block = PageTask { ctx ->
                val list = withContext(Dispatchers.IO) { listOf("精选 A", "精选 B") }
                if (ctx.updateState { it.copy(items = list, error = null) }) {
                    ctx.emitEffect("刷新完成")
                }
            }
        )
    }
}
```
<!-- snippet:end id=migration.coexist.page-controller -->

## 3. 失败边界与历史语义陷阱（对照 G1–G6）

<!-- snippet:begin id=migration.failure-boundaries source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/MvvmMviMigrationSnippets.kt -->
```kotlin
/** 失败边界：ViewStateException 与可变单例覆盖演示。 */
fun verifyMigrationBoundaries(): Pair<String, Any?> {
    val err = BaseViewState.Error(BaseViewState.Error.VIEW_STATE, "视图状态异常")
    val wrapped = ViewStateException("包装状态异常", IllegalStateException("根因"))

    // Result 单例只有同一份 data 槽位；第二次写入会覆盖首次未拷贝的旧载荷
    BaseViewState.Result.data = "第一次结果"
    val copiedBeforeNext = BaseViewState.Result.data
    BaseViewState.Result.data = "第二次结果"

    return "${err.code}:${wrapped.message}:$copiedBeforeNext" to BaseViewState.Result.data
}
```
<!-- snippet:end id=migration.failure-boundaries -->

1. **MVVM 并发覆盖与 Rx 订阅未自动回收**：`BaseMvvmViewModel.launchCallBackFlow` 没有并发计数，多请求并行时任意一个完成或取消都会直接覆写整页 `viewState`；`launchCallBackRxjava` 内部未保留 `Disposable`，`ViewModel.onCleared()` 不会主动销毁 RxJava 订阅链，长周期轮询必须自行托管取消或迁往 `PageController`。
2. **MVI 可变单例载荷覆盖**：`BaseViewState.Result` 是全局 `object` 单例，`data` 为可变属性；跨协程或并发请求下，若未在 `doOnResult` 回调当场提取并复制业务数据，下一次写入会直接覆盖原值。
3. **MVI 全局互斥锁跨 VM 背压与无重放**：`AcknowledgedIntentFlow` 使用零容量通道 + 全局锁等待订阅者确认，慢 UI 消费可能背压其他页面 VM 输出；且无重放缓存，新订阅者重建后不会补发既有结果。
4. **共存期任务计数隔离**：同一 ViewModel 并存旧 `launchCallBackFlow` 与 `PageController` 时，`PageController.tasks` 仅统计 `launchTask` 派发的任务，旧入口请求不会计入快照。
5. **历史语义详表**：更多既有行为边界与对照测试用例记录，见 [旧页面状态与任务语义规范](../../state-task-semantics.zh-CN.md)。
