/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:41
 * @version 1.7.0
 * @description: 页面状态与任务示例
 *
 * 演示页面状态、任务句柄与状态归约器的用法。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import com.lzq.dawn.page.PageController
import com.lzq.dawn.page.PageEffectSource
import com.lzq.dawn.page.PageStateSource
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.StateReducer
import com.lzq.dawn.page.TaskContext
import com.lzq.dawn.page.TaskFailure
import com.lzq.dawn.page.TaskHandle
import com.lzq.dawn.page.TaskPolicy
import com.lzq.dawn.page.TaskSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:55
 * @version 1.7.0
 * @description: PageController 状态源、一次性效果与三类任务策略的可编译代码片段
 */

data class SearchPageState(
    val query: String = "",
    val results: List<String> = emptyList(),
    val error: String? = null,
)

sealed interface SearchPageEffect {
    data class Message(val text: String) : SearchPageEffect
}

// region snippet:page.controller.basic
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
// endregion snippet:page.controller.basic

// region snippet:page.controller.failure-boundaries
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
// endregion snippet:page.controller.failure-boundaries
