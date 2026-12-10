# 页面状态与任务策略（1.7.0）

> **适用范围**：`com.github.asasa868:DuskMVX:1.5.0` 及以上版本 `com.lzq.dawn.page`；本文代码块全部同源绑定至可编译源码片段。

## 目标读者

需要在一个纯 Kotlin / 协程模型内管理不可变页面状态、零重放一次性效果，并对搜索（最新获胜）、刷新（防重入）和并行子请求进行并发控制的开发者。

## 覆盖公开成员清单

- 控制器与只读源：`PageController`（`state`、`effects`、`tasks`、`updateState`、`launchTask`、`close`）、`PageStateSource`、`PageEffectSource`
- 策略与快照：`TaskPolicy`（`LATEST`、`IGNORE_WHILE_RUNNING`、`PARALLEL`）、`TaskSnapshot`（`activeByKey`）
- 任务契约：`StateReducer`、`PageTask`、`TaskFailure`、`TaskContext`（`job`、`updateState`、`emitEffect`）、`TaskHandle`（`accepted`、`job`、`cancel`）

> 如需在传统架构与新控制器之间逐步过渡，参见 [MVVM / MVI 迁移指南](mvvm-mvi-migration.zh-CN.md)；Compose 页面收集与 Fragment 生命周期所有者拆分参见 [Compose 渐进接入配方](../../compose-progressive-integration.zh-CN.md)。

## 1. 标准接法：只读状态源、效果源与按键策略

建议只把 `PageStateSource`、`PageEffectSource` 与 `tasks` 暴露给 UI 层，`PageController` 本身保留在 ViewModel 或页面持有者内部，由宿主 `viewModelScope` 自动取消并回收。

<!-- snippet:begin id=page.controller.basic source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/PageStateTaskSnippets.kt -->
```kotlin
/** 主线程构造控制器并暴露只读状态/效果/任务快照流。 */
class SearchPageModel(parentScope: CoroutineScope) {
    private val controller = PageController<SearchPageState, SearchPageEffect>(SearchPageState(), parentScope)

    val stateSource: PageStateSource<SearchPageState> = controller
    val effectSource: PageEffectSource<SearchPageEffect> = controller
    val state: StateFlow<SearchPageState> = stateSource.state
    val effects: SharedFlow<SearchPageEffect> = effectSource.effects
    val tasks: StateFlow<TaskSnapshot> = controller.tasks

    fun onQueryChanged(query: String): TaskHandle {
        controller.updateState(StateReducer { prev -> prev.copy(query = query) })
        return controller.launchTask(
            key = "search",
            policy = TaskPolicy.LATEST,
            onFailure = TaskFailure { context: TaskContext<SearchPageState, SearchPageEffect>, error: Exception ->
                context.updateState { prev -> prev.copy(error = error.message ?: "检索失败") }
            },
            block = PageTask { context: TaskContext<SearchPageState, SearchPageEffect> ->
                val list = withContext(Dispatchers.IO) {
                    delay(50)
                    listOf("$query-条目1", "$query-条目2")
                }
                if (context.updateState { prev -> prev.copy(results = list, error = null) }) {
                    context.emitEffect(SearchPageEffect.Message("找到 ${list.size} 条"))
                }
            }
        )
    }

    fun refreshOnce(): TaskHandle = controller.launchTask(
        key = "refresh",
        policy = TaskPolicy.IGNORE_WHILE_RUNNING,
        onFailure = TaskFailure { ctx, err -> ctx.updateState { it.copy(error = err.message) } },
        block = PageTask { ctx ->
            delay(50)
            ctx.updateState { it.copy(error = null) }
        }
    )

    fun dispose() {
        controller.close()
    }
}
```
<!-- snippet:end id=page.controller.basic -->

## 2. 失败边界与并发语义陷阱

