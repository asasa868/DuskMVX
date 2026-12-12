/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:28
 * @version 2.0.0
 * @description: 安全 WebView 工厂
 *
 * 统一应用安全设置与客户端：混合内容一律拒绝、SSL 错误一律取消、
 * 渲染进程崩溃不掉进程、下载与文件选择交给宿主钩子。
 */
package com.lzq.dusk.webview.core

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.lzq.dusk.webview.bridge.DuskJsBridge
import java.util.WeakHashMap

/** WebView 安全设置。 */
class DuskWebViewSettings(
    /** 是否启用 JavaScript，默认开启以承载现代页面。 */
    val javaScriptEnabled: Boolean = true,
    /** 是否启用 DOM Storage。 */
    val domStorageEnabled: Boolean = true,
    /** 是否允许访问本地文件，默认关闭。 */
    val allowFileAccess: Boolean = false,
    /** 是否允许访问内容提供者，默认关闭。 */
    val allowContentAccess: Boolean = false,
    /** 自定义 User-Agent，空值表示系统默认。 */
    val userAgent: String? = null,
    /** 正文缩放百分比，默认一百。 */
    val textZoom: Int = 100,
    /** 是否自动加载图片，默认开启。 */
    val loadsImagesAutomatically: Boolean = true,
    /** 是否拦截网络图片，默认不拦截。 */
    val blockNetworkImage: Boolean = false,
)

/** 安全 WebView 工厂。 */
object DuskWebViews {
    /** 每个 WebView 首次应用设置时看到的系统默认 UA，用于清空自定义 UA 时恢复。 */
    private val defaultUserAgents = WeakHashMap<WebView, String>()

