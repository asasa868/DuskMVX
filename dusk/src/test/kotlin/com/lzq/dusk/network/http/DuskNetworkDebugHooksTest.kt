/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 网络调试钩子测试
 *
 * 覆盖抓包开关、头信息与耗时、预览上限与二进制跳过、失败记录，
 * 以及 Base URL 覆盖优先于容灾并可清除。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.network.failover.DuskFailoverPolicy
import java.net.ConnectException
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DuskNetworkDebugHooksTest {
    private lateinit var server: MockWebServer
    private val events = mutableListOf<DuskNetworkDebugEvent>()

    @Before
    fun setUp() {
        DuskNetworkDebugHooks.reset()
        events.clear()
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        DuskNetworkDebugHooks.reset()
        server.shutdown()
    }

    @Test
    fun observerCapturesMethodStatusHeadersAndPreview() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setHeader("X-Trace", "trace-1")
                .setBody("""{"code":0,"message":"","data":{"id":1,"name":"debug"}}"""),
        )
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { events += it }
        val network = DuskNetwork.builder().baseUrl(server.url("/").toString()).build()

        val result = network.execute(
            request = Request.Builder()
                .url(server.url("/v1/items").toString())
                .header("Authorization", "Bearer secret")
                .build(),
            dataSerializer = DebugPayload.serializer(),
        )

        assertEquals(DuskHttpResult.Success(DebugPayload(1, "debug")), result)
        assertEquals(listOf(DuskNetworkDebugPhase.STARTED, DuskNetworkDebugPhase.FINISHED), events.map { it.phase })
        val finished = events.last()
        assertEquals("GET", finished.method)
        assertTrue(finished.url.endsWith("/v1/items"))
        assertEquals(200, finished.statusCode)
        assertEquals("Bearer secret", finished.requestHeaders["Authorization"])
        assertEquals("trace-1", finished.responseHeaders["X-Trace"])
        assertTrue("预览必须包含响应正文", finished.bodyPreview.orEmpty().contains("\"id\":1"))
        assertTrue("耗时不得为负", finished.durationMillis >= 0)
    }

    @Test
    fun previewRespectsConfiguredLimit() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"code":0,"message":"","data":{"id":1,"name":"a-very-long-name"}}"""),
        )
        DuskNetworkDebugHooks.bodyPreviewBytes = 8
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { events += it }
        val network = DuskNetwork.builder().baseUrl(server.url("/").toString()).build()

        network.execute(
            request = Request.Builder().url(server.url("/v1/items").toString()).build(),
            dataSerializer = DebugPayload.serializer(),
        )

        val preview = events.last().bodyPreview
        assertNotNull(preview)
        assertTrue("预览不得超过配置上限", preview!!.toByteArray().size <= 8)
    }

    @Test
    fun binaryResponseSkipsPreview() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/octet-stream")
                .setBody("binary-payload"),
        )
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { events += it }
        val network = DuskNetwork.builder().baseUrl(server.url("/").toString()).build()

        network.execute(
            request = Request.Builder().url(server.url("/blob").toString()).build(),
            dataSerializer = DebugPayload.serializer(),
        )

        assertNull(events.last().bodyPreview)
    }

    @Test
    fun failedRequestRecordsNullStatus() = runBlocking {
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { events += it }
        val network = DuskNetwork.builder().baseUrl(closedBaseUrl()).build()

        network.execute(
            request = Request.Builder().url(closedBaseUrl() + "v1/items").build(),
            dataSerializer = DebugPayload.serializer(),
        )

        assertTrue(events.any { it.phase == DuskNetworkDebugPhase.FAILED })
        assertNull(events.last().statusCode)
    }

    @Test
    fun clearingObserverStopsCapture() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":0,"data":{"id":1,"name":"x"}}"""))
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { events += it }
        val network = DuskNetwork.builder().baseUrl(server.url("/").toString()).build()
        network.execute(
            request = Request.Builder().url(server.url("/one").toString()).build(),
            dataSerializer = DebugPayload.serializer(),
        )
        val before = events.size

        DuskNetworkDebugHooks.reset()
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":0,"data":{"id":2,"name":"y"}}"""))
        network.execute(
            request = Request.Builder().url(server.url("/two").toString()).build(),
            dataSerializer = DebugPayload.serializer(),
        )

        assertEquals("关闭观察者后不得再产生事件", before, events.size)
    }

    @Test
    fun baseUrlOverrideWinsOverFailoverAndClearRestores() = runBlocking {
        val primary = closedBaseUrl()
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(envelopeResponse(9, "override"))
        server.enqueue(envelopeResponse(7, "backup"))
        try {
            val network = DuskNetwork.builder()
                .baseUrl(primary)
                .failover(DuskFailoverPolicy(listOf(server.url("/").toString())))
                .build()
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()

            val overridden = network.execute(
                request = Request.Builder().url(primary + "envelope").build(),
                dataSerializer = DebugPayload.serializer(),
            )

            assertEquals(DuskHttpResult.Success(DebugPayload(9, "override")), overridden)
            assertEquals("/envelope", overrideServer.takeRequest().path)
            assertEquals("覆盖生效时不得进入容灾重放", 0, server.requestCount)

            DuskNetworkDebugHooks.baseUrlOverride = null
            val restored = network.execute(
                request = Request.Builder().url(primary + "envelope").build(),
                dataSerializer = DebugPayload.serializer(),
            )

            assertEquals(DuskHttpResult.Success(DebugPayload(7, "backup")), restored)
            assertEquals("/envelope", server.takeRequest().path)
        } finally {
            overrideServer.shutdown()
        }
    }

    @Test
    fun failedDebugOverrideSkipsReplayAndLeavesSharedPrimaryAvailable() {
        val attempts = mutableListOf<String>()
        val network = DuskNetwork.builder()
            .baseUrl("https://main.example.com/")
            .failover(DuskFailoverPolicy(listOf("https://backup.example.com/")))
            .addInterceptor { chain ->
                attempts += chain.request().url.host
                throw ConnectException()
            }
            .build()
        val request = Request.Builder().url("https://main.example.com/items").build()
        val factory = network.retrofit.callFactory()
        val derived = network.instrumentCallFactory(network.client.newBuilder().build())
        assertSame(network.effectiveCallFactory, factory)

        DuskNetworkDebugHooks.baseUrlOverride = "https://debug.example.com/"
        for (calls in listOf(factory, derived)) {
            assertThrows(ConnectException::class.java) { calls.newCall(request).execute().close() }
        }
        assertEquals(listOf("debug.example.com", "debug.example.com"), attempts)

        attempts.clear()
        DuskNetworkDebugHooks.baseUrlOverride = null
        assertThrows(ConnectException::class.java) { factory.newCall(request).execute().close() }
        assertThrows(ConnectException::class.java) { derived.newCall(request).execute().close() }
        assertEquals(listOf("main.example.com", "backup.example.com", "backup.example.com"), attempts)
    }

    @Test
    fun baseUrlOverridePreservesOriginalEncodedQuery() = runBlocking {
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(envelopeResponse(3, "encoded"))
        try {
            val primary = closedBaseUrl()
            val encodedQuery = "next=https%3A%2F%2Fx%2F%3Fa%3D1%26b%3D2" +
                "&q=%E4%B8%AD%E6%96%87%20%E7%A9%BA%E6%A0%BC&plus=a+b&enc=%2B%2F%26%3D&flag"
            val network = DuskNetwork.builder().baseUrl(primary).build()
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()

            val result = network.execute(
                request = Request.Builder().url(primary + "envelope?$encodedQuery").build(),
                dataSerializer = DebugPayload.serializer(),
            )

            assertEquals(DuskHttpResult.Success(DebugPayload(3, "encoded")), result)
            assertEquals("/envelope?$encodedQuery", overrideServer.takeRequest().path)
        } finally {
            overrideServer.shutdown()
        }
    }

    @Test
    fun overrideSkipsRequestsOutsideMainHost() = runBlocking {
        val other = MockWebServer().apply { start() }
        val overrideServer = MockWebServer().apply { start() }
        other.enqueue(envelopeResponse(1, "other"))
        try {
            val network = DuskNetwork.builder().baseUrl(server.url("/").toString()).build()
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()

            val result = network.execute(
                request = Request.Builder().url(other.url("/envelope")).build(),
                dataSerializer = DebugPayload.serializer(),
            )

            assertEquals(DuskHttpResult.Success(DebugPayload(1, "other")), result)
            assertEquals("非主域名不得改写", 0, overrideServer.requestCount)
        } finally {
            other.shutdown()
            overrideServer.shutdown()
        }
    }

    @Test
    fun networkRuntimeResetClearsHooks() {
        DuskNetworkDebugHooks.observer = DuskNetworkDebugObserver { }
        DuskNetworkDebugHooks.baseUrlOverride = "http://127.0.0.1:1/"

        DuskNetworkRuntime.reset()

        assertNull(DuskNetworkDebugHooks.observer)
        assertNull(DuskNetworkDebugHooks.baseUrlOverride)
        assertFalse(DuskNetworkRuntime.isInstalled)
    }

    private fun envelopeResponse(id: Int, name: String): MockResponse = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody("""{"code":0,"message":"","data":{"id":$id,"name":"$name"}}""")

    private fun closedBaseUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port/"
    }
}

@Serializable
private data class DebugPayload(val id: Int, val name: String)
