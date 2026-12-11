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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lzq.dusk.webview.bridge.DuskJsBridge

/**
 * 安全 WebView 承载。
 *
 * @param url 初始地址，变化时触发重新加载。
 * @param modifier 外层修饰符。
 * @param policy 安全策略。
 * @param settings 安全设置。
 * @param hooks 文件选择与下载钩子。
 * @param jsBridge 类型化 JSBridge，为空时不注册任何 JS 接口。
 * @param onWebViewCreated 视图创建回调。
 * @param onRenderProcessGone 渲染进程崩溃回调，框架随后重建视图。
 * @param onPageStarted 主文档开始加载回调。
 * @param onPageFinished 主文档加载完成回调。
 * @param onPageError 主文档加载失败回调，参数为可直接展示的中文原因。
 */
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
    var generation by remember { mutableIntStateOf(0) }
    key(generation) {
        var view by remember { mutableStateOf<WebView?>(null) }
        // 只跟踪调用方请求的地址：正文内跳转后 current.url 会变化，不能据此把页面拉回初始地址。
        val urlGate = remember { DuskWebViewUrlGate(url) }
        AndroidView(
            modifier = modifier,
            factory = { context ->
                DuskWebViews.create(
                    context = context,
                    policy = policy,
                    settings = settings,
                    hooks = hooks,
                    jsBridge = jsBridge,
                    onRenderProcessGone = {
                        generation++
                        onRenderProcessGone()
                    },
                    onPageStarted = onPageStarted,
                    onPageFinished = onPageFinished,
                    onPageError = onPageError,
                ).also { created ->
                    view = created
                    urlGate.markLoaded(url)
                    created.loadUrl(url)
                    onWebViewCreated(created)
                }
            },
            update = { current ->
                if (urlGate.shouldLoad(url)) current.loadUrl(url)
                // 字号与图片开关在阅读过程中可调，必须落到已有实例而不是等待重建。
                DuskWebViews.applySettings(current, settings)
            },
        )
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
