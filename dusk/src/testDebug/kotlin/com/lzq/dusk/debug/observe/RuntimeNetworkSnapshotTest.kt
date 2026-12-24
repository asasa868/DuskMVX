/**
 * @projectName com.lzq.dusk.debug.observe
 * @author Lzq
 * @date Created by Lzq on 2026/12/23 10:19
 * @version 2.11.0
 * @description 网络只读快照与抓包代次隔离回归测试
 */
package com.lzq.dusk.debug.observe

import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.state.FeatureFlagSource
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.debug.plugin.DebugConfig
import com.lzq.dusk.debug.plugin.DebugRuntime
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkDebugEvent
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkDebugPhase
import com.lzq.dusk.network.http.DuskNetworkOptions
import com.lzq.dusk.network.http.DuskNetworkRuntime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RuntimeNetworkSnapshotTest {
    @Before
    fun setUp() {
        DebugRuntime.reset()
        DuskNetworkRuntime.reset()
        DuskContainer.reset()
    }

    @After
    fun tearDown() {
        DebugRuntime.reset()
        DuskNetworkRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun disabledInstallRejectsInFlightCompletion() {
        completeInFlightAfter { install(enabled = false) }

        assertFalse(DebugRuntime.enabledState.value)
        assertFalse(DebugRuntime.bufferStatus().captureActive)
    }

    @Test
    fun resetRejectsInFlightCompletion() {
        completeInFlightAfter { DebugRuntime.reset() }

        assertFalse(DebugRuntime.enabledState.value)
    }

    @Test
    fun reinstallationRejectsOldInFlightCompletion() {
        completeInFlightAfter { install() }

        assertTrue(DebugRuntime.enabledState.value)
    }

    @Test
    fun reinstallationClearsRecordsAndRejectsPreviousObserver() {
        install()
        val previous = requireNotNull(DuskNetworkDebugHooks.observer)
        previous.onEvent(event())
        assertEquals(1, DebugRuntime.records().value.size)

        install()
        previous.onEvent(event())

        assertTrue(DebugRuntime.records().value.isEmpty())
        assertEquals(0L, DebugRuntime.bufferStatus().estimatedPayloadBytes)
        requireNotNull(DuskNetworkDebugHooks.observer).onEvent(event())
        assertEquals(1, DebugRuntime.bufferStatus().count)
    }

    @Test
    fun bufferTracksUtf8PayloadEvictionAndClear() {
        install(config = DebugConfig().apply { captureLimit = 2; captureBodyPreviewBytes = 7 })
        val observer = requireNotNull(DuskNetworkDebugHooks.observer)
        val first = event(body = "中文")
        val second = event(body = "🙂", phase = DuskNetworkDebugPhase.FAILED)
        val third = event(body = null)
        observer.onEvent(event(phase = DuskNetworkDebugPhase.STARTED))
        assertEquals(0, DebugRuntime.bufferStatus().count)
        observer.onEvent(first)
        observer.onEvent(second)
        val beforeEviction = DebugRuntime.bufferStatus()
        assertEquals(payloadBytes(first) + payloadBytes(second), beforeEviction.estimatedPayloadBytes)
        assertEquals(2, beforeEviction.capacity)
        assertEquals(7, beforeEviction.previewLimit)
        assertTrue(beforeEviction.captureActive)

        observer.onEvent(third)

        assertEquals(2, DebugRuntime.bufferStatus().count)
        assertEquals(payloadBytes(second) + payloadBytes(third), DebugRuntime.bufferStatus().estimatedPayloadBytes)
        val afterEviction = DebugRuntime.bufferStatus()
        repeat(3) { assertEquals(afterEviction, DebugRuntime.bufferStatus()) }
        DebugRuntime.clearRecords()
        assertEquals(0, DebugRuntime.bufferStatus().count)
        assertEquals(0L, DebugRuntime.bufferStatus().estimatedPayloadBytes)
        observer.onEvent(first)
        DebugRuntime.reset()
        assertEquals(0L, DebugRuntime.bufferStatus().estimatedPayloadBytes)
    }

    @Test
    fun bufferEvictsOldestRecordsWhenPayloadBudgetExceeded() {
        install(config = DebugConfig().apply { captureLimit = 200; captureBodyPreviewBytes = 65536 })
        val observer = requireNotNull(DuskNetworkDebugHooks.observer)
        val chunk = "x".repeat(1_000_000)
        repeat(20) { index ->
            observer.onEvent(event(body = "$index-$chunk").copy(url = "https://example.test/budget/$index"))
        }

        val status = DebugRuntime.bufferStatus()
        val records = DebugRuntime.records().value

        assertTrue(status.payloadBudgetBytes > 0L)
        assertTrue("总载荷不得超出预算：${status.estimatedPayloadBytes}", status.estimatedPayloadBytes <= status.payloadBudgetBytes)
        assertTrue("字节预算必须驱逐最旧记录", status.count < 20)
        assertEquals(status.count, records.size)
        assertTrue(records.last().bodyPreview.orEmpty().startsWith("19-"))
        assertTrue(records.none { it.bodyPreview.orEmpty().startsWith("0-") })
    }

    @Test
    fun recordsFreezeExternalHeaderMaps() {
        install()
        val headers = linkedMapOf("X-Test" to "初值")
        val input = event().copy(requestHeaders = headers, responseHeaders = headers)
        requireNotNull(DuskNetworkDebugHooks.observer).onEvent(input)
        val status = DebugRuntime.bufferStatus()

        headers["X-Test"] = "后值"
        headers["Extra"] = "额外"

        val record = DebugRuntime.records().value.single()
        assertEquals(mapOf("X-Test" to "初值"), record.requestHeaders)
        assertEquals(mapOf("X-Test" to "初值"), record.responseHeaders)
        assertThrows(UnsupportedOperationException::class.java) {
            (record.requestHeaders as MutableMap<String, String>)["X-Test"] = "篡改"
        }
        assertThrows(UnsupportedOperationException::class.java) {
            (DebugRuntime.records().value as MutableList<*>).clear()
        }
        assertEquals(status, DebugRuntime.bufferStatus())
    }

    @Test
    fun captureConfigurationKeepsExistingBoundsAndDisabledStateClears() {
        install(config = DebugConfig().apply { captureLimit = 0; captureBodyPreviewBytes = 0 })
        assertEquals(1, DebugRuntime.bufferStatus().capacity)
        assertEquals(1, DebugRuntime.bufferStatus().previewLimit)
        install(config = DebugConfig().apply { captureLimit = Int.MAX_VALUE; captureBodyPreviewBytes = Int.MAX_VALUE })
        assertEquals(10_000, DebugRuntime.bufferStatus().capacity)
        assertEquals(65_536, DebugRuntime.bufferStatus().previewLimit)

        install(enabled = false)

        assertEquals(0, DebugRuntime.bufferStatus().count)
        assertEquals(0L, DebugRuntime.bufferStatus().estimatedPayloadBytes)
        assertFalse(DebugRuntime.captureActive)
        assertNull(DuskNetworkDebugHooks.observer)
        assertEquals(1024, DuskNetworkDebugHooks.bodyPreviewBytes)
        assertNull(DebugRuntime.runtimeFlags())
    }

    @Test
    fun uncreatedNetworkSnapshotDoesNotInvokeProviderOrIncrementCreationCount() {
        val creations = AtomicInteger()
        DuskNetworkRuntime.install(DuskNetworkOptions(clientProvider = {
            creations.incrementAndGet()
            error("只读快照不得运行工厂")
        }), null)
        repeat(3) {
            val snapshot = DuskNetworkRuntime.debugSnapshotIfCreated()
            assertFalse(snapshot.created)
            assertNull(snapshot.cacheConfigured)
            assertNull(snapshot.cacheBytes)
            assertNull(snapshot.cacheMaxBytes)
            assertNull(snapshot.runningCalls)
            assertNull(snapshot.queuedCalls)
        }
        val network = DuskNetworkRuntime.network()
        assertFalse(network.debugSnapshotIfCreated().created)
        val standalone = DuskNetwork.builder().withClient { error("不得运行独立工厂") }.build()
        assertFalse(standalone.debugSnapshotIfCreated().created)
        assertEquals(0, creations.get())
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun createdClientWithoutCacheReportsNullCacheSizes() {
        val creations = AtomicInteger()
        DuskNetworkRuntime.install(DuskNetworkOptions(clientProvider = {
            creations.incrementAndGet()
            OkHttpClient()
        }), null)
        DuskNetworkRuntime.network().client

        val snapshot = DuskNetworkRuntime.debugSnapshotIfCreated()

        assertTrue(snapshot.created)
        assertEquals(false, snapshot.cacheConfigured)
        assertNull(snapshot.cacheBytes)
        assertNull(snapshot.cacheMaxBytes)
        assertNull(snapshot.cacheError)
        assertEquals(0, snapshot.runningCalls)
        assertEquals(0, snapshot.queuedCalls)
        assertEquals(1, creations.get())
        assertEquals(1, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun flagsSnapshotOnlyReadsExistingInstanceAndNeverRefreshes() = runBlocking {
        val creations = AtomicInteger()
        val fetches = AtomicInteger()
        val container = DuskContainer.current().apply { isDebug = true }
        container.di.lazyPut(FeatureFlags::class) {
            creations.incrementAndGet()
            FeatureFlags()
        }
        install()
        assertNull(DebugRuntime.runtimeFlags())
        assertEquals(0, creations.get())
        val flags = FeatureFlags(
            defaults = buildMap {
                put("long-key-" + "x".repeat(200), "值".repeat(600))
                putAll((0..220).associate { "flag-$it" to "值".repeat(600) })
            },
            source = FeatureFlagSource { fetches.incrementAndGet(); mapOf("remote" to "ok") },
            clock = DuskClock { 42L },
        )
        container.featureFlags = flags
        flags.override("flag-0", "override")
        assertNull(DebugRuntime.runtimeFlags()?.lastRefreshAtMillis)
        flags.refresh().getOrThrow()

        val snapshot = requireNotNull(DebugRuntime.runtimeFlags())

        assertEquals(200, snapshot.values.size)
        assertTrue(snapshot.values.keys.all { it.length <= 128 })
        assertTrue(snapshot.values.values.all { it.length <= 512 })
        assertEquals(128, snapshot.values.keys.first().length)
        assertEquals(512, snapshot.values.values.first().length)
        assertEquals(1, snapshot.overrideCount)
        assertEquals(42L, snapshot.lastRefreshAtMillis)
        assertEquals(1, fetches.get())
        assertEquals(0, creations.get())
        flags.override("flag-0", "changed")
        assertEquals("override", snapshot.values["flag-0"])
        install(enabled = false)
        assertNull(DebugRuntime.runtimeFlags())
    }

    private fun completeInFlightAfter(changeRuntime: () -> Unit) {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                entered.countDown()
                check(release.await(10, TimeUnit.SECONDS)) { "等待释放响应超时" }
                return MockResponse().setHeader("Content-Type", "text/plain").setBody("合成预览")
            }
        }
        server.start()
        try {
            install()
            val client = DuskNetworkRuntime.network().client
            val completion = executor.submit<String> {
                client.newCall(Request.Builder().url(server.url("/in-flight")).build())
                    .execute().use { requireNotNull(it.body).string() }
            }
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            assertEquals(1, DuskNetworkRuntime.debugSnapshotIfCreated().runningCalls)

            changeRuntime()
            release.countDown()

            assertEquals("合成预览", completion.get(10, TimeUnit.SECONDS))
            assertTrue(DebugRuntime.records().value.isEmpty())
            assertEquals(0L, DebugRuntime.bufferStatus().estimatedPayloadBytes)
        } finally {
            release.countDown()
            executor.shutdownNow()
            server.shutdown()
        }
    }

    private fun install(enabled: Boolean = true, config: DebugConfig = DebugConfig()) {
        if (!DuskNetworkRuntime.isInstalled) DuskNetworkRuntime.install(DuskNetworkOptions(), null)
        val container = DuskContainer.current().apply { isDebug = true }
        config.enabled = enabled
        DebugRuntime.install(container, config)
    }

    private fun event(
        body: String? = "预览",
        phase: DuskNetworkDebugPhase = DuskNetworkDebugPhase.FINISHED,
    ): DuskNetworkDebugEvent = DuskNetworkDebugEvent(
        phase = phase, method = "GET", url = "https://example.test/合成",
        statusCode = if (phase == DuskNetworkDebugPhase.FAILED) null else 200,
        durationMillis = 5L, atMillis = 123L, requestHeaders = mapOf("请求" to "头"),
        responseHeaders = mapOf("响应" to "头"), bodyPreview = body,
    )

    private fun payloadBytes(event: DuskNetworkDebugEvent): Long =
        (listOf(event.method, event.url, event.bodyPreview.orEmpty()) +
            event.requestHeaders.flatMap { listOf(it.key, it.value) } +
            event.responseHeaders.flatMap { listOf(it.key, it.value) })
            .sumOf { it.toByteArray(Charsets.UTF_8).size.toLong() }
}
