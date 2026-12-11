/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:08
 * @version 2.0.0
 * @description: 类型化 JSBridge 测试
 *
 * 覆盖 origin 白名单、origin 优先于反序列化、消息编解码、未知类型与处理器异常。
 */
package com.lzq.dusk.webview.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskJsBridgeTest {
    private fun bridge(onMessage: (DuskJsMessage) -> String? = { "ok" }) = DuskJsBridge(
        allowedOrigins = setOf("https://example.com", "https://example.com:8443"),
        handlers = mapOf("greet" to onMessage),
    )

    @Test
    fun dispatchesMessageFromAllowedOrigin() {
        val received = mutableListOf<DuskJsMessage>()
        val bridge = bridge { message ->
            received += message
            "收到"
        }

        val result = bridge.onMessage(
            origin = "https://example.com:8443/page/detail",
            raw = """{"type":"greet","payload":"你好"}""",
        )

        assertEquals(DuskJsBridgeResult.Handled("收到"), result)
        assertEquals(listOf(DuskJsMessage("greet", "你好")), received)
    }

    @Test
    fun rejectsForeignAndMalformedOrigins() {
        val bridge = bridge()

        assertTrue(bridge.onMessage("https://evil.example", """{"type":"greet"}""") is DuskJsBridgeResult.RejectedOrigin)
        assertTrue(bridge.onMessage(null, """{"type":"greet"}""") is DuskJsBridgeResult.RejectedOrigin)
        assertTrue(bridge.onMessage("javascript:alert(1)", """{"type":"greet"}""") is DuskJsBridgeResult.RejectedOrigin)
        assertTrue(bridge.onMessage("file:///tmp/x", """{"type":"greet"}""") is DuskJsBridgeResult.RejectedOrigin)
    }

    @Test
    fun originIsCheckedBeforeDecodingPayload() {
        val bridge = bridge()

        val result = bridge.onMessage("https://evil.example", "not-json")

        assertTrue(result is DuskJsBridgeResult.RejectedOrigin)
    }

    @Test
    fun malformedJsonAndUnknownTypeAreRejected() {
        val bridge = bridge()

        assertTrue(bridge.onMessage("https://example.com", "not-json") is DuskJsBridgeResult.Malformed)
        assertTrue(bridge.onMessage("https://example.com", """{"type":"unknown"}""") is DuskJsBridgeResult.Malformed)
    }

    @Test
    fun handlerExceptionBecomesMalformedResult() {
        val bridge = bridge { throw IllegalStateException("处理器失败") }

        val result = bridge.onMessage("https://example.com", """{"type":"greet"}""")

        val malformed = result as DuskJsBridgeResult.Malformed
        assertEquals("处理器失败", malformed.cause.message)
    }

    @Test
    fun originNormalizationKeepsSchemeHostAndPort() {
        assertEquals("https://example.com", DuskJsBridge.normalizeOrigin("HTTPS://Example.COM/path"))
        assertEquals("http://example.com:8080", DuskJsBridge.normalizeOrigin("http://example.com:8080/a/b"))
        assertEquals(null, DuskJsBridge.normalizeOrigin("https://user:pass@example.com"))
        assertEquals(null, DuskJsBridge.normalizeOrigin("about:blank"))
    }
}
