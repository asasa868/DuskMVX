package com.example.duskmvx.gradual

import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.sseClient.SseClient
import com.lzq.dawn.sseClient.SseConfig
import com.lzq.dawn.webSocket.WebSocketClient
import com.lzq.dawn.webSocket.WebSocketConfig
import com.lzq.dawn.webSocket.WebSocketStrategy
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.ByteString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 用真实回环传输验证新增借用工厂，并保留旧构造器的认证边界对照。 */
class HostNetworkReuseTest {
    private lateinit var server: MockWebServer
    private lateinit var host: OkHttpClient
    private val token = AtomicReference("host-token-1")
    private val intercepted = LinkedBlockingQueue<String>()
    private val dawnSockets = mutableListOf<WebSocketClient>()
    private val hostSockets = mutableListOf<WebSocket>()

    @Before
    fun startControlledServerAndHost() {
        server = MockWebServer()
        server.start()
        host = OkHttpClient.Builder()
            .dispatcher(Dispatcher())
            .connectionPool(ConnectionPool())
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                intercepted.add(chain.request().url.encodedPath)
                chain.proceed(chain.request().newBuilder()
                    .header("Authorization", "Bearer ${token.get()}").build())
            }.build()
        server.enqueue(MockResponse().setBody("seed"))
        assertEquals("seed", hostGet("/seed"))
        request("/seed", token.get())
        intercepted.clear()
        assertTrue(host.connectionPool.idleConnectionCount() > 0)
    }

    @After
    fun releaseOnlyResourcesOwnedByTheConsumer() {
        try {
            dawnSockets.forEach { it.close() }
            hostSockets.forEach { it.cancel() }
            host.dispatcher.cancelAll()
            server.shutdown()
        } finally {
            host.connectionPool.evictAll()
            host.dispatcher.executorService.shutdown()
            assertTrue(host.dispatcher.executorService.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test(timeout = 15000)
    fun dawnHttpBorrowsHostAuthenticationAndKeepsItsIdleConnectionUsable() {
        server.enqueue(MockResponse().setBody("host-before"))
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json")
            .setBody("{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":7,\"title\":\"shared\"}}"))
        assertEquals("host-before", hostGet("/before"))
        token.set("host-token-2")

        val service = HostNetworkReuseExample(server.url("/").toString(), host).getApiService()
        val result = service.read().execute().body()

        assertTrue(result is DawnHttpResult.Success)
        assertEquals(NetworkExampleItem(7, "shared"), (result as DawnHttpResult.Success).data)
        val before = request("/before", "host-token-1")
        assertEquals(before.sequenceNumber + 1, request("/http", "host-token-2").sequenceNumber)
        assertEquals(listOf("/before", "/http"), intercepted.toList())
        assertTrue(host.connectionPool.idleConnectionCount() > 0)
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun hostNativeControlAuthenticatesHttpSseAndWebSocketWithSharedResources() {
        val streamClient = host.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build()
        assertSame(host.dispatcher, streamClient.dispatcher)
        assertSame(host.connectionPool, streamClient.connectionPool)
        server.enqueue(MockResponse().setBody("host"))
        server.enqueue(events("data: control\n\n"))
        val closed = CountDownLatch(1)
        server.enqueue(upgrade(closed))

        assertEquals("host", hostGet("/http-control"))
        streamClient.newCall(Request.Builder().url(server.url("/sse-control")).build())
            .execute().use { assertEquals("data: control\n\n", it.body.string()) }
        val opened = CountDownLatch(1)
        val socket = streamClient.newWebSocket(Request.Builder().url(server.url("/ws-control")).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) { opened.countDown() }
            })
        hostSockets.add(socket)
        assertTrue(opened.await(5, TimeUnit.SECONDS))
        assertTrue(socket.close(1000, "consumer complete"))
        assertTrue(closed.await(5, TimeUnit.SECONDS))

        listOf("/http-control", "/sse-control", "/ws-control").forEach { request(it, token.get()) }
        assertEquals(listOf("/http-control", "/sse-control", "/ws-control"), intercepted.toList())
        assertHostStillUsable(expectIdleConnection = false)
    }

    @Test(timeout = 15000)
    fun dawnSseHeaderRecipeCompletesAtEofWithoutRunningTheHostInterceptor() = runBlocking {
        server.enqueue(events("id: 1\ndata: item\n\n"))
        val client = SseClient(SseConfig(server.url("/sse-eof").toString(),
            headers = mapOf("Authorization" to "Bearer ${token.get()}"), maxRetry = 2, retryDelayMillis = 20))

        val received = withTimeout(5000) { client.connect().toList() }

        assertEquals(listOf("item"), received.map { it.data })
        request("/sse-eof", token.get())
        assertTrue(intercepted.isEmpty())
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun oldSseConstructorWithoutHeaderCannotUseTheHostsAuthentication() = runBlocking {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path == "/health") MockResponse().setBody("healthy")
                else if (request.getHeader("Authorization") == "Bearer ${token.get()}") events("data: allowed\n\n")
                else MockResponse().setResponseCode(401)
        }

        val failure = sseFailure(SseConfig(server.url("/sse-protected").toString(), maxRetry = 2, retryDelayMillis = 20))

        assertTrue(failure.message.orEmpty().contains("HTTP 401"))
        request("/sse-protected", null)
        assertTrue(intercepted.isEmpty())
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertHostStillUsable(enqueueResponse = false)
    }

    @Test(timeout = 15000)
    fun dawnSseRejects401And503WithoutParsingEventsOrRetrying() = runBlocking {
        for (code in listOf(401, 503)) {
            server.enqueue(events("data: must-not-be-delivered\n\n").setResponseCode(code))

            val failure = sseFailure(SseConfig(server.url("/sse-$code").toString(),
                headers = mapOf("Authorization" to "Bearer ${token.get()}"), maxRetry = 2, retryDelayMillis = 20))

            assertTrue(failure.message.orEmpty().contains("HTTP $code"))
            request("/sse-$code", token.get())
            assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        }
        assertTrue(intercepted.isEmpty())
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun dawnSseRetriesAnInterruptedBodyOnlyWithinTheConfiguredBudget() = runBlocking {
        // 正文没有事件结束空行，截断位置变化也不能形成完整事件。
        repeat(2) {
            server.enqueue(events("data: " + "x".repeat(4096))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        }

        sseFailure(SseConfig(server.url("/sse-broken").toString(),
            headers = mapOf("Authorization" to "Bearer ${token.get()}"), maxRetry = 1, retryDelayMillis = 20))

        // 仅验证该固定正文中断场景，不将次数推广到未来借用模式的两层重试。
        repeat(2) { request("/sse-broken", token.get()) }
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertTrue(intercepted.isEmpty())
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun cancelingDawnSseStopsAPendingCallAndLeavesHostAsyncRequestsWorking() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val job = launch {
            SseClient(SseConfig(server.url("/sse-cancel").toString(), maxRetry = 2, retryDelayMillis = 20))
                .connect().collect()
        }
        // 等到服务端真正接收请求后取消，避免只测试尚未启动的协程。
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { request("/sse-cancel", null) }

        withTimeout(5000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertTrue(intercepted.isEmpty())
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun cancelingDawnSseAfterTheFirstEventStopsReadingWithoutRetrying() = runBlocking {
        val firstFrame = "data: first\n\n"
        server.enqueue(events(firstFrame + "data: " + "x".repeat(4096) + "\n\n")
            .throttleBody(firstFrame.length.toLong(), 1, TimeUnit.SECONDS))
        val firstEvent = CompletableDeferred<String>()
        val job = launch {
            SseClient(SseConfig(server.url("/sse-cancel-reading").toString(),
                maxRetry = 2, retryDelayMillis = 20)).connect().collect { firstEvent.complete(it.data) }
        }
        assertEquals("first", withTimeout(5000) { firstEvent.await() })
        request("/sse-cancel-reading", null)

        withTimeout(5000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertTrue(intercepted.isEmpty())
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun oldWebSocketConstructorCannotAuthenticateWithTheHostInterceptor() {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/health" -> MockResponse().setBody("healthy")
                request.getHeader("Authorization") == "Bearer ${token.get()}" -> upgrade(CountDownLatch(1))
                else -> MockResponse().setResponseCode(401)
            }
        }
        val strategy = SocketEvents()
        val client = dawnSocket("/ws-protected", strategy, maxRetries = 0)

        val failureCode = strategy.failures.poll(5, TimeUnit.SECONDS)

        assertEquals(401, failureCode)
        request("/ws-protected", null)
        assertTrue(intercepted.isEmpty())
        client.close()
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertHostStillUsable(enqueueResponse = false)
    }

    @Test(timeout = 15000)
    fun closingDawnWebSocketCompletesHandshakeAndDoesNotReconnect() {
        val closed = CountDownLatch(1)
        val messages = LinkedBlockingQueue<String>()
        server.enqueue(upgrade(closed, messages))
        val strategy = SocketEvents()
        val client = dawnSocket("/ws-open", strategy)
        assertTrue(strategy.opened.await(5, TimeUnit.SECONDS))
        request("/ws-open", null)
        client.sendMessage("before close")
        assertEquals("before close", messages.poll(5, TimeUnit.SECONDS))

        client.close()
        client.close()
        client.sendMessage("after close")

        assertTrue(closed.await(5, TimeUnit.SECONDS))
        assertNull("关闭后发送不得到达原连接", messages.poll(300, TimeUnit.MILLISECONDS))
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        assertTrue(intercepted.isEmpty())
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun closingDawnWebSocketAfterFailurePreventsReconnection() {
        server.enqueue(MockResponse().setResponseCode(503))
        val strategy = SocketEvents()
        // 失败已经真实发生；随后关闭，观察超过重试间隔的窗口内没有新请求。
        val client = dawnSocket("/ws-retry", strategy, retryInterval = 250)
        assertEquals(503, strategy.failures.poll(5, TimeUnit.SECONDS))
        request("/ws-retry", null)

        client.close()

        assertNull(server.takeRequest(750, TimeUnit.MILLISECONDS))
        assertHostStillUsable()
    }

    @Test(timeout = 15000)
    fun borrowedSseAuthenticatesProtectedEndpointAndRotatesHostToken() = runBlocking {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/health" -> MockResponse().setBody("healthy")
                request.getHeader("Authorization") == "Bearer " + token.get() -> events("data: allowed\n\n")
                else -> MockResponse().setResponseCode(401)
            }
        }
        val stream = HostNetworkReuseExample(server.url("/").toString(), host)
            .events(server.url("/sse-protected").toString())
        repeat(2) { index ->
            token.set("borrowed-token-$index")
            assertEquals(listOf("allowed"), withTimeout(5000) { stream.connect().toList() }.map { it.data })
            request("/sse-protected", token.get())
        }
        assertEquals(listOf("/sse-protected", "/sse-protected"), intercepted.toList())
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertHostStillUsable(enqueueResponse = false)
    }

    @Test(timeout = 15000)
    fun borrowedWebSocketAuthenticatesProtectedUpgradeAndPreservesHostAfterClose() {
        val closed = CountDownLatch(1)
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/health" -> MockResponse().setBody("healthy")
                request.path == "/before" -> MockResponse().setBody("idle")
                request.getHeader("Authorization") == "Bearer " + token.get() -> upgrade(closed)
                else -> MockResponse().setResponseCode(401)
            }
        }
        val strategy = SocketEvents()
        val client = HostNetworkReuseExample(server.url("/").toString(), host)
            .socket(server.url("/ws-protected").toString(), strategy).also { dawnSockets.add(it) }
        assertTrue(strategy.opened.await(5, TimeUnit.SECONDS))
        request("/ws-protected", token.get())
        assertEquals(listOf("/ws-protected"), intercepted.toList())
        // 升级占用原连接，另建宿主空闲连接后验证关闭不清空共享池。
        assertEquals("idle", hostGet("/before"))
        request("/before", token.get())

        client.close(); client.close(); client.sendMessage("ignored")

        assertTrue(closed.await(5, TimeUnit.SECONDS))
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        assertHostStillUsable(enqueueResponse = false)
    }

    private fun events(body: String): MockResponse = MockResponse()
        .setHeader("Content-Type", "text/event-stream").setBody(body)

    private fun upgrade(
        closed: CountDownLatch, messages: LinkedBlockingQueue<String>? = null,
    ): MockResponse = MockResponse()
        .withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) { messages?.add(text) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.countDown() }
        })

    private fun request(path: String, expectedToken: String?): RecordedRequest {
        val request = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "受控服务未收到请求" }
        assertEquals(path, request.path)
        assertEquals(expectedToken?.let { "Bearer $it" }, request.getHeader("Authorization"))
        return request
    }

    private fun hostGet(path: String): String = host.newCall(Request.Builder().url(server.url(path)).build())
        .execute().use { assertTrue(it.isSuccessful); it.body.string() }

    private suspend fun sseFailure(config: SseConfig): IOException {
        try {
            withTimeout(5000) { SseClient(config).connect().collect { fail("错误响应或未完成事件不能作为数据派发") } }
        } catch (expected: IOException) {
            return expected
        }
        throw AssertionError("事件流应通过异常结束")
    }

    private fun dawnSocket(
        path: String, strategy: SocketEvents, maxRetries: Int = 2, retryInterval: Long = 30,
    ): WebSocketClient = WebSocketClient(server.url(path).toString(),
        WebSocketConfig(retryConfig = WebSocketConfig.RetryConfig(
            maxRetries = maxRetries, retryInterval = retryInterval, backoffMultiplier = 1.0)), strategy)
        .also { dawnSockets.add(it) }

    private fun assertHostStillUsable(
        enqueueResponse: Boolean = true, expectIdleConnection: Boolean = true,
    ) = runBlocking {
        assertFalse(host.dispatcher.executorService.isShutdown)
        if (expectIdleConnection) assertTrue(host.connectionPool.idleConnectionCount() > 0)
        // 同步调用不会用到调度线程池，额外发异步请求以验证线程池仍能执行任务。
        if (enqueueResponse) server.enqueue(MockResponse().setBody("healthy"))
        val body = CompletableDeferred<String>()
        host.newCall(Request.Builder().url(server.url("/health")).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { body.completeExceptionally(e) }
            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.use { it.body.string() }
                body.complete(responseBody)
            }
        })
        assertEquals("healthy", withTimeout(5000) { body.await() })
        request("/health", token.get())
        assertFalse(host.dispatcher.executorService.isShutdown)
        // 异步回调结束后连接归还可能稍有延后，保留断言并有界等待。
        withTimeout(5000) {
            while (host.connectionPool.idleConnectionCount() == 0) kotlinx.coroutines.delay(10)
        }
        assertTrue(host.connectionPool.idleConnectionCount() > 0)
    }

    private class SocketEvents : WebSocketStrategy {
        val opened = CountDownLatch(1)
        val failures = LinkedBlockingQueue<Int>()
        override fun setWebSocketClient(webSocketClient: WebSocketClient) = Unit
        override suspend fun handleOpen(webSocket: WebSocket, response: Response) { opened.countDown() }
        override suspend fun handleMessage(webSocket: WebSocket, text: String) = Unit
        override suspend fun handleMessageBytes(webSocket: WebSocket, bytes: ByteString) = Unit
        override suspend fun handleClosing(webSocket: WebSocket, code: Int, reason: String) = Unit
        override suspend fun handleFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            failures.add(response?.code ?: -1)
        }
    }
}
