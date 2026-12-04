package com.lzq.dawn.webSocket

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.ByteString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 验证借用连接的升级认证、正常握手、有界取消和宿主资源保留。 */
class BorrowedWebSocketClientTest {
    private val server = MockWebServer()
    private val health = MockWebServer()
    private val intercepted = LinkedBlockingQueue<String>()
    private val clients = mutableListOf<WebSocketClient>()
    private val peers = java.util.concurrent.CopyOnWriteArrayList<WebSocket>()
    private val host = OkHttpClient.Builder().retryOnConnectionFailure(false)
        .readTimeout(0, TimeUnit.MILLISECONDS).callTimeout(0, TimeUnit.MILLISECONDS)
        .addInterceptor { chain ->
            intercepted.add(chain.request().url.encodedPath)
            chain.proceed(chain.request().newBuilder().header("Authorization", "host").build())
        }.build()

    @Before fun start() {
        server.start(); health.start()
        health.enqueue(MockResponse().setBody("seed"))
        host.newCall(Request.Builder().url(health.url("/seed")).build()).execute().use { it.body.string() }
        intercepted.clear()
    }

    @After fun stop() {
        clients.forEach { it.close() }
        // 无应答夹具在全部断言结束后才释放服务端关闭等待，不能调用其取消入口。
        peers.forEach { it.close(1000, "fixture cleanup") }
        host.dispatcher.cancelAll()
        try { server.shutdown(); health.shutdown() } finally {
            host.connectionPool.evictAll()
            host.dispatcher.executorService.shutdown()
            assertTrue(host.dispatcher.executorService.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test(timeout = 15000) fun protectedUpgradeUsesHostAndGracefulClosePreservesIdleHttpConnection() {
        val closed = CountDownLatch(1)
        val messages = LinkedBlockingQueue<String>()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.getHeader("Authorization") != "host") MockResponse().setResponseCode(401)
                else MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) { messages.add(text) }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.countDown() }
                })
        }
        val strategy = Events()
        val client = socket(strategy, WebSocketConfig(
            connectionConfig = WebSocketConfig.ConnectionConfig(-1, -1, -1), messageQueueCapacity = 1))
        assertEquals(101, strategy.opened.poll(5, TimeUnit.SECONDS))
        assertEquals("host", server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization"))
        assertEquals("/socket", intercepted.poll(5, TimeUnit.SECONDS))
        client.sendMessage("before")
        assertEquals("before", messages.poll(5, TimeUnit.SECONDS))

        client.close(); client.close(); client.sendMessage("after")

        assertTrue(closed.await(5, TimeUnit.SECONDS))
        assertNull(messages.poll(300, TimeUnit.MILLISECONDS))
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        assertHostUsable()
    }

    @Test(timeout = 15000) fun unresponsivePeerIsCancelledAtFirstCloseDeadlineDespiteRepeatedClose() {
        val closeFrame = CountDownLatch(1)
        val failed = CountDownLatch(1)
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { peers.add(webSocket) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { closeFrame.countDown() }
        }))
        val strategy = Events()
        // 对端收到关闭帧后不再读帧，取消终态应从真实客户端传输监听器取证。
        val observingHost = object : OkHttpClient() {
            override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket =
                host.newWebSocket(request, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) { listener.onOpen(webSocket, response) }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { listener.onClosing(webSocket, code, reason) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { listener.onClosed(webSocket, code, reason) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        failed.countDown()
                        listener.onFailure(webSocket, t, response)
                    }
                })
        }
        val client = WebSocketClient.withClient(server.url("/socket").toString(), observingHost, strategy = strategy)
            .also { clients.add(it) }
        assertEquals(101, strategy.opened.poll(5, TimeUnit.SECONDS))
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))

        val start = System.nanoTime()
        client.close()
        assertTrue(closeFrame.await(2, TimeUnit.SECONDS))
        assertFalse(failed.await(2500, TimeUnit.MILLISECONDS))
        client.close()
        assertTrue("首次关闭后必须在有界时间内强制取消", failed.await(4, TimeUnit.SECONDS))
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        assertTrue("宽限期毫秒数：$elapsed", elapsed in 4500..6500)
        client.close(); client.sendMessage("ignored")
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        assertTrue(strategy.failures.isEmpty())
        assertHostUsable()
    }

    @Test(timeout = 15000) fun closingAfterUpgradeFailureCancelsScheduledReconnect() {
        server.enqueue(MockResponse().setResponseCode(503))
        val strategy = Events()
        val client = socket(strategy, WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(500, 3)))
        assertEquals(503, strategy.failures.poll(5, TimeUnit.SECONDS))
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        client.close()
        assertNull(server.takeRequest(1000, TimeUnit.MILLISECONDS))
        assertHostUsable()
    }

    @Test(timeout = 15000) fun borrowedClientRetainsFrameworkReconnectBudget() {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        val strategy = Events()
        val client = socket(strategy, WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(10, 2, 1.0)))
        repeat(3) { assertEquals(503, strategy.failures.poll(5, TimeUnit.SECONDS)) }
        repeat(3) { assertNotNull(server.takeRequest(5, TimeUnit.SECONDS)) }
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        client.close()
        assertHostUsable()
    }

    @Test(timeout = 15000) fun oldConstructorStillFailsProtectedUpgradeWithoutHostAuthentication() {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(
                if (request.getHeader("Authorization") == "host") 500 else 401)
        }
        val strategy = Events()
        val client = WebSocketClient(server.url("/old").toString(),
            WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(maxRetries = 0)), strategy).also { clients.add(it) }
        assertEquals(401, strategy.failures.poll(5, TimeUnit.SECONDS))
        assertNull(server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization"))
        assertTrue(intercepted.isEmpty())
        client.close()
        assertHostUsable()
    }

    @Test(timeout = 5000) fun unopenedSocketAndLateOpenAreCancelledOnTheExactBorrowedClient() {
        val fake = FakeHost()
        val strategy = Events()
        val client = WebSocketClient.withClient("http://localhost/socket", fake, strategy = strategy)
        client.close(); client.close()
        assertEquals(1, fake.socket.cancels.get())
        assertEquals(0, fake.socket.closes.get())
        fake.listener.onOpen(fake.socket, response())
        assertEquals(2, fake.socket.cancels.get())
        assertNull(strategy.opened.poll(100, TimeUnit.MILLISECONDS))
        assertEquals(1, fake.connections.get())
        assertHostUsable()
    }

    @Test(timeout = 5000) fun rejectedCloseRequestCancelsImmediately() {
        val fake = FakeHost()
        val strategy = Events()
        val client = WebSocketClient.withClient("http://localhost/socket", fake, strategy = strategy)
        fake.listener.onOpen(fake.socket, response())
        assertEquals(101, strategy.opened.poll(2, TimeUnit.SECONDS))
        client.close(); client.close()
        assertEquals(1, fake.socket.closes.get())
        assertEquals(1, fake.socket.cancels.get())
    }

    @Test(timeout = 10000) fun terminalCallbacksRevokeGraceTimersOutsideCancelledMessageScope() {
        val closed = FakeHost()
        val failed = FakeHost()
        for (fake in listOf(closed, failed)) {
            fake.socket.acceptClose = true
            val client = WebSocketClient.withClient("http://localhost/socket", fake)
            fake.listener.onOpen(fake.socket, response())
            client.close()
        }
        closed.listener.onClosed(closed.socket, 1000, "done")
        failed.listener.onFailure(failed.socket, IOException("ended"), null)
        Thread.sleep(5200)
        assertEquals(0, closed.socket.cancels.get())
        assertEquals(0, failed.socket.cancels.get())
    }

    private fun socket(strategy: Events, config: WebSocketConfig = WebSocketConfig()): WebSocketClient =
        WebSocketClient.withClient(server.url("/socket").toString(), host, config, strategy).also { clients.add(it) }

    private fun assertHostUsable() = runBlocking {
        assertFalse(host.dispatcher.executorService.isShutdown)
        assertTrue(host.connectionPool.idleConnectionCount() > 0)
        health.enqueue(MockResponse().setBody("healthy"))
        val result = CompletableDeferred<String>()
        host.newCall(Request.Builder().url(health.url("/health")).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { result.completeExceptionally(e) }
            override fun onResponse(call: Call, response: Response) {
                val body = response.use { it.body.string() }; result.complete(body)
            }
        })
        assertEquals("healthy", withTimeout(5000) { result.await() })
        assertEquals(0, host.readTimeoutMillis)
    }

    private class Events : WebSocketStrategy {
        val opened = LinkedBlockingQueue<Int>()
        val failures = LinkedBlockingQueue<Int>()
        override fun setWebSocketClient(webSocketClient: WebSocketClient) = Unit
        override suspend fun handleOpen(webSocket: WebSocket, response: Response) { opened.add(response.code) }
        override suspend fun handleMessage(webSocket: WebSocket, text: String) = Unit
        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) = Unit
        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) = Unit
        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failures.add(response?.code ?: -1) }
    }

    private class FakeHost : OkHttpClient() {
        val socket = FakeSocket()
        val connections = AtomicInteger()
        lateinit var listener: WebSocketListener
        override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
            connections.incrementAndGet(); this.listener = listener; return socket
        }
    }

    private class FakeSocket : WebSocket {
        val cancels = AtomicInteger()
        val closes = AtomicInteger()
        var acceptClose = false
        override fun request() = Request.Builder().url("http://localhost/socket").build()
        override fun queueSize() = 0L
        override fun send(text: String) = true
        override fun send(bytes: ByteString) = true
        override fun close(code: Int, reason: String?): Boolean { closes.incrementAndGet(); return acceptClose }
        override fun cancel() { cancels.incrementAndGet() }
    }

    private fun response() = Response.Builder().request(Request.Builder().url("http://localhost/socket").build())
        .protocol(Protocol.HTTP_1_1).code(101).message("Switching Protocols").build()
}
