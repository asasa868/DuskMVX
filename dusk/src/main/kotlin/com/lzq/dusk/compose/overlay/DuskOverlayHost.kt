/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:42
 * @version 2.0.0
 * @description: 无泄漏全局反馈宿主
 *
 * 自动订阅 `Dusk.snackbar` / `Dusk.dialog` / `Dusk.loading` 并渲染；
 * 所有订阅都绑定在组合生命周期内，离开组合即退订，宿主可整体替换皮肤。
 */
package com.lzq.dusk.compose.overlay

import androidx.annotation.UiThread
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lzq.dusk.R
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.ui.DuskDialogRequest
import com.lzq.dusk.core.ui.DuskLoadingState
import com.lzq.dusk.core.ui.DuskOverlayController
import com.lzq.dusk.core.ui.DuskSnackbarDuration
import kotlinx.coroutines.launch

/** 宿主可整体替换的反馈皮肤。 */
class DuskOverlaySkin(
    /** 提示条渲染槽。 */
    val snackbarHost: @Composable (SnackbarHostState) -> Unit = { SnackbarHost(it) },
    /** 对话框渲染槽，第二个参数为关闭动作。 */
    val dialog: @Composable (DuskDialogRequest, () -> Unit) -> Unit = { request, onDismiss ->
        AlertDialog(
            onDismissRequest = { if (request.cancellable) onDismiss() },
            title = if (request.title != null) {
                { Text(request.title) }
            } else {
                null
            },
            text = { Text(request.message) },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(request.confirmLabel ?: stringResource(R.string.dusk_text_action_confirm)) }
            },
            dismissButton = if (request.dismissLabel != null) {
                { TextButton(onClick = onDismiss) { Text(request.dismissLabel) } }
            } else {
                null
            },
        )
    },
    /**
     * 加载遮罩渲染槽。
     *
     * 默认实现拦截全部触摸并带无障碍描述；宿主整体替换该槽时需自行保证遮罩阻断交互。
     */
    val loading: @Composable (DuskLoadingState) -> Unit = { state ->
        if (state.isLoading) {
            val loadingDescription = state.message ?: stringResource(R.string.dusk_text_overlay_loading)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f))
                    // 默认遮罩承担阻断交互语义：消费全部指针事件，避免点击与滚动穿透到底层页面。
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                    .semantics { contentDescription = loadingDescription },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    state.message?.let {
                        Box(Modifier.height(8.dp))
                        Text(it, color = Color.White)
                    }
                }
            }
        }
    },
)

/**
 * 全局反馈宿主。
 *
 * @param controller 全局反馈事件源，默认读取当前容器。
 * @param skin 宿主自定义皮肤。
 * @param content 页面内容。
 */
@UiThread
@Composable
fun DuskOverlayHost(
    controller: DuskOverlayController = DuskContainer.current().overlayController,
    skin: DuskOverlaySkin = DuskOverlaySkin(),
    content: @Composable () -> Unit,
) {
    val snackbarHostState = remember(controller) { SnackbarHostState() }
    var dialog by remember(controller) { mutableStateOf<DuskDialogRequest?>(null) }
    val loading by controller.loadingState.collectAsStateWithLifecycle()

    LaunchedEffect(controller, snackbarHostState) {
        val scope = this
        DuskOverlayCollector(controller).launch(
            scope = scope,
            onSnackbar = { request ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = request.message,
                        actionLabel = request.actionLabel,
                        duration = request.duration.toMaterialDuration(),
                    )
                }
            },
            onDialog = { request -> dialog = request },
        )
    }

    Box(Modifier.fillMaxSize()) {
        content()
        Box(Modifier.align(Alignment.BottomCenter).padding(16.dp)) {
            skin.snackbarHost(snackbarHostState)
        }
        skin.loading(loading)
    }
    dialog?.let { request ->
        skin.dialog(request) { dialog = null }
    }
}

/** 把框架提示时长映射为 Material 提示时长。 */
private fun DuskSnackbarDuration.toMaterialDuration(): SnackbarDuration = when (this) {
    DuskSnackbarDuration.SHORT -> SnackbarDuration.Short
    DuskSnackbarDuration.LONG -> SnackbarDuration.Long
    DuskSnackbarDuration.INDEFINITE -> SnackbarDuration.Indefinite
}
