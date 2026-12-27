/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:51"
 * @version 2.11.3
 * @description 登录弹层和提示的带编号确认
 *
 * 界面恢复保留已打开的弹层，撤销只执行队列中仍然有效的动作。
 */
package com.example.duskmvx.wanandroid

import android.os.SystemClock
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.duskmvx.wanandroid.core.PendingWanEffect
import com.example.duskmvx.wanandroid.core.WanEffect
import com.example.duskmvx.wanandroid.core.WanViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 确认后由组合保存已打开的弹层，待展示请求由模型队列持有。 */
@Composable
internal fun rememberWanLogin(
    pending: StateFlow<List<PendingWanEffect>>,
    acknowledge: (Long) -> Unit,
): MutableState<Boolean> {
    val events by pending.collectAsStateWithLifecycle()
    val open = rememberSaveable { mutableStateOf(false) }
    val id = events.firstOrNull { it.effect == WanEffect.Login }?.id
    LaunchedEffect(pending, id) {
        if (id != null && pending.value.any { it.id == id }) {
            open.value = true
            acknowledge(id)
        }
    }
    return open
}

/** 仅传入提示，较早的登录请求必须由登录弹层自行确认。 */
internal suspend fun presentWanNotice(
    id: Long,
    pending: StateFlow<List<PendingWanEffect>>,
    host: WanNoticeHost,
    acknowledge: (Long) -> Unit,
    undo: (suspend () -> Unit) -> Unit,
) {
    val notices = pending.value.filter { it.effect is WanEffect.Notice }
    val selected = notices.firstOrNull { it.id == id } ?: return
    val coordinator = WanNoticeCoordinator(host, { confirmed ->
        if (pending.value.any { it.id == confirmed }) acknowledge(confirmed)
    }, { action ->
        if (pending.value.any { it.id == id }) {
            acknowledge(id)
            undo(action)
        }
    })
    coordinator.present(selected, notices)
}

@Composable
internal fun WanNoticeEffects(model: WanViewModel, snackbar: SnackbarHostState) {
    val pending by model.pendingEffects.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val host = key(snackbar, state.session) {
        val scope = rememberCoroutineScope()
        remember { WanSnackbarHost(snackbar, scope) }
    }
    val selected = pending.lastOrNull { (it.effect as? WanEffect.Notice)?.let { notice -> notice.undo == null } == true }
        ?: pending.firstOrNull { (it.effect as? WanEffect.Notice)?.undo != null }
    LaunchedEffect(model, selected?.id) {
        val notice = selected ?: return@LaunchedEffect
        val effect = notice.effect as WanEffect.Notice
        if (effect.undo == null) {
            presentWanNotice(notice.id, model.pendingEffects, host, model::acknowledgeEffect, model::undo)
            return@LaunchedEffect
        }
        // 只有在前台计时，打断或重建取消展示时仍保留待确认事件。
        coroutineScope {
            var remaining = 10_000L
            val timer = launch {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    val started = SystemClock.elapsedRealtime()
                    try {
                        delay(remaining)
                        snackbar.currentSnackbarData?.dismiss()
                    } finally {
                        remaining = (remaining - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(0)
                    }
                }
            }
            try {
                presentWanNotice(notice.id, model.pendingEffects, host, model::acknowledgeEffect, model::undo)
            } finally {
                timer.cancel()
            }
        }
    }
}
