/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:40
 * @version 2.3.1
 * @description: JS 桥传输通道测试
 *
 * 复现「跨域 iframe 拿到 @JavascriptInterface 对象就能冒充主页面」的缺陷：
 * 兜底通道必须要求只有主框架持有的随机 token，消息才进入来源校验；
 * 来源判定仍按主页面地址执行，不在白名单的页面即使拿到 token 也会被拒。
 */
package com.lzq.dusk.webview.core

import com.lzq.dusk.webview.bridge.DuskJsMessage
import com.lzq.dusk.webview.bridge.DuskJsBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskJsBridgeTransportTest {
    private val payload = """{"type":"ping"}"""

    @Test
    fun tokenInterfaceRejectsMessagesWithoutMatchingToken() {
        val received = mutableListOf<DuskJsMessage>()
        val bridge = bridge(allowed = setOf("https://example.com"), received = received)
        val stub = DuskTokenJsInterface("token-1", { "https://example.com/page" }, bridge)

        stub.postMessage(null, payload)
        stub.postMessage("", payload)
        stub.postMessage("wrong-token", payload)
        assertTrue("不带或带错 token 的消息必须被丢弃", received.isEmpty())

        stub.postMessage("token-1", payload)
        assertEquals("主框架带正确 token 的消息必须正常分发", 1, received.size)
    }

    @Test
    fun correctTokenStillRequiresAllowedPageOrigin() {
        val received = mutableListOf<DuskJsMessage>()
        val bridge = bridge(allowed = setOf("https://example.com"), received = received)
        val stub = DuskTokenJsInterface("token-1", { "https://evil.example.net/page" }, bridge)

        stub.postMessage("token-1", payload)

        assertTrue("token 只证明调用方是主框架，来源仍必须命中白名单", received.isEmpty())
    }

    @Test
    fun factoryInstallsTokenChannelAndInjectsMainFrameWrapper() {
        val received = mutableListOf<DuskJsMessage>()
        val bridge = bridge(allowed = setOf("https://example.com"), received = received)
        val web = DuskWebViews.create(
            context = RuntimeEnvironment.getApplication(),
            jsBridge = bridge,
        )
        val shadow = shadowOf(web)

        val installed = shadow.getJavascriptInterface(DuskWebViews.JS_INTERFACE_NAME)
        assertTrue("内核不支持消息监听时必须安装 token 通道", installed is DuskTokenJsInterface)

        web.webViewClient.onPageStarted(web, "https://example.com/page", null)
        val script = shadow.lastEvaluatedJavascript
        assertNotNull("页面开始时必须注入主框架包装脚本", script)
        assertTrue("包装脚本必须只作用于主框架", script.contains("window.top!==window.self"))
        assertTrue("包装脚本必须携带本次安装的 token", script.contains((installed as DuskTokenJsInterface).token))

        installed.postMessage(installed.token, payload)
        assertEquals("包装脚本转发后消息必须到达处理器", 1, received.size)

        installed.postMessage("forged", payload)
        assertEquals("伪造 token 不得让子框架绕过来源校验", 1, received.size)
    }

    @Test
    fun wrapperScriptReplacesNativeObjectWithTokenForwarder() {
        val script = tokenWrapperScript("abc123")

        assertTrue(script.contains("window.DuskNative"))
        assertTrue(script.contains("native.postMessage(token,String(raw))"))
        assertFalse("脚本不得把 token 暴露给子框架", script.contains("parent.DuskNative"))
    }

    private fun bridge(allowed: Set<String>, received: MutableList<DuskJsMessage>): DuskJsBridge =
        DuskJsBridge(
            allowedOrigins = allowed,
            handlers = mapOf(
                "ping" to { message: DuskJsMessage ->
                    received += message
                    null
                },
            ),
        )
}
