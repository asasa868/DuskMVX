/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:52
 * @version 2.0.0
 * @description: 页面状态与一次性效果宿主
 *
 * 只在 `STARTED` 状态收集页面状态与效果，避免后台界面继续消费事件；
 * 曝光钩子按页面键去重，保证一次可见只上报一次。
 */
package com.lzq.dusk.compose.screen

import androidx.annotation.AnyThread
import androidx.annotation.UiThread
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lzq.dusk.core.state.PageController
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/** 页面曝光去重器，同一键只返回一次 `true`。 */
@AnyThread
class DuskExposureTracker {
    private val exposed: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    /**
     * 标记页面已曝光。
     *
     * @return 首次标记返回 `true`，重复标记返回 `false`。
     */
    fun markExposed(key: String): Boolean = exposed.add(key)

    /** 清空全部曝光记录，供测试隔离使用。 */
    fun reset() {
        exposed.clear()
    }
}

/**
 * 页面宿主。
 *
 * @param controller 页面状态与效果控制器。
 * @param modifier 外层修饰符。
 * @param exposureKey 曝光去重键，默认使用控制器身份。
 * @param onExposure 首次进入 `STARTED` 时触发一次。
 * @param onEffect 一次性效果消费回调。
 * @param content 状态渲染内容。
 */
@UiThread
@Composable
fun <S : Any, E : Any> DuskScreenHost(
    controller: PageController<S, E>,
    modifier: Modifier = Modifier,
    exposureKey: String? = null,
    onExposure: (() -> Unit)? = null,
    onEffect: (E) -> Unit,
    content: @Composable (S) -> Unit,
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val tracker = remember(controller, exposureKey) { DuskExposureTracker() }
    // 效果协程只在键变化时重启，闭包里必须读最新的回调，否则重组换掉回调后仍调旧的。
    val currentOnExposure by rememberUpdatedState(onExposure)
    val currentOnEffect by rememberUpdatedState(onEffect)

    LaunchedEffect(controller, lifecycleOwner, exposureKey) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val key = exposureKey ?: controller.hashCode().toString()
            if (tracker.markExposed(key)) currentOnExposure?.invoke()
        }
    }
    LaunchedEffect(controller, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            controller.effects.collect { currentOnEffect(it) }
        }
    }

    Box(modifier) {
        content(state)
    }
}
