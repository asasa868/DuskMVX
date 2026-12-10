package com.example.duskmvx.wanandroid.usage

import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.page.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** 每次演示借用当前协程作用域，结束即关闭控制器。 */
suspend fun policyDemo(policy: TaskPolicy): String = coroutineScope {
    val controller = PageController<Int, String>(0, this)
    try {
        val accepted = mutableListOf<Boolean>()
        repeat(2) { index ->
            val handle = controller.launchTask("demo", policy, TaskFailure { _, error -> throw error }, PageTask { task ->
                delay(100)
                task.updateState { if (policy == TaskPolicy.LATEST) index + 1 else it + 1 }
            })
            accepted += handle.accepted
        }
        while (controller.tasks.value.activeByKey.isNotEmpty()) delay(10)
        "接受=$accepted，结果=${controller.state.value}"
    } finally { controller.close() }
}

suspend fun effectDemo(): String = coroutineScope {
    val controller = PageController<Int, String>(0, this)
    try {
        val first = async(start = CoroutineStart.UNDISPATCHED) { controller.effects.first() }
        controller.launchTask("effect", TaskPolicy.PARALLEL, TaskFailure { _, error -> throw error }, PageTask { it.emitEffect("已完成") }).job.join()
        val received = first.await()
        val replayed = withTimeoutOrNull(150) { controller.effects.first() }
        "当前收到=$received，晚到重放=$replayed"
    } finally { controller.close() }
}

suspend fun stateDemo(): String = coroutineScope {
    val controller = PageController<Int, String>(0, this)
    try {
        val source: PageStateSource<Int> = controller
        controller.updateState { it + 1 }
        "共享状态=${source.state.value}；首页切换渲染器后仍持有同一模型"
    } finally { controller.close() }
}

/** 演示页码模式的首载去重、追加失败不跳页重试与最新刷新覆盖竞态。 */
suspend fun pageListIndexedDemo(): String = withContext(Dispatchers.Main.immediate) {
    var appendAttempt = 0
    var refreshTag = "A"
    val requestedPages = mutableListOf<Int>()
    val controller = PageListController.indexed<String>(this, startPage = 0, itemKey = { it }) { page ->
        requestedPages += page
        when (page) {
            0 -> {
                val tag = refreshTag
                delay(if (tag == "A") 80 else 10)
                if (tag == "A" && requestedPages.count { it == 0 } == 1) {
                    PageResult(items = listOf("条目1", "条目1", "条目2"), nextKey = 1)
                } else {
                    PageResult(items = listOf("$tag-新结果"), nextKey = null)
                }
            }
            1 -> {
                appendAttempt++
                if (appendAttempt == 1) error("第二页模拟失败")
                PageResult(items = listOf("条目2", "条目3"), nextKey = null)
            }
            else -> error("意外页码：$page")
        }
    }
    try {
        controller.refresh().job.join()
        val afterFirst = controller.state.value.items.toList()
        controller.loadMore().job.join()
        check(controller.state.value.appendStatus is PageLoadStatus.Error) { "追加失败应停留在错误态" }
        controller.retry().job.join()
        val afterRetry = controller.state.value.items.toList()
        // 触发慢刷新与快刷新，验证最新结果获胜。
        refreshTag = "A"
        controller.refresh(RefreshPolicy.LATEST)
        refreshTag = "B"
        val latest = controller.refresh(RefreshPolicy.LATEST)
        latest.job.join()
        val finalState = controller.state.value
        check(finalState.items == listOf("B-新结果") && finalState.endReached) { "最新刷新覆盖失败" }
        "首载去重=$afterFirst，重试合并=$afterRetry，页码序列=$requestedPages，最新覆盖=${finalState.items}"
    } finally {
        controller.close()
    }
}

/** 演示游标模式的空游标首载、游标追加与空下页游标自动到达末页。 */
suspend fun pageListCursorDemo(): String = withContext(Dispatchers.Main.immediate) {
    val visitedCursors = mutableListOf<String?>()
    val controller = PageListController.cursor<String, String>(this) { cursor ->
        visitedCursors += cursor
        when (cursor) {
            null -> PageResult(items = listOf("游标1-甲", "游标1-乙"), nextKey = "c-2")
            "c-2" -> PageResult(items = listOf("游标2-丙"), nextKey = null)
            else -> error("未知游标：$cursor")
        }
    }
    try {
        controller.refresh().job.join()
        val mid = controller.state.value
        check(mid.nextKey == "c-2" && !mid.endReached && mid.canLoadMore) { "游标首载状态不符" }
        controller.loadMore().job.join()
        val end = controller.state.value
        check(end.endReached && !end.canLoadMore && !controller.loadMore().accepted) { "游标末页判定不符" }
        "游标轨迹=$visitedCursors，列表=${end.items}，末页=${end.endReached}"
    } finally {
        controller.close()
    }
}

private class DemoMvvm : BaseMvvmViewModel<BaseMvvmRepository>() { override fun createModel() = object : BaseMvvmRepository() {} }
private class DemoIntent : BaseMviIntent()
private class DemoMvi : BaseMviViewModel<DemoIntent, BaseMviRepository>() {
    override fun createModel() = object : BaseMviRepository() {}
    override fun handleIntent(intent: DemoIntent) { flowResult(intent, flowOf(7)) { intent.apply { mViewState.data = it } } }
}

/** 使用模型仓库管理公开基类寿命，演示完成后释放所有模型。 */
suspend fun mvvmDemo(): String {
    val model = DemoMvvm()
    val store = ViewModelStore().apply { put("demo", model) }
    return try {
        val result = CompletableDeferred<Int>()
        model.launchCallBackFlow(flowOf(7), IViewModelResultCallBack.OnSuccess { result.complete(it) })
        "回调值=" + result.await()
    } finally { store.clear() }
}
suspend fun mviDemo(): String = coroutineScope {
    val model = DemoMvi()
    val store = ViewModelStore().apply { put("demo", model) }
    try {
        val states = mutableListOf<String>()
        val success = CompletableDeferred<Unit>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { model.viewStateFlow.collect {
            states += it.mViewState.javaClass.simpleName
            if (it.mViewState == BaseViewState.Success) success.complete(Unit)
        } }
        model.inputIntent(DemoIntent())
        success.await(); collector.cancelAndJoin()
        states.joinToString(" → ")
    } finally { store.clear() }
}
