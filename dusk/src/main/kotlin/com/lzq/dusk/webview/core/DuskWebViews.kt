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
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.webview.bridge.DuskJsBridge
import java.util.Collections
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

    /** 已经销毁的实例；释放与崩溃清理都可能走到同一实例，重复销毁必须无副作用。 */
    private val destroyedViews: MutableSet<WebView> =
        Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())

    /** 每个 WebView 关联的安全策略：创建时登记，供公开 applySettings 沿用调用方自定义策略。 */
    private val viewPolicies: MutableMap<WebView, DuskWebViewPolicy> =
        Collections.synchronizedMap(WeakHashMap<WebView, DuskWebViewPolicy>())

    /**
     * 创建已完成安全配置的 WebView。
     *
     * 必须在主线程调用；调用会真实初始化 Chromium 内核，因此只能出现在界面路径。
     *
     * 渲染进程连续崩溃且期间没有页面成功加载时，恢复次数达到上限后不再回调 `onRenderProcessGone`，
     * 改为通过 `onPageError` 通知，避免同一页面无限重建。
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
    ): WebView = createManaged(
        context = context,
        policyProvider = { policy },
        settings = settings,
        hooks = hooks,
        jsBridge = jsBridge,
        recoveryBudget = DuskWebViewRecoveryBudget(),
        onRenderProcessGone = onRenderProcessGone,
        onPageStarted = onPageStarted?.let { callback -> { _ -> callback() } },
        onPageFinished = onPageFinished?.let { callback -> { _ -> callback() } },
        onPageError = onPageError,
    )

    /**
     * 内部创建入口：策略与页面回调按调用时机读取，供 Compose 承载在重组后保持最新闭包。
     *
     * @param policyProvider 返回当前生效策略；客户端拦截与超时计时每次回调都重新读取。
     * @param recoveryBudget 跨视图代际共享的崩溃恢复预算，避免页面持续崩溃时无限重建。
     * @param onPageStarted 主文档开始加载回调，参数为本次主文档地址。
     * @param onPageFinished 主文档加载完成回调，参数为本次主文档地址。
     */
    internal fun createManaged(
        context: Context,
        policyProvider: () -> DuskWebViewPolicy,
        settings: DuskWebViewSettings,
        hooks: DuskWebViewHooks,
        jsBridge: DuskJsBridge?,
        recoveryBudget: DuskWebViewRecoveryBudget,
        onRenderProcessGone: (() -> Unit)?,
        onPageStarted: ((String?) -> Unit)?,
        onPageFinished: ((String?) -> Unit)?,
        onPageError: ((String) -> Unit)?,
    ): WebView {
        DuskWebViewRuntime.ensureDataDirectorySuffix()
        DuskWebViewRuntime.recordKernelInitialization()

        val webView = WebView(context)
        val initialPolicy = policyProvider()
        viewPolicies[webView] = initialPolicy
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        applySettings(webView, settings, initialPolicy, systemDark)
        // JS 桥运行在独立线程，不能直接读 WebView；页面地址在主线程回调里缓存后共享。
        val pageUrl = PageUrl()
        // 桥要先于页面加载装好：token 通道还需要在页面事件里注入主框架包装脚本。
        val jsTransport = jsBridge?.let { bridge ->
            installJsBridgeTransport(webView, { pageUrl.value }, bridge)
        }
        webView.webViewClient = createClient(
            policy = policyProvider,
            recoveryBudget = recoveryBudget,
            onRenderProcessGone = onRenderProcessGone,
            onPageStarted = { url ->
                pageUrl.value = url
                jsTransport?.onMainFrameStarted()
                onPageStarted?.invoke(url)
            },
            onPageFinished = { url ->
                pageUrl.value = url
                jsTransport?.onMainFrameFinished()
                onPageFinished?.invoke(url)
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
        return webView
    }

    /**
     * 把安全设置应用到已有实例。
     *
     * 阅读器调整字号或图片开关时只重建设置，不重建 WebView，网页历史得以保留。
     */
    fun applySettings(view: WebView, settings: DuskWebViewSettings) {
        applySettings(view, settings, policyFor(view))
    }

    /** 返回与该视图关联的策略；未经本工厂创建的视图回退到当前运行时策略。 */
    internal fun policyFor(view: WebView): DuskWebViewPolicy =
        viewPolicies[view] ?: DuskWebViewRuntime.policy()

    /** 按显式策略应用设置并更新视图关联的策略，供 Compose 承载在策略变化后调用。 */
    internal fun applySettings(view: WebView, settings: DuskWebViewSettings, policy: DuskWebViewPolicy) {
        viewPolicies[view] = policy
        val night = (view.context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applySettings(view, settings, policy, night)
    }

    /**
     * 释放 WebView：先摘掉客户端，再停止加载并销毁。
     *
     * 销毁流程会加载空白页并继续回调页面事件；不先摘掉客户端的话，宿主会在离开组合后
     * 收到 `onPageStarted`，把刚展示的错误状态清空并重建页面，形成错误页反复刷新的循环。
     */
    internal fun release(view: WebView) {
        if (!destroyedViews.add(view)) return
        viewPolicies.remove(view)
        view.webViewClient = WebViewClient()
        view.stopLoading()
        view.loadUrl(DuskWebViewController.BLANK_PAGE)
        view.clearHistory()
        view.removeAllViews()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    /**
     * 销毁渲染进程崩溃后的 WebView。
     *
     * 崩溃实例只能销毁、不能再加载页面：先摘掉客户端与加载状态，再脱离视图树并销毁，
     * 让宿主随后的重建不会与旧实例的延迟回调或超时重载互相干扰。
     */
    private fun destroyCrashedView(view: WebView) {
        if (!destroyedViews.add(view)) return
        viewPolicies.remove(view)
        view.webViewClient = WebViewClient()
        view.webChromeClient = null
        try {
            view.stopLoading()
        } catch (error: Throwable) {
            // 渲染进程已退出，个别实现会在这里抛异常；销毁流程必须继续。
            DuskLog.w(TAG_WEB_VIEW, "崩溃实例停止加载失败", error)
        }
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
                val _ = runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, policy.shouldAlgorithmicDarken(systemDark)) }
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
        policy: () -> DuskWebViewPolicy,
        recoveryBudget: DuskWebViewRecoveryBudget,
        onRenderProcessGone: (() -> Unit)?,
        onPageStarted: ((String?) -> Unit)?,
        onPageFinished: ((String?) -> Unit)?,
        onPageError: ((String) -> Unit)?,
    ): WebViewClient = object : WebViewClient() {
        private val handler = Handler(Looper.getMainLooper())
        private var timeoutHandled = false
        private var pageFailed = false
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
            handler.postDelayed(timeoutTask, policy().timeoutSeconds * 1_000L)
        }

        private fun cancelTimeout() {
            timeoutHandled = true
            handler.removeCallbacks(timeoutTask)
        }
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            !policy().isUrlAllowed(request.url.toString())

        @Suppress("DEPRECATION", "OverridingDeprecatedMember")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = !policy().isUrlAllowed(url)

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            if (url != null && !policy().isUrlAllowed(url)) {
                view.loadUrl(DuskWebViewController.BLANK_PAGE)
                return
            }
            pageFailed = false
            onPageStarted?.invoke(url)
            scheduleTimeout(view)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            super.onPageFinished(view, url)
            cancelTimeout()
            // 只有正常加载完成才清零恢复预算；连续崩溃之间没有成功加载会持续累计。
            if (!pageFailed) recoveryBudget.reset()
            onPageFinished?.invoke(url)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            super.onReceivedError(view, request, error)
            if (request.isForMainFrame) {
                pageFailed = true
                cancelTimeout()
                onPageError?.invoke("原文暂时无法访问，请重试")
            }
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            super.onReceivedHttpError(view, request, response)
            if (request.isForMainFrame) {
                pageFailed = true
                cancelTimeout()
                onPageError?.invoke("原文服务器返回 " + response.statusCode + "，请重试")
            }
        }

        @Suppress("DEPRECATION")
        override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
            // 安全红线：SSL 错误一律取消，绝不调用 proceed()。
            pageFailed = true
            handler.cancel()
            cancelTimeout()
            onPageError?.invoke("证书校验失败，请检查原文地址")
        }

        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
            // 崩溃后的实例不可再用，只允许销毁；不销毁会让每次崩溃都留下一个死掉的 WebView。
            cancelTimeout()
            destroyCrashedView(view)
            if (recoveryBudget.tryRecover()) {
                // 销毁完成后再通知宿主重建，宿主侧对旧实例的释放会自动变成空操作。
                onRenderProcessGone?.invoke()
            } else {
                // 达到恢复上限后停止重建，改为错误回调，避免同一页面无限销毁-重建。
                onPageError?.invoke(RECOVERY_EXHAUSTED_MESSAGE)
            }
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
                // 官方契约：取消选择时回传 null；宿主给出空列表同样视为取消。
                filePathCallback.onReceiveValue(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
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

    /** 日志标签。 */
    private const val TAG_WEB_VIEW: String = "DuskWebView"

    /** 渲染进程崩溃恢复预算耗尽后的提示文案；承载方据此区分恢复次数用尽与其他加载失败。 */
    internal const val RECOVERY_EXHAUSTED_MESSAGE: String = "页面渲染进程反复异常退出，请稍后重试"

    /** 主线程写入、JS 桥线程读取的当前页面地址。 */
    private class PageUrl {
        @Volatile
        var value: String? = null
    }
}

/**
 * 渲染进程崩溃恢复预算。
 *
 * 在单次成功加载之前累计恢复次数；达到 `maxRecoveries` 后拒绝继续重建，
 * 与 [DuskWebViewController] 的恢复上限语义保持一致。
 */
internal class DuskWebViewRecoveryBudget(
    private val maxRecoveries: Int = DuskWebViewController.DEFAULT_MAX_RECOVERIES,
) {
    private var recoveries = 0

    init {
        require(maxRecoveries >= 0) { "最大恢复次数不得为负数" }
    }

    /** 已消耗的恢复次数。 */
    val used: Int
        get() = recoveries

    /** 尝试占用一次恢复预算；预算用尽返回 `false`。 */
    fun tryRecover(): Boolean {
        if (recoveries >= maxRecoveries) return false
        recoveries += 1
        return true
    }

    /** 页面成功加载后清零，只有连续崩溃才会触发上限。 */
    fun reset() {
        recoveries = 0
    }
}
