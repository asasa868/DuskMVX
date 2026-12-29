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
import com.lzq.dusk.core.i18n.DuskErrorText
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
    /** 清理阶段仍要接管渲染进程退出，避免死进程回调让应用进程崩溃。 */
    private val disposedClient = object : WebViewClient() {
        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail?) = true
    }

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

        val webView = ManagedWebView(context, DuskWebViewLifecycle(recoveryBudget))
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
        val client = createClient(
            lifecycle = webView.lifecycle,
            policy = policyProvider,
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
        webView.install(client)
        webView.webChromeClient = createChromeClient(webView.lifecycle, hooks)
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
        dispose(view, crashed = false)
    }

    private fun dispose(view: WebView, crashed: Boolean) {
        (view as? ManagedWebView)?.lifecycle?.close()
        if (!destroyedViews.add(view)) return
        viewPolicies.remove(view)
        var failure: Throwable? = null
        fun attempt(action: () -> Unit) {
            try {
                action()
            } catch (error: Throwable) {
                if (failure == null) failure = error
                DuskLog.w(TAG_WEB_VIEW, "WebView 释放步骤失败", error)
            }
        }
        // 清理期间渲染进程仍可能退出，只确认接管，不再通知宿主或重建。
        attempt { view.webViewClient = disposedClient }
        attempt { view.webChromeClient = null }
        if (crashed) {
            // 渲染进程已退出，不能再加载空白页，停止加载失败也必须继续销毁。
            attempt { view.stopLoading() }
        } else {
            attempt { view.stopLoading() }
            attempt { view.loadUrl(DuskWebViewController.BLANK_PAGE) }
            attempt { view.clearHistory() }
            attempt { view.removeAllViews() }
        }
        attempt { (view.parent as? ViewGroup)?.removeView(view) }
        attempt { view.destroy() }
        failure?.let { throw it }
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
        lifecycle: DuskWebViewLifecycle,
        policy: () -> DuskWebViewPolicy,
        onRenderProcessGone: (() -> Unit)?,
        onPageStarted: ((String?) -> Unit)?,
        onPageFinished: ((String?) -> Unit)?,
        onPageError: ((String) -> Unit)?,
    ): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            lifecycle.isReleased || !policy().isUrlAllowed(request.url.toString())

        @Suppress("DEPRECATION", "OverridingDeprecatedMember")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            lifecycle.isReleased || !policy().isUrlAllowed(url)

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (lifecycle.isReleased) return
            super.onPageStarted(view, url, favicon)
            if (url != null && !policy().isUrlAllowed(url)) {
                lifecycle.stop()
                if (url != DuskWebViewController.BLANK_PAGE) view.loadUrl(DuskWebViewController.BLANK_PAGE)
                return
            }
            lifecycle.start(view, policy) { onPageStarted?.invoke(url) }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (lifecycle.isReleased) return
            super.onPageFinished(view, url)
            lifecycle.finish()
            onPageFinished?.invoke(url)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (lifecycle.isReleased) return
            super.onReceivedError(view, request, error)
            if (request.isForMainFrame) {
                lifecycle.stop()
                onPageError?.invoke(
                    DuskErrorText.resolveKey(view.context, "dusk_error_webview_source_unavailable"),
                )
            }
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (lifecycle.isReleased) return
            super.onReceivedHttpError(view, request, response)
            if (request.isForMainFrame) {
                lifecycle.stop()
                onPageError?.invoke(
                    DuskErrorText.resolveKey(
                        view.context,
                        "dusk_error_webview_source_server_returned_please_try_again",
                        response.statusCode,
                    ),
                )
            }
        }

        @Suppress("DEPRECATION")
        override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
            // 安全红线：SSL 错误一律取消，绝不调用 proceed()。
            lifecycle.stop()
            handler.cancel()
            if (lifecycle.isReleased) return
            onPageError?.invoke(
                DuskErrorText.resolveKey(view.context, "dusk_error_webview_certificate_invalid"),
            )
        }

        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
            if (lifecycle.isReleased) {
                if (lifecycle.consumeRepeatCrash()) onPageError?.invoke(RECOVERY_EXHAUSTED_MESSAGE)
                return true
            }
            dispose(view, crashed = true)
            if (lifecycle.tryRecover()) {
                // 销毁完成后再通知宿主重建，宿主侧对旧实例的释放会自动变成空操作。
                onRenderProcessGone?.invoke()
            } else {
                // 达到恢复上限后停止重建，改为错误回调，避免同一页面无限销毁-重建。
                onPageError?.invoke(RECOVERY_EXHAUSTED_MESSAGE)
            }
            return true
        }
    }

    private fun createChromeClient(lifecycle: DuskWebViewLifecycle, hooks: DuskWebViewHooks): WebChromeClient = object : WebChromeClient() {
        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            val handler = hooks.fileChooser ?: return false
            val allowMultiple = fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            return lifecycle.openFileChooser(filePathCallback) { onResult ->
                handler.onShowFileChooser(fileChooserParams.acceptTypes.toList(), allowMultiple, onResult)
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

    /** 渲染进程崩溃恢复预算耗尽后的稳定资源键。 */
    internal const val RECOVERY_EXHAUSTED_KEY: String = "dusk_error_webview_recovery_exhausted"

    /**
     * 渲染进程崩溃恢复预算耗尽后的当前语言提示。
     *
     * 保留该入口供现有承载方读取；新控制流应比较 [RECOVERY_EXHAUSTED_KEY] 或独立失败标识，
     * 不要把本地化文案当作业务分支条件。
     */
    internal val RECOVERY_EXHAUSTED_MESSAGE: String
        get() = DuskErrorText.resolveKey(RECOVERY_EXHAUSTED_KEY)

    /** 主线程写入、JS 桥线程读取的当前页面地址。 */
    private class PageUrl {
        @Volatile
        var value: String? = null
    }

    /** 同时覆盖组合托管和调用方手工拆除的路径，不能依赖内核在停止时补发完成事件。 */
    private class ManagedWebView(context: Context, val lifecycle: DuskWebViewLifecycle) : WebView(context) {
        private var destroyed = false

        fun install(client: WebViewClient) {
            super.setWebViewClient(client)
        }

        override fun setWebViewClient(client: WebViewClient) {
            if (!lifecycle.isReleased && client !== webViewClient) lifecycle.close()
            super.setWebViewClient(client)
        }

        override fun setWebChromeClient(client: WebChromeClient?) {
            if (client !== webChromeClient) lifecycle.cancelFileChooser()
            super.setWebChromeClient(client)
        }

        override fun stopLoading() {
            lifecycle.stop()
            super.stopLoading()
        }

        override fun loadUrl(url: String) {
            lifecycle.stop()
            super.loadUrl(url)
        }

        override fun loadUrl(url: String, additionalHttpHeaders: Map<String, String>) {
            lifecycle.stop()
            super.loadUrl(url, additionalHttpHeaders)
        }

        override fun postUrl(url: String, postData: ByteArray) {
            lifecycle.stop()
            super.postUrl(url, postData)
        }

        override fun loadData(data: String, mimeType: String?, encoding: String?) {
            lifecycle.stop()
            super.loadData(data, mimeType, encoding)
        }

        override fun loadDataWithBaseURL(
            baseUrl: String?,
            data: String,
            mimeType: String?,
            encoding: String?,
            historyUrl: String?,
        ) {
            lifecycle.stop()
            super.loadDataWithBaseURL(baseUrl, data, mimeType, encoding, historyUrl)
        }

        override fun onDetachedFromWindow() {
            lifecycle.stop()
            super.onDetachedFromWindow()
        }

        override fun destroy() {
            if (destroyed) return
            destroyed = true
            lifecycle.close()
            destroyedViews.add(this)
            viewPolicies.remove(this)
            super.setWebViewClient(disposedClient)
            super.setWebChromeClient(null)
            super.destroy()
        }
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
    private var viewGeneration = 0L

    init {
        require(maxRecoveries >= 0) { "最大恢复次数不得为负数" }
    }

    /** 已消耗的恢复次数。 */
    val used: Int
        get() = recoveries

    fun registerView(): Long = ++viewGeneration

    fun exhaustedFor(generation: Long): Boolean = generation == viewGeneration && recoveries >= maxRecoveries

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
