/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:50
 * @version 2.0.0
 * @description: 单层页面 ViewModel
 *
 * 严格直接继承 `androidx.lifecycle.ViewModel`，不叠加任何框架基类层级；
 * 全部状态、一次性效果与进程死亡恢复能力都委托给组合式的 `PageController`。
 */
package com.lzq.dusk.core.state

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.KSerializer
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.util.DuskDispatchers

/**
 * 页面 ViewModel。
 *
 * @param initialState 初始状态。
 * @param savedStateHandle 进程死亡恢复句柄。
 * @param stateSerializer 状态序列化器。
 * @param dispatchers 控制器调度器，默认取当前容器配置。
 */
open class DuskViewModel<S : Any, E : Any>(
    initialState: S,
    savedStateHandle: SavedStateHandle? = null,
    stateSerializer: KSerializer<S>? = null,
    dispatchers: DuskDispatchers = DuskContainer.current().dispatchers,
) : ViewModel() {
    /** 组合式页面控制器，宿主可直接使用其全部能力。 */
    val controller: PageController<S, E> = PageController(initialState, dispatchers, savedStateHandle, stateSerializer)

    /** 当前界面状态。 */
    val uiState: StateFlow<S> get() = controller.uiState

    /** 一次性效果流。 */
    val effects: Flow<E> get() = controller.effects

    /** 以归约函数更新状态。 */
    fun updateState(reducer: (S) -> S) = controller.updateState(reducer)

    /** 直接替换状态。 */
    fun setState(state: S) = controller.setState(state)

    /** 投递一次性效果。 */
    suspend fun emitEffect(effect: E) = controller.emitEffect(effect)

    /** 在 ViewModel 作用域内启动任务。 */
    fun launchTask(block: suspend CoroutineScope.() -> Unit): Job = controller.launchTask(block)

    /** 在 ViewModel 作用域内启动任务并集中处理非取消异常。 */
    fun launchTask(onError: (Throwable) -> Unit, block: suspend CoroutineScope.() -> Unit): Job =
        controller.launchTask(onError, block)

    /** 保存状态快照，返回是否写入成功。 */
    fun saveState(): Boolean = controller.saveState()

    override fun onCleared() {
        controller.close()
    }
}
