/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: H5 JS 协议测试
 *
 * 覆盖来源拒绝、`dusk.navigate` 经页面解析导航、`dusk.finish` 回传结果与非法消息回执。
 */
package com.lzq.dusk.navigation

import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.config.DuskNavigationConfig
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.h5.DuskH5AccessPolicy
import com.lzq.dusk.navigation.h5.H5_MESSAGE_FINISH
import com.lzq.dusk.navigation.h5.H5_MESSAGE_NAVIGATE
import com.lzq.dusk.navigation.h5.createDuskH5Bridge
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.webview.bridge.DuskJsBridgeResult
import com.lzq.dusk.webview.bridge.DuskJsMessage
import com.lzq.dusk.webview.core.DuskWebViewPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@Serializable
data object H5Home : DuskRoute

@Serializable
data class H5Article(val id: String) : DuskRoute

@Serializable
data class H5Result(val value: String)

class DuskH5BridgeTest {
    private val events = mutableListOf<DuskNavEvent>()
    private lateinit var controller: DuskNavController
    private lateinit var bridge: com.lzq.dusk.webview.bridge.DuskJsBridge

    @Before
    fun setUp() {
        DuskNavigationRuntime.reset()
        val registry = DuskRouteRegistry().apply {
            register("article") { params ->
                H5Article(params?.get("id")?.jsonPrimitive?.content ?: error("缺少 id"))
            }
        }
        val config = DuskNavigationConfig().apply { this.registry = registry }
        DuskNavigationRuntime.install(config.snapshot(), null)
        controller = DuskNavController(NavBackStack<DuskRoute>(H5Home))
        val policy = DuskH5AccessPolicy(setOf("example.com"), DuskWebViewPolicy())
        bridge = createDuskH5Bridge(controller, policy) { events += it }
    }

    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
    }

    @Test
    fun rejectsMessagesFromUnknownOrigin() {
        val result = bridge.onMessage("https://evil.com", message(H5_MESSAGE_NAVIGATE, navigatePayload()))

        assertTrue(result is DuskJsBridgeResult.RejectedOrigin)
        assertEquals(listOf<DuskRoute>(H5Home), controller.stack)
    }

    @Test
    fun navigateMessageUsesPageResolverAndGuards() {
        val result = bridge.onMessage("https://example.com", message(H5_MESSAGE_NAVIGATE, navigatePayload()))

        assertEquals(DuskJsBridgeResult.Handled("""{"ok":true}"""), result)
        assertEquals(listOf<DuskRoute>(H5Home, H5Article("42")), controller.stack)
    }

    @Test
    fun unknownPageNavigateReturnsFailureAndEvent() {
        val result = bridge.onMessage(
            "https://example.com",
            message(H5_MESSAGE_NAVIGATE, """{"page":"missing"}"""),
        )

        assertEquals(DuskJsBridgeResult.Handled("""{"ok":false}"""), result)
        assertTrue(events.single() is DuskNavEvent.H5MessageIgnored)
        assertEquals(listOf<DuskRoute>(H5Home), controller.stack)
    }

    @Test
    fun finishMessagePublishesResultToPreviousDestination() {
        controller.navigate(H5Article("1"))

        val result = bridge.onMessage("https://example.com", message(H5_MESSAGE_FINISH, finishPayload()))

        assertEquals(DuskJsBridgeResult.Handled("""{"ok":true}"""), result)
        assertEquals(listOf<DuskRoute>(H5Home), controller.stack)
        val received = runBlocking { withTimeout(2_000) { controller.results(H5Result.serializer()).first() } }
        assertEquals(H5Result("ok"), received)
    }

    @Test
    fun malformedFinishPayloadReturnsFailure() {
        controller.navigate(H5Article("1"))

        val result = bridge.onMessage("https://example.com", message(H5_MESSAGE_FINISH, """{"payload":1}"""))

        assertEquals(DuskJsBridgeResult.Handled("""{"ok":false}"""), result)
        assertEquals(listOf<DuskRoute>(H5Home, H5Article("1")), controller.stack)
        assertTrue(events.single() is DuskNavEvent.H5MessageIgnored)
    }

    private fun navigatePayload(): String = """{"page":"article","params":{"id":"42"}}"""

    private fun finishPayload(): String =
        """{"key":"saved","payload":"{\"value\":\"ok\"}"}"""

    private fun message(type: String, payload: String?): String =
        Json.encodeToString(DuskJsMessage.serializer(), DuskJsMessage(type, payload))
}
