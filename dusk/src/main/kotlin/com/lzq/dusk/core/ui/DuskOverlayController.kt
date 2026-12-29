/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:20
 * @version 2.0.0
 * @description: 无界面引用的全局反馈事件源
 *
 * 提示条、对话框与加载态全部以纯数据事件投递，内核不持有任何 `Activity`、`View`
 * 或 Compose 对象，界面层通过订阅流自行渲染，从根本上杜绝跨窗体泄漏与崩溃。
 */
package com.lzq.dusk.core.ui

import androidx.annotation.AnyThread
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** 提示条停留时长。 */
enum class DuskSnackbarDuration { SHORT, LONG, INDEFINITE }

/** 一次提示条请求，只承载展示所需文案。 */
data class DuskSnackbarRequest(
    val message: String,
    val actionLabel: String? = null,
    val duration: DuskSnackbarDuration = DuskSnackbarDuration.SHORT,
)

/** 一次对话框请求，只承载展示所需文案与可取消性。 */
data class DuskDialogRequest(
    val title: String? = null,
    val message: String,
    val confirmLabel: String? = null,
    val dismissLabel: String? = null,
    val cancellable: Boolean = true,
)

/** 全局加载态快照，界面层据此显示或隐藏加载遮罩。 */
data class DuskLoadingState(
    val isLoading: Boolean = false,
    val message: String? = null,
)

/**
 * 全局 UI 反馈事件源。
 *
 * 事件流采用零重放 + 有界缓冲：没有订阅者时事件按溢出策略丢弃，
 * 不会在内存中堆积历史事件，也不会把上一次界面的提示重放给新界面。
 */
@AnyThread
class DuskOverlayController {
    private val snackbarFlow = MutableSharedFlow<DuskSnackbarRequest>(
        replay = 0,
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val dialogFlow = MutableSharedFlow<DuskDialogRequest>(
        replay = 0,
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val loadingFlow = MutableStateFlow(DuskLoadingState())

    /** 提示条事件流，零重放。 */
    val snackbarEvents: SharedFlow<DuskSnackbarRequest> = snackbarFlow.asSharedFlow()

    /** 对话框事件流，零重放。 */
    val dialogEvents: SharedFlow<DuskDialogRequest> = dialogFlow.asSharedFlow()

    /** 当前加载态。 */
    val loadingState: StateFlow<DuskLoadingState> = loadingFlow.asStateFlow()

    /** 提示条订阅数，仅供框架内部与测试断言退订行为，不进入公开 API。 */
    @kotlinx.coroutines.ExperimentalCoroutinesApi
    internal val snackbarSubscriberCount: StateFlow<Int>
        get() = snackbarFlow.subscriptionCount

    /** 对话框订阅数，仅供框架内部与测试断言退订行为，不进入公开 API。 */
    @kotlinx.coroutines.ExperimentalCoroutinesApi
    internal val dialogSubscriberCount: StateFlow<Int>
        get() = dialogFlow.subscriptionCount

    /** 投递一条提示条事件。 */
    fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        duration: DuskSnackbarDuration = DuskSnackbarDuration.SHORT,
    ) {
        snackbarFlow.tryEmit(DuskSnackbarRequest(message, actionLabel, duration))
    }

    /** 投递一条对话框事件。 */
    fun showDialog(
        message: String,
        title: String? = null,
        confirmLabel: String? = null,
        dismissLabel: String? = null,
        cancellable: Boolean = true,
    ) {
        dialogFlow.tryEmit(DuskDialogRequest(title, message, confirmLabel, dismissLabel, cancellable))
    }

    /** 显示全局加载遮罩。 */
    fun showLoading(message: String? = null) {
        loadingFlow.value = DuskLoadingState(isLoading = true, message = message)
    }

    /** 隐藏全局加载遮罩。 */
    fun dismissLoading() {
        loadingFlow.value = DuskLoadingState()
    }

    /** 清空全部事件与加载态，供容器重置时保证测试隔离。 */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    internal fun reset() {
        loadingFlow.value = DuskLoadingState()
        snackbarFlow.resetReplayCache()
        dialogFlow.resetReplayCache()
    }

    private companion object {
        /** 事件缓冲上限，超出后丢弃最旧事件，避免无订阅者时无限堆积。 */
        const val EVENT_BUFFER = 16
    }
}