    /**
     * 创建已完成安全配置的 WebView。
     *
     * 必须在主线程调用；调用会真实初始化 Chromium 内核，因此只能出现在界面路径。
     */
    fun create(
        context: Context,
        policy: DuskWebViewPolicy = DuskWebViewRuntime.policy(),
        settings: DuskWebViewSettings = DuskWebViewSettings(),
        hooks: DuskWebViewHooks = DuskWebViewHooks(),
        jsBridge: DuskJsBridge? = null,
        onRenderProcessGone: (() -> Unit)? = null,
        onPageStarted: (() -> Unit)? = null,
        onPageFinished: (() -> Unit)? = null,
        onPageError: ((String) -> Unit)? = null,
    ): WebView {
        DuskWebViewRuntime.ensureDataDirectorySuffix()
        DuskWebViewRuntime.recordKernelInitialization()

        val webView = WebView(context)
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        applySettings(webView, settings, policy, systemDark)
        // JS 桥运行在独立线程，不能直接读 WebView；页面地址在主线程回调里缓存后共享。
        val pageUrl = PageUrl()
        webView.webViewClient = createClient(
            policy,
            onRenderProcessGone,
            onPageStarted = { url ->
                pageUrl.value = url
                onPageStarted?.invoke()
            },
            onPageFinished = { url ->
                pageUrl.value = url
                onPageFinished?.invoke()
            },
            onPageError = onPageError,
        )
        webView.webChromeClient = createChromeClient(hooks)
        hooks.download?.let { handler ->
            webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                handler.onDownloadRequest(
                    DuskWebViewDownloadRequest(url, userAgent, contentDisposition, mimeType, contentLength),
                )
            }
        }
        if (jsBridge != null) {
            webView.addJavascriptInterface(DuskJsInterface(pageUrl, jsBridge), JS_INTERFACE_NAME)
        }
        return webView
    }

    /**
     * 把安全设置应用到已有实例。
     *
     * 阅读器调整字号或图片开关时只重建设置，不重建 WebView，网页历史得以保留。
     */
    fun applySettings(view: WebView, settings: DuskWebViewSettings) {
        val night = (view.context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applySettings(view, settings, DuskWebViewRuntime.policy(), night)
    }

    /**
     * 释放 WebView：先摘掉客户端，再停止加载并销毁。
     *
     * 销毁流程会加载空白页并继续回调页面事件；不先摘掉客户端的话，宿主会在离开组合后
     * 收到 `onPageStarted`，把刚展示的错误状态清空并重建页面，形成错误页反复刷新的循环。
     */
    internal fun release(view: WebView) {
        view.webViewClient = WebViewClient()
        view.stopLoading()
        view.loadUrl(DuskWebViewController.BLANK_PAGE)
        view.clearHistory()
        view.removeAllViews()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    private fun applySettings(view: WebView, settings: DuskWebViewSettings, policy: DuskWebViewPolicy, systemDark: Boolean) {
        applyUserAgent(view, settings.userAgent)
        view.settings.apply {
            javaScriptEnabled = settings.javaScriptEnabled
            domStorageEnabled = settings.domStorageEnabled
            allowFileAccess = settings.allowFileAccess
            allowContentAccess = settings.allowContentAccess
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = true
            safeBrowsingEnabled = true
            textZoom = settings.textZoom
            loadsImagesAutomatically = settings.loadsImagesAutomatically
            blockNetworkImage = settings.blockNetworkImage
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                // 个别系统/WebView 组合声明支持但实现抛异常，暗色降级不能影响页面可用性。
                runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, policy.shouldAlgorithmicDarken(systemDark)) }
            }
        }
    }

    /**
     * 应用 User-Agent：自定义值覆盖系统默认，传空值恢复系统默认。
     *
     * `WebSettings` 没有「还原默认 UA」的接口，一旦写入自定义值就无法读回原值，
     * 因此按 WebView 实例记录首次看到的系统默认 UA，清空自定义值时写回。
     * 只在主线程调用（与其余 WebSettings 写入一致），无需额外同步。
     */
    private fun applyUserAgent(view: WebView, custom: String?) {
        val settings = view.settings
        val default = defaultUserAgents.getOrPut(view) { settings.userAgentString }
        val target = custom ?: default
        if (settings.userAgentString != target) settings.userAgentString = target
    }

    private fun createClient(
        policy: DuskWebViewPolicy,
        onRenderProcessGone: (() -> Unit)?,
        onPageStarted: ((String?) -> Unit)?,
        onPageFinished: ((String?) -> Unit)?,
        onPageError: ((String) -> Unit)?,
    ): WebViewClient = object : WebViewClient() {
        private val handler = Handler(Looper.getMainLooper())
        private var timeoutHandled = false
        private val timeoutTask = Runnable {
            if (!timeoutHandled) {
                timeoutHandled = true
                // 超时只重载一次，避免弱网下无限刷新。
                currentView?.reload()
            }
        }
        private var currentView: WebView? = null

        private fun scheduleTimeout(view: WebView) {
            currentView = view
            timeoutHandled = false
            handler.removeCallbacks(timeoutTask)
            handler.postDelayed(timeoutTask, policy.timeoutSeconds * 1_000L)
        }

        private fun cancelTimeout() {
            timeoutHandled = true
            handler.removeCallbacks(timeoutTask)
        }
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            !policy.isUrlAllowed(request.url.toString())

        @Suppress("DEPRECATION", "OverridingDeprecatedMember")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = !policy.isUrlAllowed(url)

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            if (url != null && !policy.isUrlAllowed(url)) {
                view.loadUrl(DuskWebViewController.BLANK_PAGE)
                return
            }
            onPageStarted?.invoke(url)
            scheduleTimeout(view)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            super.onPageFinished(view, url)
            cancelTimeout()
            onPageFinished?.invoke(url)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            super.onReceivedError(view, request, error)
            if (request.isForMainFrame) {
                cancelTimeout()
                onPageError?.invoke("原文暂时无法访问，请重试")
            }
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            super.onReceivedHttpError(view, request, response)
            if (request.isForMainFrame) {
                cancelTimeout()
                onPageError?.invoke("原文服务器返回 " + response.statusCode + "，请重试")
            }
        }

        @Suppress("DEPRECATION")
        override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
            // 安全红线：SSL 错误一律取消，绝不调用 proceed()。
            handler.cancel()
            cancelTimeout()
            onPageError?.invoke("证书校验失败，请检查原文地址")
        }

        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
            // 只回调并返回 true 阻止进程崩溃，释放与重建由宿主（Compose 承载）负责。
            onRenderProcessGone?.invoke()
            (view.parent as? ViewGroup)?.removeView(view)
            return true
        }
    }

    private fun createChromeClient(hooks: DuskWebViewHooks): WebChromeClient = object : WebChromeClient() {
        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            val handler = hooks.fileChooser ?: return false
            val allowMultiple = fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            return handler.onShowFileChooser(fileChooserParams.acceptTypes.toList(), allowMultiple) { uris ->
                filePathCallback.onReceiveValue(uris.toTypedArray())
            }
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean = false
    }

    /** JS 接口名称。 */
    const val JS_INTERFACE_NAME: String = "DuskNative"

    /** 主线程写入、JS 桥线程读取的当前页面地址。 */
    private class PageUrl {
        @Volatile
        var value: String? = null
    }

    private class DuskJsInterface(
        private val pageUrl: PageUrl,
        private val bridge: DuskJsBridge,
    ) {
        private val main = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun postMessage(raw: String) {
            // WebView 的方法只允许主线程调用，这里只读主线程缓存的地址判断来源。
            val origin = DuskJsBridge.normalizeOrigin(pageUrl.value.orEmpty())
            if (Looper.myLooper() == Looper.getMainLooper()) {
                bridge.onMessage(origin, raw)
            } else {
                // 处理器会操作导航栈与界面状态，统一切回主线程执行。
                main.post { bridge.onMessage(origin, raw) }
            }
        }
    }
}
