/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:05
 * @version 2.3.1
 * @description: JS 桥传输通道
 *
 * `@JavascriptInterface` 注入的对象对所有子框架可见，而来源地址只能取主页面 URL，
 * 跨域 iframe 因此可以冒充主页面调用桥。这里优先使用 `WebMessageListener`：
 * 它按消息真实来源校验、只向命中来源规则的框架注入对象；WebView 内核不支持时
 * 退化到「token 包装」——只给主框架注入带随机 token 的包装脚本，子框架拿不到 token。
 */
package com.lzq.dusk.webview.core

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.webview.bridge.DuskJsBridge
import java.security.SecureRandom

/** 页面主框架加载钩子，token 通道需要在文档加载时注入包装脚本。 */
internal interface DuskJsBridgeTransport {
    /** 主框架开始加载；`null` 表示当前通道不需要按页面注入。 */
    fun onMainFrameStarted()

    /** 主框架加载完成，补一次注入以覆盖 `onPageStarted` 落在旧文档上的情况。 */
    fun onMainFrameFinished()

    /** 不需要页面钩子的通道（消息监听自带来源校验）。 */
    object None : DuskJsBridgeTransport {
        override fun onMainFrameStarted() = Unit

        override fun onMainFrameFinished() = Unit
    }
}

/**
 * 安装 JS 桥传输通道。
 *
 * @param pageUrl 主页面地址提供者，token 通道用它作为消息来源。
 * @return 需要挂到页面生命周期上的通道；无需钩子时返回 [DuskJsBridgeTransport.None]。
 */
internal fun installJsBridgeTransport(
    view: WebView,
    pageUrl: () -> String?,
    bridge: DuskJsBridge,
): DuskJsBridgeTransport = installWebMessageListener(view, bridge) ?: installTokenInterface(view, pageUrl, bridge)

/**
 * 首选通道：`WebMessageListener` 按消息真实来源校验，跨域 iframe 不在来源规则内拿不到桥对象。
 *
 * @return 安装成功返回 [DuskJsBridgeTransport.None]；内核不支持或安装失败返回空值，交给 token 通道。
 */
private fun installWebMessageListener(view: WebView, bridge: DuskJsBridge): DuskJsBridgeTransport? {
    val supported = runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) }.getOrDefault(false)
    if (!supported) return null
    return try {
        WebViewCompat.addWebMessageListener(
            view,
            DuskWebViews.JS_INTERFACE_NAME,
            bridge.webMessageOriginRules,
        ) { _, message, sourceOrigin, _, _ ->
            val raw = message.data ?: return@addWebMessageListener
            // 来源取自消息本身，而不是主页面地址：子框架的调用按它自己的来源判定。
            bridge.onMessage(DuskJsBridge.normalizeOrigin(sourceOrigin.toString()), raw)
        }
        DuskJsBridgeTransport.None
    } catch (error: Throwable) {
        // 个别 WebView 实现声明支持却安装失败，降级到 token 通道保证桥可用。
        DuskLog.w(TAG_WEB_VIEW, "WebMessageListener 安装失败，降级为 token 通道", error)
        null
    }
}

/**
 * 兜底通道：`@JavascriptInterface` 照旧注册，但要求调用方带上只存在于主框架的随机 token。
 *
 * 包装脚本只在主框架执行（`window.top === window.self`），并把 `DuskNative` 换成会
 * 自动附加 token 的同名对象，宿主页面原有的 `DuskNative.postMessage(raw)` 写法保持不变。
 */
private fun installTokenInterface(
    view: WebView,
    pageUrl: () -> String?,
    bridge: DuskJsBridge,
): DuskJsBridgeTransport {
    val interfaceObject = DuskTokenJsInterface(randomToken(), pageUrl, bridge)
    view.addJavascriptInterface(interfaceObject, DuskWebViews.JS_INTERFACE_NAME)
    val script = tokenWrapperScript(interfaceObject.token)
    // 支持文档起始脚本时一次注入即可覆盖后续所有主框架文档，否则按页面事件补注入。
    val documentStart = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) &&
            runCatching { WebViewCompat.addDocumentStartJavaScript(view, script, setOf("*")) }.isSuccess
    }.getOrDefault(false)
    return TokenTransport(view, script, documentStart)
}

/** token 通道的页面注入实现。 */
private class TokenTransport(
    private val view: WebView,
    private val script: String,
    private val documentStart: Boolean,
) : DuskJsBridgeTransport {
    override fun onMainFrameStarted() {
        if (!documentStart) inject()
    }

    override fun onMainFrameFinished() {
        if (!documentStart) inject()
    }

    private fun inject() {
        view.evaluateJavascript(script, null)
    }
}

/**
 * token 校验接口。
 *
 * 包装脚本之外的调用方（跨域 iframe、直接拿到原生对象的脚本）拿不到 token，
 * 消息一律丢弃，不会进入桥的来源校验与反序列化。
 */
internal class DuskTokenJsInterface(
    internal val token: String,
    private val pageUrl: () -> String?,
    private val bridge: DuskJsBridge,
) {
    private val main = Handler(Looper.getMainLooper())

    /** 包装脚本转发入口：token 不匹配直接拒绝。 */
    @JavascriptInterface
    fun postMessage(token: String?, raw: String?) {
        if (raw == null || token == null || token != this.token) return
        val origin = DuskJsBridge.normalizeOrigin(pageUrl().orEmpty())
        if (Looper.myLooper() == Looper.getMainLooper()) {
            bridge.onMessage(origin, raw)
        } else {
            // 处理器会操作导航栈与界面状态，统一切回主线程执行。
            main.post { bridge.onMessage(origin, raw) }
        }
    }
}

/** 生成一次性的桥 token。 */
private fun randomToken(): String {
    val bytes = ByteArray(TOKEN_BYTES)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString(separator = "") { byte -> "%02x".format(byte) }
}

/**
 * 构造主框架专用的包装脚本。
 *
 * 脚本只替换主框架的 `DuskNative`，子框架即使能访问到原生对象也拿不到 token。
 */
internal fun tokenWrapperScript(token: String): String = buildString {
    append("(function(){try{")
    append("if(window.top!==window.self)return;")
    append("var native=window.DuskNative;")
    append("if(!native||typeof native.postMessage!=='function')return;")
    append("var token='").append(token).append("';")
    append("window.DuskNative={postMessage:function(raw){try{native.postMessage(token,String(raw))}catch(e){}},__duskReady:true};")
    append("}catch(e){}})();")
}

/** token 字节数。 */
private const val TOKEN_BYTES = 16

/** 日志标签。 */
private const val TAG_WEB_VIEW = "DuskWebView"
