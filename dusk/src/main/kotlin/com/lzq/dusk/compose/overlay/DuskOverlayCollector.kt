/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:32
 * @version 2.0.0
 * @description: 全局反馈事件订阅器
 *
 * 把提示条、对话框与加载态三条流的订阅收敛到一个可取消的 `Job`，
 * 取消后所有订阅立即解除；界面层与单元测试共用同一份订阅逻辑。
 */
package com.lzq.dusk.compose.overlay

import androidx.annotation.AnyThread
import com.lzq.dusk.core.ui.DuskDialogRequest
import com.lzq.dusk.core.ui.DuskLoadingState
import com.lzq.dusk.core.ui.DuskOverlayController
import com.lzq.dusk.core.ui.DuskSnackbarRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 全局反馈订阅器。
 *
 * @param controller 全局反馈事件源。
 */
class DuskOverlayCollector(private val controller: DuskOverlayController) {
    /**
     * 在给定作用域内订阅三类事件。
     *
     * @return 订阅任务；取消该任务即解除全部订阅，不留残余协程。
     */
    @AnyThread
    fun launch(
        scope: CoroutineScope,
        onSnackbar: (DuskSnackbarRequest) -> Unit = {},
        onDialog: (DuskDialogRequest) -> Unit = {},
        onLoading: (DuskLoadingState) -> Unit = {},
    ): Job = scope.launch {
        coroutineScope {
            launch { controller.snackbarEvents.collect(onSnackbar) }
            launch { controller.dialogEvents.collect(onDialog) }
            launch { controller.loadingState.collect(onLoading) }
        }
    }
}
