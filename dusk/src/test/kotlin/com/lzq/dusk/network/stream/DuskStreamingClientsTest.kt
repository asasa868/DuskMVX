/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:05
 * @version 2.0.0
 * @description: SSE 与 WebSocket 客户端行为测试
 *
 * 覆盖逐事件解析、取消传播、读取超时分类，以及 WebSocket 文本帧、二进制帧与关闭原因。
 */
package com.lzq.dusk.network.stream

import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkTimeoutException
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.BufferedSource
import okio.ForwardingSource
import okio.ByteString.Companion.toByteString
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class DuskStreamingClientsTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun okHttpClient(readTimeoutMillis: Long): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(readTimeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    private fun network(readTimeoutMillis: Long): DuskNetwork = DuskNetwork.builder()
        .withClient(okHttpClient(readTimeoutMillis))
        .build()

    private fun trackingNetwork(): Pair<DuskNetwork, TrackingCall> {
        val tracking = TrackingCall()
        val client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2_000, TimeUnit.MILLISECONDS)
            .addInterceptor { chain ->
                tracking.call = chain.call()
                val response = chain.proceed(chain.request())
                val original = response.body
                val trackedSource = object : ForwardingSource(original.source()) {
                    override fun close() {
                        tracking.bodyClosed = true
                        super.close()
                    }
                }
                val trackedBody = object : ResponseBody() {
                    private val source = trackedSource.buffer()

                    override fun contentType() = original.contentType()

                    override fun contentLength(): Long = original.contentLength()

                    override fun source(): BufferedSource = source
                }
                response.newBuilder()
                    .body(trackedBody)
                    .build()
            }
            .build()
        return DuskNetwork.builder().withClient(client).build() to tracking
    }

    private fun closedBaseUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port/"
    }

    private fun webSocketEcho(payload: String): MockResponse =
        MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(payload)
                webSocket.close(1000, "bye")
            }
        })

    @Test
    fun sseParsesIdEventAndMultiLineData() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("id: 1\nevent: tick\ndata: hello\ndata: world\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(1, events.size)
        assertEquals(DuskSseEvent(id = "1", event = "tick", data = "hello\nworld"), events.single())
    }

    @Test
    fun sseSupportsCrLfCommentsAndLastEventId() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(": keepalive\r\nid: 9\r\nevent: tick\r\ndata: one\r\ndata: two\r\n\r\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(listOf(DuskSseEvent(id = "9", event = "tick", data = "one\ntwo")), events)
    }

    @Test
    fun sseAcceptsLineAtExactByteLimit() = runBlocking {
        val value = "x".repeat(SSE_TEST_MAX_LINE_BYTES - 5)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data:$value\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(listOf(DuskSseEvent(data = value)), events)
    }

    @Test
    fun sseAcceptsAccumulatedDataAtExactByteLimit() = runBlocking {
        val fullValue = "x".repeat(SSE_TEST_MAX_LINE_BYTES - 5)
        val tailValue = "y".repeat(16)
        val body = buildString {
            repeat(4) {
                append("data:")
                append(fullValue)
                append('\n')
            }
            append("data:")
            append(tailValue)
            append("\n\n")
        }
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(body),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(1, events.size)
        assertEquals(SSE_TEST_MAX_EVENT_DATA_BYTES, events.single().data.toByteArray().size)
    }

    @Test
    fun sseAcceptsFieldValueAtExactByteLimit() = runBlocking {
        val id = "x".repeat(SSE_TEST_MAX_FIELD_BYTES)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("id: $id\ndata: ok\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(listOf(DuskSseEvent(id = id, data = "ok")), events)
    }

    @Test
    fun sseRejectsOverlongLineAfterClosingCallAndResponse() = runBlocking {
        val value = "x".repeat(SSE_TEST_MAX_LINE_BYTES - 4)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data:$value\n\n"),
        )
        val (network, tracking) = trackingNetwork()

        val error = runCatching {
            DuskSseClient(network).events(
                Request.Builder().url(server.url("/events")).build(),
            ).toList()
        }.exceptionOrNull()

        assertTrue("超限应抛出 IOException，实际 $error", error is IOException)
        assertEquals("dusk_error_sse_line_limit_exceeded", error?.message)
        assertNotNull("必须持有底层调用", tracking.call)
        assertTrue("超限后必须取消底层 Call", tracking.call?.isCanceled() == true)
        assertTrue("超限后必须关闭响应体", tracking.bodyClosed)
    }

    @Test
    fun sseCountsLineLimitByUtf8BytesInsteadOfCharacters() = runBlocking {
        val value = "数".repeat(SSE_TEST_MAX_LINE_BYTES / 3)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data:$value\n\n"),
        )

        val error = runCatching {
            DuskSseClient(network(2_000)).events(
                Request.Builder().url(server.url("/events")).build(),
            ).toList()
        }.exceptionOrNull()

        assertTrue("多字节字符应按 UTF-8 字节触发单行上限，实际 $error", error is IOException)
        assertEquals("dusk_error_sse_line_limit_exceeded", error?.message)
    }

    @Test
    fun sseRejectsAccumulatedDataOverLimitAndStopsRestoring() = runBlocking {
        val fullValue = "x".repeat(SSE_TEST_MAX_LINE_BYTES - 5)
        val body = buildString {
            append("data: before\n\n")
            repeat(4) {
                append("data:")
                append(fullValue)
                append('\n')
            }
            append("data:")
            append("x".repeat(17))
            append("\n\ndata: after\n\n")
        }
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(body),
        )
        val received = mutableListOf<DuskSseEvent>()

        val error = runCatching {
            DuskSseClient(network(2_000)).events(
                Request.Builder().url(server.url("/events")).build(),
            ).collect { received += it }
        }.exceptionOrNull()

        assertTrue("累积 data 超限应抛出 IOException，实际 $error", error is IOException)
        assertEquals("dusk_error_sse_event_data_limit_exceeded", error?.message)
        assertEquals("只能投递超限前已完成的事件", listOf(DuskSseEvent(data = "before")), received)
    }

    @Test
    fun sseRejectsOverlongFieldValue() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("event: " + "x".repeat(SSE_TEST_MAX_FIELD_BYTES + 1) + "\ndata: ok\n\n"),
        )

        val error = runCatching {
            DuskSseClient(network(2_000)).events(
                Request.Builder().url(server.url("/events")).build(),
            ).toList()
        }.exceptionOrNull()

        assertTrue("超长字段应抛出 IOException，实际 $error", error is IOException)
        assertEquals("dusk_error_sse_field_value_limit_exceeded", error?.message)
    }

    @Test
    fun sseRejectsOverlongFieldName() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("x".repeat(SSE_TEST_MAX_FIELD_BYTES + 1) + ": value\ndata: ok\n\n"),
        )

        val error = runCatching {
            DuskSseClient(network(2_000)).events(
                Request.Builder().url(server.url("/events")).build(),
            ).toList()
        }.exceptionOrNull()

        assertTrue("超长字段名应抛出 IOException，实际 $error", error is IOException)
        assertEquals("dusk_error_sse_field_name_limit_exceeded", error?.message)
    }

    @Test
    fun sseCancellationStopsReadingBeforeBodyCompletes() = runBlocking {
        val event = "data: " + "x".repeat(8) + "\n\n"
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(event.repeat(300))
                .throttleBody(16, 50, TimeUnit.MILLISECONDS),
        )

        val startedAt = System.nanoTime()
        val (network, tracking) = trackingNetwork()
        val events = DuskSseClient(network).events(
            Request.Builder().url(server.url("/events")).build(),
        ).take(1).toList()
        val elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000

        assertEquals(1, events.size)
        assertTrue("取消后应在首个事件后立即返回，实际耗时 $elapsedMillis ms", elapsedMillis < 4_000)
        assertTrue("取消后必须取消底层 Call", tracking.call?.isCanceled() == true)
        assertTrue("取消后必须关闭响应体", tracking.bodyClosed)
    }

    @Test
    fun sseReadTimeoutSurfacesAsNetworkTimeout() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val error = runCatching {
            DuskSseClient(network(150)).events(
                Request.Builder().url(server.url("/events")).build(),
            ).toList()
        }.exceptionOrNull()

        assertTrue("期望超时异常，实际 $error", error is DuskNetworkTimeoutException)
        assertEquals("dusk_error_sse_read_timed_out", (error as DuskNetworkTimeoutException).errorKey.value)
    }

    @Test
    fun webSocketDeliversTextBinaryAndCloseReason() = runBlocking {
        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                    webSocket.send("hello")
                    webSocket.send(byteArrayOf(1, 2, 3).toByteString())
                    webSocket.close(1000, "bye")
                }
            }),
        )

        val events = DuskWebSocketClient(network(2_000)).connect(
            Request.Builder().url(server.url("/ws")).build(),
        ).toList()

        assertTrue(events.first() is DuskWebSocketEvent.Opened)
        assertEquals(DuskWebSocketEvent.Text("hello"), events.filterIsInstance<DuskWebSocketEvent.Text>().single())
        val binary = events.filterIsInstance<DuskWebSocketEvent.Binary>().single()
        assertTrue(binary.bytes.contentEquals(byteArrayOf(1, 2, 3)))
        val closed = events.filterIsInstance<DuskWebSocketEvent.Closed>().single()
        assertEquals(1000, closed.code)
        assertEquals("bye", closed.reason)
    }

    @Test
    fun webSocketHandshakeTimeoutSurfacesAsFailureEvent() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val events = DuskWebSocketClient(network(150)).connect(
            Request.Builder().url(server.url("/ws")).build(),
        ).toList()

        assertTrue("期望失败事件，实际 $events", events.single() is DuskWebSocketEvent.Failure)
    }

    @Test
    fun sseUsesFailoverBackupWhenPrimaryIsDown() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: from-backup\n\n"),
        )
        val primary = closedBaseUrl()
        val network = DuskNetwork.builder()
            .baseUrl(primary)
            .withClient(okHttpClient(2_000))
            .failover(DuskFailoverPolicy(listOf(server.url("/").toString())))
            .build()

        val events = DuskSseClient(network).events(
            Request.Builder().url(primary + "events").build(),
        ).toList()

        assertEquals(listOf(DuskSseEvent(id = null, event = null, data = "from-backup")), events)
        assertEquals("/events", server.takeRequest().path)
    }

    @Test
    fun sseUsesDebugBaseUrlOverride() = runBlocking {
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("data: from-override\n\n"),
        )
        try {
            val network = DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(okHttpClient(2_000))
                .build()
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()

            val events = DuskSseClient(network).events(
                Request.Builder().url(server.url("/events")).build(),
            ).toList()

            assertEquals(listOf(DuskSseEvent(id = null, event = null, data = "from-override")), events)
            assertEquals("/events", overrideServer.takeRequest().path)
            assertEquals("覆盖生效时不得请求主地址", 0, server.requestCount)
        } finally {
            DuskNetworkDebugHooks.reset()
            overrideServer.shutdown()
        }
    }

    @Test
    fun sseKeepsLastEventIdAcrossEvents() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("id: 7\ndata: first\n\ndata: second\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(
            listOf(
                DuskSseEvent(id = "7", event = null, data = "first"),
                DuskSseEvent(id = "7", event = null, data = "second"),
            ),
            events,
        )
    }

    @Test
    fun sseClearsEventTypeWhenEventHasNoData() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("event: ping\n\ndata: hello\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(listOf(DuskSseEvent(id = null, event = null, data = "hello")), events)
    }

    @Test
    fun sseDispatchesEventWithEmptyDataLine() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("event: ping\ndata:\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(listOf(DuskSseEvent(id = null, event = "ping", data = "")), events)
    }

    @Test
    fun sseEmptyIdResetsLastEventId() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("id: 3\ndata: a\n\nid:\ndata: b\n\n"),
        )

        val events = DuskSseClient(network(2_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).toList()

        assertEquals(listOf("3", null), events.map { it.id })
        assertEquals(listOf("a", "b"), events.map { it.data })
    }

    @Test
    fun webSocketUsesFailoverBackupWhenPrimaryIsDown() = runBlocking {
        server.enqueue(webSocketEcho("backup-ws"))
        val primary = closedBaseUrl()
        val network = DuskNetwork.builder()
            .baseUrl(primary)
            .withClient(okHttpClient(2_000))
            .failover(DuskFailoverPolicy(listOf(server.url("/").toString())))
            .build()

        val events = DuskWebSocketClient(network).connect(
            Request.Builder().url(primary + "ws").build(),
        ).toList()

        assertTrue(events.first() is DuskWebSocketEvent.Opened)
        assertEquals(
            DuskWebSocketEvent.Text("backup-ws"),
            events.filterIsInstance<DuskWebSocketEvent.Text>().single(),
        )
        assertEquals("/ws", server.takeRequest().path)
    }

    @Test
    fun webSocketUsesDebugBaseUrlOverride() = runBlocking {
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(webSocketEcho("override-ws"))
        try {
            val network = DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(okHttpClient(2_000))
                .build()
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()

            val events = DuskWebSocketClient(network).connect(
                Request.Builder().url(server.url("/ws")).build(),
            ).toList()

            assertTrue(events.any { it is DuskWebSocketEvent.Text && it.text == "override-ws" })
            assertEquals("/ws", overrideServer.takeRequest().path)
            assertEquals("覆盖生效时不得握手主地址", 0, server.requestCount)
        } finally {
            DuskNetworkDebugHooks.reset()
            overrideServer.shutdown()
        }
    }

    @Test
    fun webSocketDeliversAllFramesToSlowCollectorWithoutDroppingClose() = runBlocking {
        val count = 160
        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    repeat(count) { index -> webSocket.send("frame-$index") }
                    webSocket.close(1000, "done")
                }
            }),
        )

        val events = DuskWebSocketClient(network(5_000)).connect(
            Request.Builder().url(server.url("/ws")).build(),
        ).onEach { event ->
            // 打开事件后故意延迟消费，让 160 帧超过 callbackFlow 默认缓冲，验证不会静默丢帧。
            if (event is DuskWebSocketEvent.Opened) delay(300)
        }.toList()

        val texts = events.filterIsInstance<DuskWebSocketEvent.Text>().map { it.text }
        assertEquals((0 until count).map { "frame-$it" }, texts)
        val closed = events.last() as DuskWebSocketEvent.Closed
        assertEquals(1000, closed.code)
        assertEquals("done", closed.reason)
    }

    private class TrackingCall {
        @Volatile
        var call: Call? = null

        @Volatile
        var bodyClosed: Boolean = false
    }

    private companion object {
        const val SSE_TEST_MAX_LINE_BYTES = 1024 * 1024
        const val SSE_TEST_MAX_EVENT_DATA_BYTES = 4 * 1024 * 1024
        const val SSE_TEST_MAX_FIELD_BYTES = 64 * 1024
    }
}
