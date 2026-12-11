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

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkTimeoutException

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

    private fun network(readTimeoutMillis: Long): DuskNetwork = DuskNetwork.builder()
        .withClient(
            OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(readTimeoutMillis, TimeUnit.MILLISECONDS)
                .build(),
        )
        .build()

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
    fun sseCancellationStopsReadingBeforeBodyCompletes() = runBlocking {
        val event = "data: " + "x".repeat(8) + "\n\n"
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(event.repeat(300))
                .throttleBody(16, 50, TimeUnit.MILLISECONDS),
        )

        val startedAt = System.nanoTime()
        val events = DuskSseClient(network(5_000)).events(
            Request.Builder().url(server.url("/events")).build(),
        ).take(1).toList()
        val elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000

        assertEquals(1, events.size)
        assertTrue("取消后应在首个事件后立即返回，实际耗时 $elapsedMillis ms", elapsedMillis < 4_000)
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
}
