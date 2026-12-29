/**
 * @projectName com.lzq.dusk.concurrency
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29 17:40
 * @version 2.11.5
 * @description: 离线优先资源、分页控制器与重试策略的并发状态测试
 */
package com.lzq.dusk.concurrency

import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineCacheEntry
import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.state.PageListController
import com.lzq.dusk.core.state.RetryPolicy
import com.lzq.dusk.core.util.DuskDispatchers
import com.lzq.dusk.support.runConcurrently
import com.lzq.dusk.testing.fakes.FakeDuskClock
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskStateConcurrencyTest {
    @Test
    fun concurrentStartAndRefreshShareOneNetworkFetchAfterCacheRead() {
        val readStarted = CompletableDeferred<Unit>()
        val readGate = CompletableDeferred<Unit>()
        val cache = ControlledOfflineCache<String>(OfflineCacheEntry("cache", 500L)).apply {
            this.readStarted = readStarted
            this.readGate = readGate
        }
        val fetches = AtomicInteger()
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = {
                fetches.incrementAndGet()
                "network"
            },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_000L),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val first = resource.start(scope)
            runBlocking { withTimeout(5_000) { readStarted.await() } }

            val jobs = runConcurrently(8) { thread ->
                if (thread % 2 == 0) resource.start(scope) else resource.refresh(scope)
            }

            assertTrue("缓存读取阶段的并发调用必须复用同一任务", jobs.all { it === first })
            readGate.complete(Unit)
            runBlocking { withTimeout(5_000) { first.join() } }

            assertEquals("升级为强制刷新后只能发起一次网络请求", 1, fetches.get())
            assertEquals(1, cache.writeCalls.get())
            assertEquals("network", resource.state.value.data)
            assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
            assertFalse(resource.state.value.isRefreshing)
            assertNull(resource.state.value.error)
        } finally {
            readGate.complete(Unit)
            scope.cancel()
        }
    }

    @Test
    fun cancelledTaskLateResultCannotOverwriteNewGeneration() {
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val fetches = AtomicInteger()
        val cache = ControlledOfflineCache<String>()
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = {
                when (fetches.incrementAndGet()) {
                    1 -> {
                        firstStarted.complete(Unit)
                        withContext(NonCancellable) {
                            releaseFirst.await()
                            "stale"
                        }
                    }

                    else -> "fresh"
                }
            },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(1_000L),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val staleJob = resource.refresh(scope)
            runBlocking { withTimeout(5_000) { firstStarted.await() } }

            staleJob.cancel()
            val freshJob = resource.refresh(scope)
            runBlocking { withTimeout(5_000) { freshJob.join() } }
            assertEquals("fresh", resource.state.value.data)
            assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)

            releaseFirst.complete(Unit)
            runBlocking { withTimeout(5_000) { staleJob.join() } }

            assertEquals("旧任务迟到结果不得覆盖新代次", "fresh", resource.state.value.data)
            assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
            assertFalse(resource.state.value.isRefreshing)
            assertNull(resource.state.value.error)
            assertEquals("旧任务的迟到结果不得写入缓存", 1, cache.writeCalls.get())
        } finally {
            releaseFirst.complete(Unit)
            scope.cancel()
        }
    }

    @Test
    fun boundedConcurrentStartRefreshStressKeepsStateAndCacheConsistent() {
        val cache = ControlledOfflineCache<String>(OfflineCacheEntry("cache", 500L))
        val fetches = AtomicInteger()
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = {
                val sequence = fetches.incrementAndGet()
                repeat(3) { yield() }
                "net-$sequence"
            },
            strategy = OfflineStrategy.STALE_WHILE_REVALIDATE,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_000L),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val jobs = CopyOnWriteArrayList<Job>()
        try {
            runConcurrently(4, timeoutSeconds = 15) { thread ->
                repeat(30) { index ->
                    val job = if ((thread + index) % 3 == 0) {
                        resource.refresh(scope)
                    } else {
                        resource.start(scope)
                    }
                    jobs += job
                    Thread.yield()
                }
            }
            runBlocking {
                withTimeout(10_000) { jobs.forEach { it.join() } }
            }

            val state = resource.state.value
            assertFalse(state.isRefreshing)
            assertNull(state.error)
            assertEquals(OfflineDataSource.NETWORK, state.source)
            assertEquals(cache.entry?.data, state.data)
            assertTrue(cache.writeCalls.get() >= 1)
            assertEquals("每次完成的网络加载都必须写回一次缓存", cache.writeCalls.get(), fetches.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun concurrentPageListTriggersAllowOnlyOneInFlightTask() {
        val dispatchers = FixedDispatchers(Dispatchers.Default)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val controller = PageListController<Int>(pageSize = 2, dispatchers = dispatchers) { page, _ ->
            when (calls.incrementAndGet()) {
                1 -> {
                    firstGate.await()
                    listOf(1, 2)
                }

                2 -> {
                    secondGate.await()
                    listOf(3)
                }

                else -> listOf(page)
            }
        }
        try {
            val firstJobs = runConcurrently(8) { thread ->
                when (thread % 3) {
                    0 -> controller.refresh()
                    1 -> controller.loadMore()
                    else -> controller.retry()
                }
            }.filterNotNull()
            assertEquals("并发触发只能产生一个刷新任务", 1, firstJobs.size)

            runBlocking {
                firstGate.complete(Unit)
                withTimeout(5_000) { firstJobs.single().join() }
            }
            assertEquals(listOf(1, 2), controller.state.value.items)
            assertEquals(1, controller.state.value.page)

            val secondJobs = runConcurrently(8) { thread ->
                if (thread % 2 == 0) controller.loadMore() else controller.retry()
            }.filterNotNull()
            assertEquals("刷新后并发追加只能产生一个任务", 1, secondJobs.size)

            runBlocking {
                secondGate.complete(Unit)
                withTimeout(5_000) { secondJobs.single().join() }
            }
            assertEquals(listOf(1, 2, 3), controller.state.value.items)
            assertEquals(2, controller.state.value.page)
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.isLoadingMore)
            assertNull(controller.state.value.error)
        } finally {
            controller.close()
        }
    }

    @Test
    fun cancelledPageLoadCannotPublishLateResult() {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val controller = PageListController<Int>(
            pageSize = 1,
            dispatchers = FixedDispatchers(Dispatchers.Default),
        ) { _, _ ->
            if (calls.incrementAndGet() == 1) {
                started.complete(Unit)
                withContext(NonCancellable) {
                    release.await()
                    listOf(999)
                }
            } else {
                listOf(1)
            }
        }
        try {
            val staleJob = checkNotNull(controller.refresh())
            runBlocking { withTimeout(5_000) { started.await() } }

            staleJob.cancel()
            assertNull("取消中的任务尚未收尾时不得启动新任务", controller.refresh())
            release.complete(Unit)
            runBlocking { withTimeout(5_000) { staleJob.join() } }

            assertTrue("取消后不得发布迟到结果", controller.state.value.items.isEmpty())
            assertNull(controller.state.value.error)

            val freshJob = checkNotNull(controller.refresh())
            runBlocking { withTimeout(5_000) { freshJob.join() } }
            assertEquals(listOf(1), controller.state.value.items)
            assertEquals(1, controller.state.value.page)
        } finally {
            release.complete(Unit)
            controller.close()
        }
    }

    @Test
    fun retryPolicySharedInstanceIsSafeForConcurrentCallers() {
        val policy = RetryPolicy(
            maxAttempts = 3,
            initialDelayMillis = 0L,
            maxDelayMillis = 0L,
            multiplier = 1.0,
            jitterRatio = 0.0,
        )
        val attempts = AtomicInteger()
        val results = runConcurrently(8, timeoutSeconds = 15) { thread ->
            (0 until 50).map { index ->
                runBlocking {
                    policy.execute { attempt ->
                        attempts.incrementAndGet()
                        if (attempt < 3) throw IOException("尝试 $attempt")
                        "$thread-$index"
                    }
                }
            }
        }

        assertEquals(8 * 50 * 3, attempts.get())
        results.forEachIndexed { thread, owned ->
            assertEquals((0 until 50).map { "$thread-$it" }, owned)
        }
    }

    private class ControlledOfflineCache<T>(initial: OfflineCacheEntry<T>? = null) : OfflineCache<T> {
        @Volatile
        var entry: OfflineCacheEntry<T>? = initial

        @Volatile
        var readStarted: CompletableDeferred<Unit>? = null

        @Volatile
        var readGate: CompletableDeferred<Unit>? = null

        val readCalls = AtomicInteger()
        val writeCalls = AtomicInteger()

        override suspend fun read(): OfflineCacheEntry<T>? {
            readCalls.incrementAndGet()
            readStarted?.complete(Unit)
            readGate?.await()
            return entry
        }

        override suspend fun write(data: T, storedAtMillis: Long) {
            writeCalls.incrementAndGet()
            entry = OfflineCacheEntry(data, storedAtMillis)
        }
    }

    private class FixedDispatchers(private val dispatcher: CoroutineDispatcher) : DuskDispatchers {
        override val main: CoroutineDispatcher get() = dispatcher
        override val mainImmediate: CoroutineDispatcher get() = dispatcher
        override val io: CoroutineDispatcher get() = dispatcher
        override val default: CoroutineDispatcher get() = dispatcher
    }
}
