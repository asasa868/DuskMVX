package com.example.duskmvx.gradual

import com.lzq.dawn.sseClient.SseCallback
import com.lzq.dawn.sseClient.SseClient
import com.lzq.dawn.sseClient.SseConfig
import com.lzq.dawn.sseClient.SseEvent
import com.lzq.dawn.sseClient.SseState
import com.lzq.dawn.webSocket.WebSocketConfig
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T03:07:30+08:00
 * @version 0.0.32
 * @description 通过受控服务验证事件流、取消、错误和公开协议配置。
 */
class StreamingExampleTest {
    private lateinit var server: MockWebServer

    @Before
    fun startControlledService() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun closeControlledService() {
        server.shutdown()
    }

    @Test
    fun eventStreamParsesFieldsAndCompletesWithoutRetryAtNormalEnd() = runBlocking {
        server.enqueue(eventResponse("\uFEFF: 保活\r\nid: 7\r\nevent: notice\r\ndata: first\r\ndata: second\r\n\r\ndata: done\n\n"))
        val states = CopyOnWriteArrayList<SseState>()
        val config = SseConfig(server.url("/events").toString(), mapOf("X-Example" to "controlled"), 1, 0)
        val client = SseClient(config, recorder(states))

        val events = withTimeout(5_000) { client.connect().toList() }

        assertEquals(listOf(SseEvent("notice", "first\nsecond", "7"), SseEvent("message", "done", "7")), events)
        assertEquals(listOf(SseState.Connecting, SseState.Connected, SseState.Disconnected), states)
        assertEquals("controlled", server.takeRequest().getHeader("X-Example"))
        assertEquals(1, server.requestCount)
        assertEquals(1, config.maxRetry)
        assertEquals(0L, config.retryDelayMillis)
    }

    @Test
    fun emptyEventStreamAndUnterminatedFrameDoNotInventEvents() = runBlocking {
        server.enqueue(eventResponse(""))
        server.enqueue(eventResponse("data: 未闭合"))

        assertTrue(withTimeout(5_000) { SseClient(SseConfig(server.url("/empty").toString())).connect().toList() }.isEmpty())
        assertTrue(withTimeout(5_000) { SseClient(SseConfig(server.url("/partial").toString())).connect().toList() }.isEmpty())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun invalidStatusAndMediaTypeTerminateWithAnIoFailure() = runBlocking {
        for (response in listOf(eventResponse("data: bad\n\n").setResponseCode(503),
            MockResponse().setHeader("Content-Type", "application/json").setBody("{}"))) {
            server.enqueue(response)
            val states = CopyOnWriteArrayList<SseState>()
            val client = SseClient(SseConfig(server.url("/invalid").toString(), maxRetry = 0), recorder(states))
            try {
                withTimeout(5_000) { client.connect().toList() }
                fail("非法响应不能作为成功事件返回")
            } catch (failure: IOException) {
                assertTrue(failure.message?.contains("Invalid SSE response") == true)
            }
            assertEquals(listOf(SseState.Connecting, SseState.Disconnected), states)
        }
    }

    @Test
    fun cancelingCollectionCancelsThePendingTransportWithoutRetry() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val states = CopyOnWriteArrayList<SseState>()
        val client = SseClient(SseConfig(server.url("/pending").toString(), maxRetry = 2, retryDelayMillis = 0), recorder(states))
        val collection = launch(Dispatchers.Default) { client.connect().collect() }
        try {
            val request = withContext(Dispatchers.IO) { server.takeRequest(5, TimeUnit.SECONDS) }
            assertEquals("/pending", request?.path)
        } finally {
            collection.cancelAndJoin()
        }
        assertTrue(collection.isCancelled)
        assertEquals(listOf(SseState.Connecting), states)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun takingOneEventStopsCollectionAndReleasesTheConnection() = runBlocking {
        server.enqueue(eventResponse("data: first\n\ndata: second\n\n"))
        val client = SseClient(SseConfig(server.url("/bounded").toString()))

        val events = withTimeout(5_000) { client.connect().take(1).toList() }

        assertEquals(listOf(SseEvent("message", "first", "")), events)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun transportFailureRetriesOnlyTheConfiguredNumberOfTimes() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(eventResponse("data: recovered\n\n"))
        val states = CopyOnWriteArrayList<SseState>()
        val client = SseClient(SseConfig(server.url("/retry").toString(), maxRetry = 1, retryDelayMillis = 0), recorder(states))

        val events = withTimeout(5_000) { client.connect().toList() }

        assertEquals(listOf(SseEvent("message", "recovered", "")), events)
        assertTrue(states.contains(SseState.Reconnecting(1)))
        assertFalse(states.contains(SseState.Reconnecting(2)))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun callbackFailureIsDeliveredToTheCollector() = runBlocking {
        server.enqueue(eventResponse("data: payload\n\n"))
        val client = SseClient(SseConfig(server.url("/callback").toString()), object : SseCallback {
            override fun onStateChanged(state: SseState) {
                if (state == SseState.Connected) throw IllegalStateException("受控回调失败")
            }
        })
        try {
            withTimeout(5_000) { client.connect().toList() }
            fail("回调错误必须传播给收集者")
        } catch (failure: IllegalStateException) {
            assertEquals("受控回调失败", failure.message)
        }
    }

    @Test
    fun webSocketConfigurationHasExplicitUnitsButDoesNotCreateAClient() {
        val defaults = WebSocketConfig()
        assertEquals(10L, defaults.connectionConfig.connectTimeout)
        assertEquals(3L, defaults.connectionConfig.readTimeout)
        assertEquals(3L, defaults.connectionConfig.writeTimeout)
        assertEquals(5_000L, defaults.retryConfig.retryInterval)
        assertEquals(3, defaults.retryConfig.maxRetries)
        assertEquals(2.0, defaults.retryConfig.backoffMultiplier, 0.0)
        assertEquals(Int.MAX_VALUE, defaults.messageQueueCapacity)

        val configured = WebSocketConfig(
            WebSocketConfig.ConnectionConfig(5, 6, 7),
            WebSocketConfig.RetryConfig(100, 2, 1.5),
            16,
        )
        assertEquals(5L, configured.connectionConfig.connectTimeout)
        assertEquals(6L, configured.connectionConfig.readTimeout)
        assertEquals(7L, configured.connectionConfig.writeTimeout)
        assertEquals(100L, configured.retryConfig.retryInterval)
        assertEquals(2, configured.retryConfig.maxRetries)
        assertEquals(1.5, configured.retryConfig.backoffMultiplier, 0.0)
        assertEquals(16, configured.messageQueueCapacity)
    }

    private fun eventResponse(body: String): MockResponse =
        MockResponse().setHeader("Content-Type", "text/event-stream; charset=utf-8").setBody(body)

    private fun recorder(states: MutableList<SseState>): SseCallback = object : SseCallback {
        override fun onStateChanged(state: SseState) {
            states += state
        }
    }
}
