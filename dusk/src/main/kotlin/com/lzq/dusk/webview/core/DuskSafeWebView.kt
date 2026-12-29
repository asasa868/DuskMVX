/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:38
 * @version 2.0.0
 * @description: Compose-first 安全 WebView 承载
 *
 * 用 `AndroidView` 承载真实 WebView，崩溃时通过代际键重建；
 * 离开组合立即停止加载并销毁视图，避免后台页面与窗口泄漏。
 */
package com.lzq.dusk.webview.core

import android.webkit.WebView
import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lzq.dusk.webview.bridge.DuskJsBridge

/**
 * 安全 WebView 承载。
 *
 * @param url 初始地址，变化时触发重新加载。
 * @param modifier 外层修饰符。
 * @param policy 安全策略；运行时变化会立即作用于已有实例，无需重建。
 * @param settings 安全设置。
 * @param hooks 文件选择与下载钩子。
 * @param jsBridge 类型化 JSBridge，为空时不注册任何 JS 接口；实例变化时重建承载视图并切换桥。
 * @param onWebViewCreated 视图创建回调。
 * @param onRenderProcessGone 渲染进程崩溃回调；未超过恢复上限时框架随后重建视图。
 * @param onPageStarted 主文档开始加载回调。
 * @param onPageFinished 主文档加载完成回调。
 * @param onPageError 主文档加载失败回调，参数为可直接展示的当前语言原因；渲染进程恢复次数用尽时也通过它通知。
 */
@UiThread
@Composable
fun DuskSafeWebView(
    url: String,
    modifier: Modifier = Modifier,
    policy: DuskWebViewPolicy = DuskWebViewRuntime.policy(),
    settings: DuskWebViewSettings = DuskWebViewSettings(),
    hooks: DuskWebViewHooks = DuskWebViewHooks(),
    jsBridge: DuskJsBridge? = null,
    onWebViewCreated: (WebView) -> Unit = {},
    onRenderProcessGone: () -> Unit = {},
    onPageStarted: () -> Unit = {},
    onPageFinished: () -> Unit = {},
    onPageError: (String) -> Unit = {},
) {
    DuskSafeWebViewInternal(
        url = url,
        modifier = modifier,
        policy = policy,
        settings = settings,
        hooks = hooks,
        jsBridge = jsBridge,
        onWebViewCreated = onWebViewCreated,
        onRenderProcessGone = onRenderProcessGone,
        onPageStarted = { onPageStarted() },
        onPageFinished = onPageFinished,
        onPageError = onPageError,
    )
}

/**
 * 内部承载实现，向包内调用方提供主文档真实地址。
 *
 * 页面事件与策略统一通过 [rememberUpdatedState] 读取最新组合值：`AndroidView` 工厂只在
 * 首次挂载或 `/key` 变化时执行，若把回调直接封进 `WebViewClient`，重组后的新策略与新闭包不会生效。
 *
 * @param onPageStarted 主文档开始加载回调，参数为 [WebViewClient.onPageStarted] 提供的地址。
 */
@UiThread
@Composable
internal fun DuskSafeWebViewInternal(
    url: String,
    modifier: Modifier = Modifier,
    policy: DuskWebViewPolicy = DuskWebViewRuntime.policy(),
    settings: DuskWebViewSettings = DuskWebViewSettings(),
    hooks: DuskWebViewHooks = DuskWebViewHooks(),
    jsBridge: DuskJsBridge? = null,
    onWebViewCreated: (WebView) -> Unit = {},
    onRenderProcessGone: () -> Unit = {},
    onPageStarted: (String?) -> Unit = {},
    onPageFinished: () -> Unit = {},
    onPageError: (String) -> Unit = {},
) {
    var generation by remember { mutableIntStateOf(0) }
    val latestPolicy by rememberUpdatedState(policy)
    val latestHooks by rememberUpdatedState(hooks)
    val latestOnWebViewCreated by rememberUpdatedState(onWebViewCreated)
    val latestOnRenderProcessGone by rememberUpdatedState(onRenderProcessGone)
    val latestOnPageStarted by rememberUpdatedState(onPageStarted)
    val latestOnPageFinished by rememberUpdatedState(onPageFinished)
    val latestOnPageError by rememberUpdatedState(onPageError)
    // 恢复预算跨越重建代际共享：同一页面连续崩溃达到上限后停止重建，避免无限循环。
    val recoveryBudget = remember { DuskWebViewRecoveryBudget() }
    // 桥实例变化意味着来源白名单或处理器可能已变，旧通道无法撤销，只能重建并销毁旧实例。
    key(generation, jsBridge) {
        var view by remember { mutableStateOf<WebView?>(null) }
        // 只跟踪调用方请求的地址：正文内跳转后 current.url 会变化，不能据此把页面拉回初始地址。
        val urlGate = remember { DuskWebViewUrlGate(url) }
        // 记录最近一次主文档地址：策略收紧时据此复核当前页面，不依赖 WebView.getUrl 的实现时序。
        var loadedUrl by remember { mutableStateOf<String?>(null) }
        AndroidView(
            modifier = modifier,
            factory = { context ->
                DuskWebViews.createManaged(
                    context = context,
                    policyProvider = { latestPolicy },
                    settings = settings,
                    hooks = latestHooks,
                    jsBridge = jsBridge,
                    recoveryBudget = recoveryBudget,
                    onRenderProcessGone = {
                        generation++
                        latestOnRenderProcessGone()
                    },
                    onPageStarted = { startedUrl ->
                        loadedUrl = startedUrl
                        latestOnPageStarted(startedUrl)
                    },
                    onPageFinished = { finishedUrl ->
                        loadedUrl = finishedUrl
                        latestOnPageFinished()
                    },
                    onPageError = { message -> latestOnPageError(message) },
                ).also { created ->
                    view = created
                    urlGate.markLoaded(url)
                    created.loadUrl(url)
                    latestOnWebViewCreated(created)
                }
            },
            update = { current ->
                if (urlGate.shouldLoad(url)) current.loadUrl(url)
                // 字号、图片开关与依赖策略的暗色项必须落到已有实例，并沿用当前最新策略。
                DuskWebViews.applySettings(current, settings, latestPolicy)
            },
        )
        LaunchedEffect(policy) {
            // 策略收紧后立即复核当前主文档：已加载页面不再被允许时卸载到空白页，而不是等下一次跳转。
            val current = loadedUrl ?: return@LaunchedEffect
            if (current != DuskWebViewController.BLANK_PAGE && !policy.isUrlAllowed(current)) {
                view?.loadUrl(DuskWebViewController.BLANK_PAGE)
            }
        }
        DisposableEffect(Unit) {
            onDispose {
                // 释放时先摘掉客户端，离开组合后不再向宿主派发页面事件。
                view?.let(DuskWebViews::release)
                view = null
            }
        }
    }
}

/**
 * 记录调用方最后一次请求的地址。
 *
 * WebView 自身地址会因正文内跳转而变化，只有入参地址变化才需要重新加载，
 * 否则任何重组都会把用户带回文章开头。
 */
internal class DuskWebViewUrlGate(initial: String) {
    private var requested = initial

    /** 入参地址变化时返回 true，并记住新地址。 */
    fun shouldLoad(target: String): Boolean {
        if (requested == target) return false
        requested = target
        return true
    }

    /** 视图创建时已经加载过该地址，避免首次重组重复加载。 */
    fun markLoaded(target: String) {
        requested = target
    }
}
