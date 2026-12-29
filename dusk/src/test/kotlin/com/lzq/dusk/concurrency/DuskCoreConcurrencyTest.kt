/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:20
 * @version 2.11.5
 * @description: 依赖容器、URI 路由、取消登记器与默认插件注册表的并发测试
 */
package com.lzq.dusk.concurrency

import com.lzq.dusk.core.di.DuskDI
import com.lzq.dusk.core.di.find
import com.lzq.dusk.core.di.findOrNull
import com.lzq.dusk.core.di.lazyPut
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.system.DuskUriRouter
import com.lzq.dusk.core.system.DuskUriRouters
import com.lzq.dusk.network.DuskCallCancellation
import com.lzq.dusk.support.runConcurrently
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DuskCoreConcurrencyTest {
    @Before
    fun setUp() {
        DuskUriRouters.reset()
        DuskDefaultPlugins.reset()
    }

    @After
    fun tearDown() {
        DuskUriRouters.reset()
        DuskDefaultPlugins.reset()
    }

    @Test
    fun concurrentDuskDiOperationsKeepDistinctAndSharedBindingsConsistent() {
        val di = DuskDI()
        val threads = 8
        val rounds = 120
        val lazyCreated = AtomicInteger()

        runConcurrently(threads) { thread ->
            repeat(rounds) { round ->
                val tag = "t$thread-$round"
                val sample = Sample("$thread-$round")
                di.put(Sample::class, sample, tag)
                assertSame(sample, di.find(Sample::class, tag))

                val lazyTag = "lazy-$thread-$round"
                di.lazyPut(Sample::class, lazyTag) {
                    lazyCreated.incrementAndGet()
                    Sample("lazy-$thread-$round")
                }
                val first = di.find<Sample>(lazyTag)
                assertSame(first, di.find<Sample>(lazyTag))

                assertTrue(di.remove(Sample::class, tag))
                assertNull(di.findOrNull<Sample>(tag))
                assertTrue(di.remove(Sample::class, lazyTag))
            }
        }

        assertEquals(threads * rounds, lazyCreated.get())
        assertEquals(0, di.size())

        di.lazyPut(Sample::class, "shared-lazy") {
            lazyCreated.incrementAndGet()
            Thread.sleep(10)
            Sample("shared-lazy")
        }
        val lazyInstances = runConcurrently(threads) { di.find<Sample>("shared-lazy") }
        assertTrue("同键 lazyPut 只能创建一次实例", lazyInstances.all { it === lazyInstances.first() })
        assertEquals(threads * rounds + 1, lazyCreated.get())

        val sharedTag = "shared"
        val sharedValues = CopyOnWriteArrayList<String>()
        runConcurrently(threads) { thread ->
            repeat(rounds) { round ->
                val value = Sample("shared-$thread-$round")
                sharedValues += value.name
                di.put(Sample::class, value, sharedTag)
                val found = di.find<Sample>(sharedTag)
                assertTrue("同键并发读取不得为空或读到非法值", found.name in sharedValues)
            }
        }
        assertTrue(di.find<Sample>(sharedTag).name in sharedValues)

        runConcurrently(threads) { thread ->
            repeat(rounds) { round ->
                val tag = "clear-$thread-$round"
                di.put(Sample::class, Sample("before"), tag)
                if (round % 3 == 0) di.clearAll()
                di.findOrNull<Sample>(tag)
                di.put(Sample::class, Sample("after"), tag)
                di.findOrNull<Sample>(tag)
                di.remove(Sample::class, tag)
            }
        }
        di.clearAll()
        assertEquals(0, di.size())
        di.put(Sample::class, Sample("final"))
        assertEquals("final", di.find<Sample>().name)
    }

    @Test
    fun concurrentUriRouterRegistrationRemovalAndRoutingIsolatesExceptions() {
        val throwingCalls = AtomicInteger()
        val throwing = DuskUriRouter {
            throwingCalls.incrementAndGet()
            throw IllegalStateException("路由异常")
        }
        DuskUriRouters.register(throwing)

        val threads = 8
        val rounds = 80
        val routeCalls = AtomicInteger()
        runConcurrently(threads) { thread ->
            repeat(rounds) { round ->
                val uri = "dusk://concurrency/$thread/$round"
                val router = DuskUriRouter { candidate ->
                    if (candidate == uri) {
                        routeCalls.incrementAndGet()
                        true
                    } else {
                        false
                    }
                }
                DuskUriRouters.register(router)
                assertTrue("已注册路由必须命中：$uri", DuskUriRouters.route(uri))
                DuskUriRouters.unregister(router)
                assertFalse("注销后不得再次命中：$uri", DuskUriRouters.route(uri))
            }
        }

        assertTrue("异常路由必须被调用并被隔离", throwingCalls.get() > 0)
        assertEquals(threads * rounds, routeCalls.get())
        DuskUriRouters.unregister(throwing)
        assertFalse(DuskUriRouters.route("dusk://concurrency/unknown"))

        val duplicateCalls = AtomicInteger()
        val duplicate = DuskUriRouter {
            duplicateCalls.incrementAndGet()
            false
        }
        runConcurrently(8) { DuskUriRouters.register(duplicate) }
        DuskUriRouters.route("dusk://concurrency/duplicate")
        assertEquals("同一实例并发重复注册只能生效一次", 1, duplicateCalls.get())
        DuskUriRouters.unregister(duplicate)
    }

    @Test
    fun concurrentRegistrationCancellationAndDetachNeverLosesOrRepeatsCallbacks() {
        val threads = 8
        val perThread = 40
        repeat(10) {
            val cancellation = DuskCallCancellation()
            val calls = Array(threads) { Array(perThread) { AtomicInteger() } }
            runConcurrently(threads + 1) { thread ->
                if (thread == threads) {
                    cancellation.cancel()
                } else {
                    repeat(perThread) { index ->
                        cancellation.register { calls[thread][index].incrementAndGet() }
                    }
                }
            }
            for (thread in 0 until threads) {
                for (index in 0 until perThread) {
                    assertEquals("每个已登记回调都必须执行且仅执行一次", 1, calls[thread][index].get())
                }
            }

            val lateCalls = AtomicInteger()
            runConcurrently(threads) { thread ->
                repeat(perThread) { cancellation.register { lateCalls.incrementAndGet() } }
            }
            assertEquals("取消后的迟到登记必须立即执行，不得悬挂", threads * perThread, lateCalls.get())
        }

        val cancellation = DuskCallCancellation()
        val detachedCalls = Array(threads) { Array(perThread) { AtomicInteger() } }
        val keptCalls = Array(threads) { Array(perThread) { AtomicInteger() } }
        runConcurrently(threads) { thread ->
            repeat(perThread) { index ->
                val registration = cancellation.register { detachedCalls[thread][index].incrementAndGet() }
                registration.detach()
                registration.detach()
                cancellation.register { keptCalls[thread][index].incrementAndGet() }
            }
        }
        cancellation.cancel()
        for (thread in 0 until threads) {
            for (index in 0 until perThread) {
                assertEquals("已 detach 的回调不得执行", 0, detachedCalls[thread][index].get())
                assertEquals("未 detach 的回调必须执行一次", 1, keptCalls[thread][index].get())
            }
        }
    }

    @Test
    fun registerCallCancelsOnCoroutineCancellationAndLateRegistration() = runBlocking {
        val cancellation = DuskCallCancellation()
        val client = OkHttpClient()
        val first = client.newCall(Request.Builder().url("https://example.invalid/one").build())
        val ready = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val job = scope.launch {
            cancellation.register(first)
            ready.complete(Unit)
            awaitCancellation()
        }
        try {
            withTimeout(5_000) { ready.await() }
            withTimeout(5_000) { job.cancelAndJoin() }
            assertTrue("协程取消后应取消已登记的 Call", first.isCanceled())
        } finally {
            job.cancel()
            scope.cancel()
        }

        val late = client.newCall(Request.Builder().url("https://example.invalid/two").build())
        val lateRegistration = cancellation.register(late)
        assertTrue("取消后迟到的 Call 登记应立即取消", late.isCanceled())
        lateRegistration.detach()
    }

    @Test
    fun defaultPluginRegistryConcurrentRegistrationLookupAndRemovalIsIdempotent() {
        val baseCount = DuskDefaultPlugins.plugins.size
        val plugins = (0 until 24).map { index -> SimplePlugin("concurrency-default-$index") }
        runConcurrently(8) { thread ->
            plugins.filterIndexed { index, _ -> index % 8 == thread }.forEach { plugin ->
                DuskDefaultPlugins.register(plugin)
                assertSame(plugin, DuskDefaultPlugins.find(plugin.id))
                assertTrue(DuskDefaultPlugins.plugins.any { it.id == plugin.id })
            }
            repeat(50) {
                assertTrue(DuskDefaultPlugins.contains("core"))
                assertTrue(DuskDefaultPlugins.find("core") != null)
            }
        }
        plugins.forEach { plugin -> assertSame(plugin, DuskDefaultPlugins.find(plugin.id)) }
        assertEquals(plugins.size, DuskDefaultPlugins.plugins.count { it.id.startsWith("concurrency-default-") })
        assertEquals(baseCount + plugins.size, DuskDefaultPlugins.plugins.size)

        val duplicateId = "concurrency-default-duplicate"
        val duplicates = (0 until 8).map { SimplePlugin(duplicateId) }
        runConcurrently(8) { thread -> DuskDefaultPlugins.register(duplicates[thread]) }
        assertEquals("同标识并发注册只能保留一个条目", 1, DuskDefaultPlugins.plugins.count { it.id == duplicateId })
        assertTrue(DuskDefaultPlugins.find(duplicateId) in duplicates)

        runConcurrently(8) { thread ->
            plugins.filterIndexed { index, _ -> index % 8 == thread }.forEach { plugin ->
                assertTrue(DuskDefaultPlugins.unregister(plugin.id))
                assertNull(DuskDefaultPlugins.find(plugin.id))
            }
        }
        assertTrue(DuskDefaultPlugins.unregister(duplicateId))
        assertNull(DuskDefaultPlugins.find(duplicateId))
        assertEquals(baseCount, DuskDefaultPlugins.plugins.size)
    }

    private class Sample(val name: String)

    private class SimplePlugin(override val id: String) : DuskPlugin<Unit> {
        override fun createConfig() = Unit

        override fun install(context: DuskPluginContext, config: Unit) = Unit
    }
}
