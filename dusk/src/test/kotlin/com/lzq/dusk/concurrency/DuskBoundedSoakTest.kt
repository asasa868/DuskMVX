/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 20:20
 * @version 2.12.0
 * @description: 核心共享状态的有界多线程长稳测试
 *
 * 默认运行 5 秒，可通过系统属性 `dusk.soak.millis` 调整；测试同时限制线程、
 * 队列容量与单次等待上限，避免长稳用例拖垮常规测试或残留后台任务。
 */
package com.lzq.dusk.concurrency

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.di.DuskDI
import com.lzq.dusk.core.di.find
import com.lzq.dusk.core.di.findOrNull
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.builtin.DuskLogState
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingConfig
import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineCacheEntry
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.util.DuskSerialTaskQueue
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.support.daemonThreadFactory
import com.lzq.dusk.telemetry.DuskTelemetry
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.plugin.TelemetryConfig
import com.lzq.dusk.telemetry.plugin.TelemetryState
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.testing.harness.DuskTestHarness
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskBoundedSoakTest {
    private lateinit var application: Application
    private lateinit var harness: DuskTestHarness

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        harness = DuskTestHarness()
    }

    @After
    fun tearDown() {
        try {
            harness.close()
        } catch (_: Throwable) {
        }
        DuskContainer.reset()
    }

    @Test
    fun boundedMultiThreadSoakCoversSharedRuntimeState() {
        val durationMillis = soakDurationMillis()
        val di = DuskDI()
        val initializationPlugin = object : DuskPlugin<Unit> {
            override val id: String = "soak-initialization"

            override fun createConfig() = Unit

            override fun install(context: DuskPluginContext, config: Unit) = Unit
        }

        val cookieStore = MemoryKeyValueStore()
        val cookieScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val cookieJar = DuskCookieJar(cookieStore, cookieScope)

        val logReceived = AtomicInteger()
        val logConfig = LoggingConfig().apply {
            enabled = true
            consoleEnabled = false
            sink { _, _, _, _ -> logReceived.incrementAndGet() }
        }
        val logState = DuskLogState(
            config = logConfig,
            enabled = true,
            dispatcher = Dispatchers.Default,
            queueCapacity = 8192,
        )

        val telemetryReceived = AtomicInteger()
        val telemetryConfig = TelemetryConfig().apply {
            consent = true
            jankStatsEnabled = false
            sinks.add(DuskAnalyticsSink { telemetryReceived.incrementAndGet() })
        }
        val telemetryState = TelemetryState(
            clock = { 1_000L },
            jankEngineFactory = { throw AssertionError("长稳测试未启用帧监控") },
            dispatcher = Dispatchers.Default,
            queueCapacity = 8192,
        )
        telemetryState.install(
            application = application,
            config = telemetryConfig,
            currentActivity = { null },
            isForeground = { false },
        )
        val telemetry = DuskTelemetry(telemetryState)

        val offlineResource = OfflineFirstResource(
            cache = SoakOfflineCache(),
            fetcher = {
                Thread.yield()
                "network"
            },
            strategy = OfflineStrategy.STALE_WHILE_REVALIDATE,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_000L),
        )
        val offlineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val serialQueue = DuskSerialTaskQueue(Dispatchers.Default, capacity = 8192)
        val queueExecuted = AtomicInteger()
        val queueActive = AtomicInteger()
        val queueMaxActive = AtomicInteger()

        val roleCount = 7
        val executor = Executors.newFixedThreadPool(roleCount, daemonThreadFactory("dusk-soak"))
        try {
            runBlocking(Dispatchers.IO) {
                withTimeout(5_000) { cookieJar.hydrate() }
            }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(durationMillis)
            val tasks = listOf(
                Callable {
                    runSoakRole("初始化", deadline) {
                        DuskMVX.initialize(application) {
                            autoInstallDefaults = false
                            install(initializationPlugin)
                        }
                        assertTrue(DuskMVX.snapshot().isInitialized)
                    }
                },
                Callable {
                    runSoakRole("依赖注入", deadline) { round ->
                        val tag = "soak-$round"
                        val sample = SoakSample(round)
                        di.put(SoakSample::class, sample, tag)
                        assertSame(sample, di.find<SoakSample>(tag))
                        assertTrue(di.remove(SoakSample::class, tag))
                        assertNull(di.findOrNull<SoakSample>(tag))
                    }
                },
                Callable {
                    runSoakRole("会话", deadline) { round ->
                        val domain = "soak-${round % 64}.example.com"
                        val name = "sid${round % 64}"
                        val value = "value-$round"
                        cookieJar.saveFromResponse(url(domain), listOf(cookie(name, value, domain)))
                        val loaded = cookieJar.loadForRequest(url(domain))
                        loaded.forEach { assertTrue(it.value.startsWith("value-")) }
                        if (round % 64 == 0) {
                            runBlocking(Dispatchers.IO) {
                                withTimeout(5_000) { cookieJar.flush() }
                            }
                        }
                        if (round % 97 == 0) {
                            runBlocking(Dispatchers.IO) {
                                withTimeout(5_000) { cookieJar.hydrate() }
                            }
                        }
                    }
                },
                Callable {
                    runSoakRole("日志", deadline) { round ->
                        logState.dispatch(LogLevel.INFO, "soak", "round-$round", null)
                    }
                },
                Callable {
                    runSoakRole("遥测", deadline) { round ->
                        telemetry.track("soak.event", mapOf("round" to round.toString()))
                    }
                },
                Callable {
                    runSoakRole("离线资源", deadline) {
                        val job = offlineResource.refresh(offlineScope)
                        runBlocking {
                            withTimeout(5_000) { job.join() }
                        }
                    }
                },
                Callable {
                    runSoakRole("串行队列", deadline) {
                        serialQueue.tryEnqueue {
                            val active = queueActive.incrementAndGet()
                            try {
                                queueMaxActive.accumulateAndGet(active, ::maxOf)
                                Thread.yield()
                                queueExecuted.incrementAndGet()
                            } finally {
                                queueActive.decrementAndGet()
                            }
                        }
                    }
                },
            )
            val futures = tasks.map { executor.submit(it) }
            val rounds = futures.map { future ->
                try {
                    future.get(durationMillis + 15_000, TimeUnit.MILLISECONDS)
                } catch (error: ExecutionException) {
                    throw error.cause ?: error
                }
            }
            executor.shutdown()
            assertTrue("长稳工作线程不得残留", executor.awaitTermination(5, TimeUnit.SECONDS))
            assertTrue("每个长稳角色都必须实际执行", rounds.all { it > 0 })

            runBlocking(Dispatchers.IO) {
                withTimeout(10_000) { cookieJar.flush() }
            }
            assertFalse("Cookie 水合与写入后应产生持久化键", cookieStore.snapshot.value.isEmpty())

            logState.close()
            runBlocking { withTimeout(10_000) { logState.awaitClosed() } }
            assertTrue("日志队列应实际派发", logReceived.get() > 0)

            runBlocking { withTimeout(10_000) { telemetryState.awaitIdle() } }
            assertTrue("遥测队列应实际派发", telemetryReceived.get() > 0)

            val finalOffline = offlineResource.refresh(offlineScope)
            runBlocking { withTimeout(5_000) { finalOffline.join() } }
            assertFalse(offlineResource.state.value.isRefreshing)
            assertNull(offlineResource.state.value.error)
            assertEquals("network", offlineResource.state.value.data)

            serialQueue.close(drain = true)
            runBlocking { withTimeout(10_000) { serialQueue.awaitClosed() } }
            assertEquals("串行队列不得并发执行", 1, queueMaxActive.get())
            assertEquals(0, queueActive.get())
            assertTrue("串行队列应实际执行任务", queueExecuted.get() > 0)
            assertEquals(0, di.size())
        } finally {
            executor.shutdownNow()
            executor.awaitTermination(5, TimeUnit.SECONDS)
            serialQueue.close(drain = false)
            logState.close()
            telemetryState.reset()
            offlineScope.cancel()
            cookieScope.cancel()
        }
    }

    private fun runSoakRole(role: String, deadlineNanos: Long, action: (Int) -> Unit): Int {
        var rounds = 0
        while (rounds == 0 || System.nanoTime() < deadlineNanos) {
            try {
                action(rounds)
            } catch (error: Throwable) {
                throw AssertionError("$role 在第 $rounds 轮失败", error)
            }
            rounds += 1
            Thread.sleep(5L)
        }
        return rounds
    }

    private fun soakDurationMillis(): Long {
        val raw = System.getProperty("dusk.soak.millis") ?: DEFAULT_SOAK_MILLIS.toString()
        val duration = raw.toLongOrNull()
        require(duration != null && duration in 100L..30_000L) {
            "dusk.soak.millis 必须在 100–30000 毫秒之间，当前值：$raw"
        }
        return duration
    }

    private fun url(domain: String): HttpUrl = "https://$domain/".toHttpUrl()

    private fun cookie(name: String, value: String, domain: String): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .hostOnlyDomain(domain)
        .path("/")
        .expiresAt(Long.MAX_VALUE)
        .build()

    private class SoakSample(val name: Int)

    private class SoakOfflineCache : OfflineCache<String> {
        private val lock = Any()
        private var entry: OfflineCacheEntry<String>? = OfflineCacheEntry("seed", 0L)

        override suspend fun read(): OfflineCacheEntry<String>? = synchronized(lock) { entry }

        override suspend fun write(data: String, storedAtMillis: Long) {
            synchronized(lock) {
                entry = OfflineCacheEntry(data, storedAtMillis)
            }
        }
    }

    private companion object {
        const val DEFAULT_SOAK_MILLIS: Long = 5_000L
    }
}