<!-- snippet:begin id=page.controller.failure-boundaries source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/PageStateTaskSnippets.kt -->
```kotlin
/** 失败边界：空白键、同键混用策略、运行期重复触发拒收与关闭后拒收。 */
fun verifyPageControllerBoundaries(parentScope: CoroutineScope): String {
    val controller = PageController<Int, String>(0, parentScope)
    return try {
        val blankKeyRejected = try {
            controller.launchTask("   ", TaskPolicy.PARALLEL, TaskFailure { _, _ -> }, PageTask { })
            false
        } catch (_: IllegalArgumentException) {
            true
        }

        val firstHandle = controller.launchTask(
            key = "sync",
            policy = TaskPolicy.IGNORE_WHILE_RUNNING,
            onFailure = TaskFailure { _, _ -> },
            block = PageTask { delay(200) }
        )
        val ignoredHandle = controller.launchTask(
            key = "sync",
            policy = TaskPolicy.IGNORE_WHILE_RUNNING,
            onFailure = TaskFailure { _, _ -> },
            block = PageTask { }
        )
        check(firstHandle.accepted && !ignoredHandle.accepted) { "IGNORE_WHILE_RUNNING 必须拒绝重复触发且不借用原句柄" }

        val mixedPolicyRejected = try {
            controller.launchTask("sync", TaskPolicy.LATEST, TaskFailure { _, _ -> }, PageTask { })
            false
        } catch (_: IllegalArgumentException) {
            true
        }

        // 取消句柄可在任意线程调用，不触发 TaskFailure
        firstHandle.cancel()
        check(firstHandle.job.isCancelled || firstHandle.job.isCompleted)

        controller.close()
        val closedRejected = try {
            controller.updateState { it + 1 }
            false
        } catch (_: IllegalStateException) {
            true
        }
        "校验通过：blank=$blankKeyRejected, mixed=$mixedPolicyRejected, closed=$closedRejected, active=${controller.tasks.value.activeByKey.size}"
    } catch (cancelled: CancellationException) {
        throw cancelled
    } finally {
        controller.close()
    }
}
```
<!-- snippet:end id=page.controller.failure-boundaries -->

1. **主线程强约束**：构造 `PageController`、调用 `updateState`、`launchTask`、`close()` 以及任务内部 `TaskContext.updateState` 均要求主线程（`IllegalStateException`）；**唯一支持任意线程安全调用的入口是 `TaskHandle.cancel()`**。
2. **宿主作用域与参数校验**：`parentScope` 不包含 `Job` 抛 `IllegalArgumentException`；任务键 `key` 为空或纯空白抛 `IllegalArgumentException`；同键尚有活动任务时切换为另一种 `TaskPolicy` 会抛 `IllegalArgumentException`。
3. **防嵌套归约与关闭后拒收**：在 `StateReducer.reduce` 内再次调用 `updateState` 会立即抛 `IllegalStateException`；控制器已关闭后调用 `updateState`/`launchTask` 会抛 `IllegalStateException`。
4. **过期任务隔离与取消传播**：`LATEST` 模式下被替换的旧任务失去提交权限——`TaskContext.updateState` 返回 `false`（不执行归约）、`emitEffect` 静默放弃、异常也不进 `TaskFailure`；所有任务抛出 `CancellationException` 均**不触发 `TaskFailure`**，直接向上传播。
5. **一次性效果零重放与背压**：`effects` 为零缓冲零重放交接流——没有活跃收集者时效果直接丢弃，晚到的收集者不会收到历史效果；存在多路订阅时，发送会等待全部活跃收集者接收完成，慢收集者将背压发送任务。
6. **防重被忽略的句柄边界**：`IGNORE_WHILE_RUNNING` 拒收重复触发时返回的 `TaskHandle.accepted` 为 `false`，且 `job` 为独立的已完成 `Job`，不会借用正在运行中任务的句柄，调用 `ignoredHandle.cancel()` 也不会误取消原任务。
