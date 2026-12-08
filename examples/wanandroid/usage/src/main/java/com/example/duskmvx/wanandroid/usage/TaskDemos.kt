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
