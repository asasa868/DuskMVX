package com.lzq.dawn.sseClient

import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 通过真实事件流验证宿主认证、收集隔离及资源所有权。 */
class BorrowedSseClientTest {
    private val server = MockWebServer()
    private val health = MockWebServer()
    private val token = AtomicReference("one")
    private val intercepted = LinkedBlockingQueue<String>()
    private val host = OkHttpClient.Builder()
        .retryOnConnectionFailure(false)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .addInterceptor { chain ->
            intercepted.add(chain.request().url.encodedPath)
            chain.proceed(chain.request().newBuilder().header("Authorization", token.get()).build())
        }.build()

    @Before fun start() {
        server.start()
        health.start()
        health.enqueue(MockResponse().setBody("seed"))
        host.newCall(Request.Builder().url(health.url("/seed")).build()).execute().use { it.body.string() }
        intercepted.clear()
    }

    @After fun stop() {
        host.dispatcher.cancelAll()
        try { server.shutdown(); health.shutdown() } finally {
            host.connectionPool.evictAll()
            host.dispatcher.executorService.shutdown()
            assertTrue(host.dispatcher.executorService.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    @Test(timeout = 15000) fun hostAuthenticationRotatesBetweenCollectionsAndHeadersRemainApplied() = runBlocking {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.getHeader("Authorization") == token.get()) events("data: allowed\n\n")
                else MockResponse().setResponseCode(401)
        }
        val states = mutableListOf<SseState>()
        var callCount = 0
        val exactHost = object : OkHttpClient() {
            override fun newCall(request: Request): Call {
                callCount++
                return host.newCall(request)
            }
        }
        val stream = SseClient.withClient(
            SseConfig(server.url("/events").toString(), headers = mapOf("X-Consumer" to "kept")),
            exactHost, object : SseCallback { override fun onStateChanged(state: SseState) { states.add(state) } },
        )

        repeat(2) { index ->
            token.set("rotated-$index")
            assertEquals(listOf("allowed"), withTimeout(5000) { stream.connect().toList() }.map { it.data })
            val request = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals(token.get(), request.getHeader("Authorization"))
            assertEquals("kept", request.getHeader("X-Consumer"))
            assertEquals("/events", intercepted.poll(5, TimeUnit.SECONDS))
        }
        assertEquals(2, states.count { it == SseState.Connected })
        assertEquals(2, callCount)
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertHostUsable()
    }

    @Test(timeout = 15000) fun errorStatusOrMediaTypeTerminatesWithoutDispatchOrRetry() = runBlocking {
        for ((code, media) in listOf(401 to "text/event-stream", 503 to "text/event-stream", 200 to "application/json")) {
            server.enqueue(events("data: forbidden\n\n").setResponseCode(code).setHeader("Content-Type", media))
            failure(SseClient.withClient(SseConfig(server.url("/invalid").toString(), maxRetry = 2, retryDelayMillis = 10), host))
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            assertEquals("/invalid", intercepted.poll(5, TimeUnit.SECONDS))
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
        }
        assertHostUsable()
    }

    @Test(timeout = 15000) fun interruptedBodyRetriesOnlyWithinFrameworkBudget() = runBlocking {
        repeat(2) { server.enqueue(events("data: " + "x".repeat(4096)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)) }
        failure(SseClient.withClient(SseConfig(server.url("/broken").toString(), maxRetry = 1, retryDelayMillis = 10), host))
        repeat(2) { assertNotNull(server.takeRequest(5, TimeUnit.SECONDS)); assertEquals("/broken", intercepted.poll(5, TimeUnit.SECONDS)) }
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertHostUsable()
    }

    @Test(timeout = 15000) fun cancellationStopsOnlyItsCallAndOtherCollectorCompletes() = runBlocking {
        val frame = "data: first\n\n"
        server.enqueue(events(frame + "data: " + "x".repeat(4096)).throttleBody(frame.length.toLong(), 1, TimeUnit.SECONDS))
        server.enqueue(events("data: second\n\n").setBodyDelay(1, TimeUnit.SECONDS))
        val first = CompletableDeferred<Unit>()
        val stream = SseClient.withClient(SseConfig(server.url("/parallel").toString(), retryDelayMillis = 10), host)
        val collection = launch { stream.connect().collect { first.complete(Unit) } }
        withTimeout(5000) { first.await() }
        val other = async { stream.connect().toList() }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            repeat(2) { assertNotNull(server.takeRequest(5, TimeUnit.SECONDS)) }
        }
        withTimeout(5000) { collection.cancelAndJoin() }
        assertEquals(listOf("second"), withTimeout(5000) { other.await() }.map { it.data })
        assertNull(server.takeRequest(200, TimeUnit.MILLISECONDS))
        assertTrue(collection.isCancelled)
        assertHostUsable()
    }

    @Test(timeout = 15000) fun oldConstructorStillCannotUseHostAuthentication() = runBlocking {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest) = if (request.getHeader("Authorization") == token.get())
                events("data: allowed\n\n") else MockResponse().setResponseCode(401)
        }
        val error = failure(SseClient(SseConfig(server.url("/protected").toString(), maxRetry = 0)))
        assertTrue(error.message.orEmpty().contains("401"))
        assertNull(server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization"))
        assertTrue(intercepted.isEmpty())
        assertHostUsable()
    }

    private suspend fun failure(stream: SseClient): IOException {
        try { withTimeout(5000) { stream.connect().collect { fail("错误或不完整事件不得派发") } } }
        catch (expected: IOException) { return expected }
        throw AssertionError("事件流必须异常结束")
    }

    private suspend fun assertHostUsable() {
        assertFalse(host.dispatcher.executorService.isShutdown)
        assertTrue(host.connectionPool.idleConnectionCount() > 0)
        health.enqueue(MockResponse().setBody("healthy"))
        val result = CompletableDeferred<String>()
        host.newCall(Request.Builder().url(health.url("/health")).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { result.completeExceptionally(e) }
            override fun onResponse(call: Call, response: Response) {
                val body = response.use { it.body.string() }
                result.complete(body)
            }
        })
        assertEquals("healthy", withTimeout(5000) { result.await() })
        assertEquals(0, host.readTimeoutMillis)
    }

    private fun events(body: String) = MockResponse().setHeader("Content-Type", "text/event-stream").setBody(body)
}
