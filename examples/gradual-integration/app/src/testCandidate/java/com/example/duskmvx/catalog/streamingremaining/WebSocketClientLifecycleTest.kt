package com.example.duskmvx.catalog.streamingremaining

import com.lzq.dawn.webSocket.WebSocketClient
import com.lzq.dawn.webSocket.WebSocketConfig
import com.lzq.dawn.webSocket.WebSocketStrategy

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date 2026/11/30 01:32:00
 * @version 1.0.0
 * @description 通过公开构造入口连接受控服务，验证事件、报文和关闭终态。
 */
class WebSocketClientLifecycleTest {
    private open class RecordingStrategy : WebSocketStrategy {
        lateinit var client: WebSocketClient
        val opened = LinkedBlockingQueue<Int>()
        val text = LinkedBlockingQueue<String>()
        val binary = LinkedBlockingQueue<ByteString>()
        val closed = LinkedBlockingQueue<Pair<Int, String>>()
        val failures = LinkedBlockingQueue<Pair<Throwable, Int?>>()
        override fun setWebSocketClient(webSocketClient: WebSocketClient) { client = webSocketClient }
        override suspend fun handleOpen(webSocket: WebSocket, response: Response) { opened.add(response.code) }
        override suspend fun handleMessage(webSocket: WebSocket, text: String) { this.text.add(text) }
        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) { binary.add(bytes) }
        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) { closed.add(code to reason) }
        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failures.add(t to response?.code) }
    }

    private fun noRetry() = WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0))

    @Test fun publicConstructorOpensAndExchangesTextAndBinaryWithTheServer() {
        val server = MockWebServer()
        val received = LinkedBlockingQueue<String>()
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("server text")
                webSocket.send("server bytes".encodeUtf8())
            }
            override fun onMessage(webSocket: WebSocket, text: String) { received.add(text) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
        }))
        server.start()
        val strategy = RecordingStrategy()
        val client = WebSocketClient(server.url("/socket").toString(), noRetry(), strategy)
        try {
            assertSame(client, strategy.client)
            assertEquals(101, strategy.opened.poll(5, TimeUnit.SECONDS))
            assertEquals("server text", strategy.text.poll(5, TimeUnit.SECONDS))
            assertEquals("server bytes".encodeUtf8(), strategy.binary.poll(5, TimeUnit.SECONDS))
            client.sendMessage("client text")
            assertEquals("client text", received.poll(5, TimeUnit.SECONDS))
            assertEquals("/socket", server.takeRequest(5, TimeUnit.SECONDS)?.path)
            assertTrue(strategy.failures.isEmpty())
        } finally { client.close(); server.shutdown() }
    }

    @Test fun remoteCloseCompletesTheHandshakeAndNotifiesTheStrategy() {
        val server = MockWebServer()
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.close(1000, "server done") }
        }))
        server.start()
        val strategy = RecordingStrategy()
        val client = WebSocketClient(server.url("/close").toString(), noRetry(), strategy)
        try {
            assertEquals(101, strategy.opened.poll(5, TimeUnit.SECONDS))
            assertEquals(1000 to "server done", strategy.closed.poll(5, TimeUnit.SECONDS))
            assertTrue(strategy.failures.isEmpty())
        } finally { client.close(); server.shutdown() }
    }

    @Test fun failedUpgradeReachesFailureCallbackWithoutConfiguredRetries() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(503).setBody("unavailable"))
        server.start()
        val strategy = RecordingStrategy()
        val client = WebSocketClient(server.url("/failure").toString(), noRetry(), strategy)
        try {
            val failure = strategy.failures.poll(5, TimeUnit.SECONDS)
            assertEquals(503, failure?.second)
            assertTrue(failure?.first?.message.orEmpty().contains("503"))
            assertEquals(1, server.requestCount)
            assertTrue(strategy.opened.isEmpty())
        } finally { client.close(); server.shutdown() }
    }

    @Test fun failureCallbackCanClosePermanentlyBeforeAZeroDelayRetry() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(503).setBody("unavailable"))
        server.enqueue(MockResponse().setResponseCode(503).setBody("must not reconnect"))
        server.start()
        val strategy = object : RecordingStrategy() {
            override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                client.close()
                super.handleFailure(webSocket, t, response)
            }
        }
        val config = WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(retryInterval = 0, maxRetries = 3))
        val client = WebSocketClient(server.url("/close-on-failure").toString(), config, strategy)
        try {
            assertEquals(503, strategy.failures.poll(5, TimeUnit.SECONDS)?.second)
            assertEquals("/close-on-failure", server.takeRequest(5, TimeUnit.SECONDS)?.path)
            assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
            client.close()
            client.sendMessage("关闭后丢弃")
            assertEquals(1, server.requestCount)
        } finally { client.close(); server.shutdown() }
    }

    @Test fun strategyRegistrationCanCloseBeforeTheFirstConnectionIsCreated() {
        val server = MockWebServer()
        server.start()
        val strategy = object : RecordingStrategy() {
            override fun setWebSocketClient(webSocketClient: WebSocketClient) {
                super.setWebSocketClient(webSocketClient)
                webSocketClient.close()
            }
        }
        val client = WebSocketClient(server.url("/must-not-connect").toString(), strategy = strategy)
        try {
            assertSame(client, strategy.client)
            assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
            assertEquals(0, server.requestCount)
            assertTrue(strategy.opened.isEmpty())
            assertTrue(strategy.failures.isEmpty())
        } finally { client.close(); server.shutdown() }
    }

    @Test fun openCallbackCanSendAuthenticationAndSuspendUntilTheReplyArrives() {
        val server = MockWebServer()
        val received = LinkedBlockingQueue<String>()
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                received.add(text)
                webSocket.send("authenticated")
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
        }))
        server.start()
        val reply = CompletableDeferred<String>()
        val authenticated = LinkedBlockingQueue<String>()
        val strategy = object : RecordingStrategy() {
            override suspend fun handleOpen(webSocket: WebSocket, response: Response) {
                client.sendMessage("authenticate:test-user")
                authenticated.add(withTimeout(5_000) { reply.await() })
                super.handleOpen(webSocket, response)
            }
            override suspend fun handleMessage(webSocket: WebSocket, text: String) {
                reply.complete(text)
                super.handleMessage(webSocket, text)
            }
        }
        val client = WebSocketClient(server.url("/authenticate").toString(), noRetry(), strategy)
        try {
            assertEquals("authenticate:test-user", received.poll(5, TimeUnit.SECONDS))
            assertEquals("authenticated", authenticated.poll(5, TimeUnit.SECONDS))
            assertEquals(101, strategy.opened.poll(5, TimeUnit.SECONDS))
            assertEquals("authenticated", strategy.text.poll(5, TimeUnit.SECONDS))
            assertTrue(strategy.failures.isEmpty())
        } finally { client.close(); server.shutdown() }
    }
}

