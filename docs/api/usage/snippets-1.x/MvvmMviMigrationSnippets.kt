/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:41
 * @version 1.7.0
 * @description: MVVM 与 MVI 迁移示例
 *
 * 演示从 MVVM 迁移到 MVI 的页面基类与仓库用法。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import androidx.lifecycle.viewModelScope
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.base.state.ViewStateException
import com.lzq.dawn.base.state.doOnEmpty
import com.lzq.dawn.base.state.doOnError
import com.lzq.dawn.base.state.doOnLoading
import com.lzq.dawn.base.state.doOnResult
import com.lzq.dawn.base.state.doOnSuccess
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.i.IMviFlowResult
import com.lzq.dawn.mvi.view.i.IMviViewStateFlowResult
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.page.PageController
import com.lzq.dawn.page.PageTask
import com.lzq.dawn.page.TaskFailure
import com.lzq.dawn.page.TaskPolicy
import io.reactivex.rxjava3.core.Observable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:55
 * @version 1.7.0
 * @description: MVVM/MVI 既有模型与 PageController 渐进迁移的可编译代码片段
 */

// region snippet:migration.mvvm.legacy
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
// endregion snippet:migration.mvvm.legacy

// region snippet:migration.mvi.legacy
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
// endregion snippet:migration.mvi.legacy

// region snippet:migration.coexist.page-controller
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
// endregion snippet:migration.coexist.page-controller

// region snippet:migration.failure-boundaries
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
// endregion snippet:migration.failure-boundaries
