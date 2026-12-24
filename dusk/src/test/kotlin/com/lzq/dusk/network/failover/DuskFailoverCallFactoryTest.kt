/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 域名容灾的真实网络行为测试
 *
 * 主地址不可达使用已关闭端口与读超时两种方式构造，备用地址全部使用真实 MockWebServer，
 * 断言覆盖切换、幂等限制、冷却、半开探测与并发状态。
 */
package com.lzq.dusk.network.failover

import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DuskFailoverCallFactoryTest {
    private lateinit var backup: MockWebServer
    private lateinit var secondBackup: MockWebServer

    @Before
    fun setUp() {
        backup = MockWebServer().apply { start() }
        secondBackup = MockWebServer().apply { start() }
        backup.dispatcher = staticResponse("backup")
        secondBackup.dispatcher = staticResponse("second")
    }

    @After
    fun tearDown() {
        backup.shutdown()
        secondBackup.shutdown()
    }

    @Test
    fun connectFailureSwitchesToBackupPreservingPathQueryAndHeaders() {
        val factory = DuskFailoverCallFactory(client(), policy(backup)) { 1_000_000L }

        val response = factory.newCall(
            Request.Builder()
                .url("http://127.0.0.1:${closedPort()}/v1/items?page=2")
                .header("Authorization", "Bearer token")
                .build(),
        ).execute()

        response.use {
            assertEquals(200, it.code)
            assertEquals("backup", it.body.string())
        }
        val recorded = backup.takeRequest()
        assertEquals("/v1/items?page=2", recorded.path)
        assertEquals("Bearer token", recorded.getHeader("Authorization"))
        assertEquals("no-store", recorded.getHeader("Cache-Control"))
    }

    @Test
    fun failoverPreservesOriginalEncodedQuery() {
        val encodedQuery = "next=https%3A%2F%2Fx%2F%3Fa%3D1%26b%3D2" +
            "&q=%E4%B8%AD%E6%96%87%20%E7%A9%BA%E6%A0%BC&plus=a+b&enc=%2B%2F%26%3D&flag"
        val factory = DuskFailoverCallFactory(client(), policy(backup)) { 1_000_000L }

        factory.newCall(
            Request.Builder().url("http://127.0.0.1:${closedPort()}/v1/items?$encodedQuery").build(),
        ).execute().use { assertEquals(200, it.code) }

        val recorded = backup.takeRequest()
        assertEquals("容灾改写必须保留原始编码查询串", "/v1/items?$encodedQuery", recorded.path)
    }

    @Test
    fun nonIdempotentRequestIsNotReplayedButStillOpensCircuit() {
        val factory = DuskFailoverCallFactory(client(), policy(backup)) { 1_000_000L }
        val primary = "http://127.0.0.1:${closedPort()}/v1/items"

        assertThrows(IOException::class.java) {
            factory.newCall(
                Request.Builder()
                    .url(primary)
                    .post("payload".toRequestBody("text/plain".toMediaType()))
                    .build(),
            ).execute()
        }
        assertEquals("非幂等请求不得重放", 0, backup.requestCount)

        factory.newCall(Request.Builder().url(primary).build()).execute().use {
            assertEquals(200, it.code)
        }
        assertEquals("后续 GET 应直接走备用地址", 1, backup.requestCount)
    }

    @Test
    fun idempotencyHeaderAllowsPostReplay() {
        val factory = DuskFailoverCallFactory(
            client(),
            policy(backup, idempotencyHeader = "Idempotency-Key"),
        ) { 1_000_000L }

        factory.newCall(
            Request.Builder()
                .url("http://127.0.0.1:${closedPort()}/v1/orders")
                .header("Idempotency-Key", "order-42")
                .post("payload".toRequestBody("text/plain".toMediaType()))
                .build(),
        ).execute().use {
            assertEquals(200, it.code)
        }

        val recorded = backup.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/v1/orders", recorded.path)
        assertEquals("order-42", recorded.getHeader("Idempotency-Key"))
        assertEquals("payload", recorded.body.readUtf8())
    }

    @Test
    fun oneShotBodyIsNotReplayedEvenWithIdempotencyHeader() {
        val factory = DuskFailoverCallFactory(
            client(),
            policy(backup, idempotencyHeader = "Idempotency-Key"),
        ) { 1_000_000L }
        val oneShot = object : okhttp3.RequestBody() {
            override fun contentType() = "text/plain".toMediaType()
            override fun isOneShot(): Boolean = true
            override fun writeTo(sink: okio.BufferedSink) {
                sink.writeUtf8("stream")
            }
        }

        assertThrows(IOException::class.java) {
            factory.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:${closedPort()}/v1/upload")
                    .header("Idempotency-Key", "upload-1")
                    .post(oneShot)
                    .build(),
            ).execute()
        }
        assertEquals(0, backup.requestCount)
    }

    @Test
    fun serverErrorDoesNotSwitchOrOpenCircuit() {
        val primary = MockWebServer().apply { start() }
        try {
            primary.dispatcher = staticResponse("down", code = 503)
            val factory = DuskFailoverCallFactory(client(), policy(backup)) { 1_000_000L }

            factory.newCall(Request.Builder().url(primary.url("/v1/items")).build()).execute().use {
                assertEquals(503, it.code)
            }
            assertEquals("5xx 不得触发切换", 0, backup.requestCount)

            primary.dispatcher = staticResponse("primary")
            factory.newCall(Request.Builder().url(primary.url("/v1/items")).build()).execute().use {
                assertEquals("5xx 不得让主地址进入冷却", "primary", it.body.string())
            }
        } finally {
            primary.shutdown()
        }
    }

    @Test
    fun tlsFailureDoesNotSwitch() {
        // 用只接受后立即关闭的裸 socket 构造确定性的 TLS 失败，避免 MockWebServer 对 TLS 握手静默挂起直到读超时。
        val socket = ServerSocket(0)
        val closer = Thread { val _ = runCatching { socket.accept().close() } }.apply {
            isDaemon = true
            start()
        }
        try {
            val factory = DuskFailoverCallFactory(client(), policy(backup)) { 1_000_000L }

            assertThrows(IOException::class.java) {
                factory.newCall(Request.Builder().url("https://127.0.0.1:${socket.localPort}/v1/items").build()).execute()
            }
            assertEquals("TLS/证书失败不得切换到备用地址", 0, backup.requestCount)
        } finally {
            socket.close()
            closer.interrupt()
        }
    }

    @Test
    fun cooldownSkipsPrimaryAndHalfOpenProbeRestoresIt() {
        val primary = MockWebServer().apply { start() }
        val toggle = ToggleDispatcher()
        primary.dispatcher = toggle
        try {
            val clock = MutableClock()
            val factory = DuskFailoverCallFactory(client(readTimeoutMillis = 300), policy(backup)) { clock.now }
            val request = Request.Builder().url(primary.url("/v1/items")).build()

            factory.newCall(request).execute().use { assertEquals("backup", it.body.string()) }
            assertEquals(1, toggle.count.get())
            assertEquals(1, backup.requestCount)

            factory.newCall(request).execute().use { assertEquals("backup", it.body.string()) }
            assertEquals("冷却期内不得再尝试主地址", 1, toggle.count.get())
            assertEquals(2, backup.requestCount)

            toggle.fail = true
            clock.advance(1_001L)
            factory.newCall(request).execute().use { assertEquals("backup", it.body.string()) }
            assertEquals("冷却结束后应放行一次探测", 2, toggle.count.get())

            toggle.fail = false
            clock.advance(1_001L)
            factory.newCall(request).execute().use { assertEquals("primary", it.body.string()) }
            assertEquals(3, toggle.count.get())

            factory.newCall(request).execute().use { assertEquals("primary", it.body.string()) }
            assertEquals("探测成功后恢复主地址", 4, toggle.count.get())
            assertEquals("恢复后不再使用备用地址", 3, backup.requestCount)
        } finally {
            primary.shutdown()
        }
    }

    @Test
    fun maxAttemptsLimitsBackupOrder() {
        val primary = closedPort()
        val orderLimited = DuskFailoverCallFactory(
            client(),
            DuskFailoverPolicy(listOf("http://127.0.0.1:$primary", secondBackup.url("/").toString())),
        ) { 1_000_000L }

        assertThrows(IOException::class.java) {
            orderLimited.newCall(Request.Builder().url("http://127.0.0.1:$primary/v1/items").build()).execute()
        }
        assertEquals("总尝试次数用尽后不得继续尝试", 0, secondBackup.requestCount)

        val allAttempts = DuskFailoverCallFactory(
            client(),
            DuskFailoverPolicy(
                listOf("http://127.0.0.1:$primary", secondBackup.url("/").toString()),
                maxAttempts = 3,
            ),
        ) { 1_000_000L }
        allAttempts.newCall(Request.Builder().url("http://127.0.0.1:$primary/v1/items").build()).execute().use {
            assertEquals("second", it.body.string())
        }
        assertEquals(1, secondBackup.requestCount)
    }

    @Test
    fun backupFailuresFallThroughInDeclaredOrder() {
        val factory = DuskFailoverCallFactory(
            client(),
            DuskFailoverPolicy(
                listOf("http://127.0.0.1:${closedPort()}", secondBackup.url("/").toString()),
                maxAttempts = 3,
            ),
        ) { 1_000_000L }

        factory.newCall(Request.Builder().url("http://127.0.0.1:${closedPort()}/v1/items").build()).execute().use {
            assertEquals("second", it.body.string())
        }
        assertEquals(1, secondBackup.requestCount)
    }

    @Test
    fun circuitStateIsThreadSafeUnderConcurrentFailures() {
        val factory = DuskFailoverCallFactory(client(), policy(backup)) { 1_000_000L }
        val threads = 12
        val ready = CountDownLatch(threads)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(threads)
        try {
            val futures = (1..threads).map { index ->
                executor.submit<String> {
                    ready.countDown()
                    start.await(5, TimeUnit.SECONDS)
                    factory.newCall(
                        Request.Builder().url("http://127.0.0.1:${closedPort()}/v1/items?thread=$index").build(),
                    ).execute().use { it.body.string() }
                }
            }
            ready.await(5, TimeUnit.SECONDS)
            start.countDown()

            futures.forEach { assertEquals("backup", it.get(10, TimeUnit.SECONDS)) }
            assertEquals(threads, backup.requestCount)
        } finally {
            executor.shutdownNow()
        }
    }

    private fun client(readTimeoutMillis: Long = 2_000L): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(1, TimeUnit.SECONDS)
        .readTimeout(readTimeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    private fun policy(
        backupServer: MockWebServer,
        idempotencyHeader: String? = null,
    ) = DuskFailoverPolicy(
        backupBaseUrls = listOf(backupServer.url("/").toString()),
        cooldownMillis = 1_000L,
        probeIntervalMillis = 100L,
        idempotencyHeader = idempotencyHeader,
    )

    private fun closedPort(): Int = ServerSocket(0).use { it.localPort }

    private fun staticResponse(body: String, code: Int = 200) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse = MockResponse()
            .setResponseCode(code)
            .setHeader("Content-Type", "text/plain")
            .setBody(body)
    }

    /** 可在超时失败与正常响应之间切换，并统计真实到达主地址的请求数。 */
    private class ToggleDispatcher : Dispatcher() {
        @Volatile
        var fail: Boolean = true

        val count = AtomicInteger()

        override fun dispatch(request: RecordedRequest): MockResponse {
            count.incrementAndGet()
            return if (fail) {
                MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
            } else {
                MockResponse().setHeader("Content-Type", "text/plain").setBody("primary")
            }
        }
    }

    private class MutableClock {
        var now: Long = 1_000_000L

        fun advance(millis: Long) {
            now += millis
        }
    }
}
