/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:04
 * @version 2.0.0
 * @description: 核心能力到 Compose 的轻量桥接
 *
 * 把分页、页面状态、权限请求与返回手势收敛为少量稳定入口，
 * 不引入导航框架、不强绑 WebView，保持单一 Compose 依赖方向。
 */
package com.lzq.dusk.compose.activity

import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.AnyThread
import androidx.annotation.UiThread
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lzq.dusk.core.system.ActivityResultPermissionRequester
import com.lzq.dusk.core.state.PageController
import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.core.state.PageListState
import com.lzq.dusk.core.system.PermissionRequester
import android.app.Activity

/** 宽度断点分类，与 Material 3 Adaptive 的 600dp / 840dp 断点一致。 */
enum class DuskWindowWidthClass { COMPACT, MEDIUM, EXPANDED }

/** 纯函数断点解析，便于单元测试。 */
@AnyThread
fun resolveDuskWindowWidthClass(widthDp: Int): DuskWindowWidthClass = when {
    widthDp >= EXPANDED_BREAKPOINT_DP -> DuskWindowWidthClass.EXPANDED
    widthDp >= MEDIUM_BREAKPOINT_DP -> DuskWindowWidthClass.MEDIUM
    else -> DuskWindowWidthClass.COMPACT
}

/** 收集中等宽度断点，单位为 dp。 */
const val MEDIUM_BREAKPOINT_DP: Int = 600

/** 收集扩展宽度断点，单位为 dp。 */
const val EXPANDED_BREAKPOINT_DP: Int = 840

/** 以生命周期感知方式收集页面状态。 */
@UiThread
@Composable
fun <S : Any, E : Any> PageController<S, E>.collectUiState(): State<S> =
    uiState.collectAsStateWithLifecycle()

/** 以生命周期感知方式收集分页状态。 */
@UiThread
@Composable
fun <T> PageListController<T>.collectPageState(): State<PageListState<T>> =
    state.collectAsStateWithLifecycle()

/** 读取当前窗口宽度分类，数据来自官方 Material 3 Adaptive。 */
@UiThread
@Composable
fun rememberDuskWindowWidthClass(): DuskWindowWidthClass {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    return when {
        windowSizeClass.isWidthAtLeastBreakpoint(EXPANDED_BREAKPOINT_DP) -> DuskWindowWidthClass.EXPANDED
        windowSizeClass.isWidthAtLeastBreakpoint(MEDIUM_BREAKPOINT_DP) -> DuskWindowWidthClass.MEDIUM
        else -> DuskWindowWidthClass.COMPACT
    }
}

/** 在组合内创建权限请求器，结果回调直接复用核心三态分类。 */
@UiThread
@Composable
fun rememberPermissionRequester(): PermissionRequester {
    val context = LocalContext.current
    val activity = context as? Activity
    val holder = remember { mutableStateOf<ActivityResultPermissionRequester?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        holder.value?.onPermissionResult(grants)
    }
    val requester = remember(launcher) {
        ActivityResultPermissionRequester(launcher) { permission ->
            activity?.shouldShowRequestPermissionRationale(permission) ?: false
        }
    }
    SideEffect { holder.value = requester }
    return requester
}

/**
 * 预测性返回手势桥接。
 *
 * @param enabled 是否启用。
 * @param onBack 手势进度回调，范围为 0 到 1。
 */
@UiThread
@Composable
fun DuskPredictiveBackHandler(
    enabled: Boolean = true,
    onBack: suspend (progress: Float) -> Unit,
) {
    PredictiveBackHandler(enabled = enabled) { events ->
        events.collect { event -> onBack(event.progress) }
    }
}
