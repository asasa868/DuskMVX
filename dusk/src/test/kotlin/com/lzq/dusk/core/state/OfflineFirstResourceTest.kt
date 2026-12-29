/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:20
 * @version 2.1.0
 * @description: 离线优先单资源加载测试
 *
 * 覆盖三种策略、TTL 过期与边界、单飞刷新、网络失败回退、缓存读写异常、重试接入与取消穿透；
 * 时间全部由测试时钟驱动，协程等待走虚拟时间。
 */
package com.lzq.dusk.core.state

import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineCacheEntry
import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.state.RetryPolicy
import com.lzq.dusk.testing.fakes.FakeDuskClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** 可注入读写失败的测试缓存。 */
private class FakeOfflineCache<T>(var entry: OfflineCacheEntry<T>? = null) : OfflineCache<T> {
    var readFailure: Throwable? = null
    var writeFailure: Throwable? = null
    var writes: Int = 0
    var readStarted: CompletableDeferred<Unit>? = null
    var readGate: CompletableDeferred<Unit>? = null

    override suspend fun read(): OfflineCacheEntry<T>? {
        readStarted?.complete(Unit)
        readGate?.await()
        readFailure?.let { throw it }
        return entry
    }

    override suspend fun write(data: T, storedAtMillis: Long) {
        writeFailure?.let { throw it }
        writes++
        entry = OfflineCacheEntry(data, storedAtMillis)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineFirstResourceTest {

    @Test
    fun cacheFirstServesFreshCacheWithoutNetwork() = runTest {
        val clock = FakeDuskClock(1_000L)
        val cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 500L))
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { fetches++; "网络" },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = clock,
        )

        val job = resource.start(this)
        advanceUntilIdle()

        assertTrue("任务应已完成", job.isCompleted)
        assertEquals("缓存未过期应直接使用缓存", "缓存", resource.state.value.data)
        assertEquals("数据来源应为缓存", OfflineDataSource.CACHE, resource.state.value.source)
        assertEquals("缓存时间应原样暴露", 500L, resource.state.value.updatedAtMillis)
        assertEquals("缓存未过期不应请求网络", 0, fetches)
        assertEquals("不应重写缓存", 0, cache.writes)
        assertFalse("加载结束应清除刷新标记", resource.state.value.isRefreshing)
        assertNull("成功路径不应带错误", resource.state.value.error)
    }

    @Test
    fun cacheFirstKeepsCacheAtTtlBoundaryAndRefreshesAfterwards() = runTest {
        var freshFetches = 0
        val fresh = OfflineFirstResource(
            cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 500L)),
            fetcher = { freshFetches++; "网络" },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_500L),
        )
        fresh.start(this)
        advanceUntilIdle()
        assertEquals("刚好等于 TTL 视为未过期", 0, freshFetches)
        assertEquals("应保留缓存数据", "缓存", fresh.state.value.data)

        var expiredFetches = 0
        val expired = OfflineFirstResource(
            cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 500L)),
            fetcher = { expiredFetches++; "网络" },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_501L),
        )
        expired.start(this)
        advanceUntilIdle()
        assertEquals("超过 TTL 应请求网络", 1, expiredFetches)
        assertEquals("应覆盖为网络数据", "网络", expired.state.value.data)
        assertEquals("数据来源应为网络", OfflineDataSource.NETWORK, expired.state.value.source)
    }

    @Test
    fun cacheFirstPublishesExpiredCacheBeforeRefreshing() = runTest {
        val gate = CompletableDeferred<String>()
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(OfflineCacheEntry("旧缓存", 0L)),
            fetcher = { gate.await() },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(2_000L),
        )

        resource.start(this)
        runCurrent()

        assertEquals("过期后应先发布缓存", "旧缓存", resource.state.value.data)
        assertEquals("来源应为缓存", OfflineDataSource.CACHE, resource.state.value.source)
        assertTrue("后台刷新中", resource.state.value.isRefreshing)

        gate.complete("新网络")
        advanceUntilIdle()
        assertEquals("刷新后应使用网络数据", "新网络", resource.state.value.data)
        assertEquals("来源应切换为网络", OfflineDataSource.NETWORK, resource.state.value.source)
    }

    @Test
    fun staleWhileRevalidatePublishesCacheThenNetwork() = runTest {
        val gate = CompletableDeferred<String>()
        val clock = FakeDuskClock(100L)
        val cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 0L))
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { gate.await() },
            strategy = OfflineStrategy.STALE_WHILE_REVALIDATE,
            ttlMillis = 1_000L,
            clock = clock,
        )

        resource.start(this)
        runCurrent()
        assertEquals("即使缓存未过期也应先发布缓存", "缓存", resource.state.value.data)
        assertEquals("来源应为缓存", OfflineDataSource.CACHE, resource.state.value.source)
        assertTrue("应同时标记后台刷新", resource.state.value.isRefreshing)

        gate.complete("网络")
        advanceUntilIdle()
        assertEquals("刷新完成应覆盖缓存", "网络", resource.state.value.data)
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertEquals("缓存写入时间应为当前时钟", 100L, resource.state.value.updatedAtMillis)
        assertEquals("成功刷新应写回缓存", 1, cache.writes)
    }

    @Test
    fun networkFirstFallsBackToCacheOnFailure() = runTest {
        val cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 42L))
        val error = IOException("断网")
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { fetches++; throw error },
            strategy = OfflineStrategy.NETWORK_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(10_000L),
        )

        resource.start(this)
        advanceUntilIdle()

        assertEquals("应按默认重试策略尝试 3 次", 3, fetches)
        assertEquals("网络失败应回退缓存", "缓存", resource.state.value.data)
        assertEquals("来源应为缓存", OfflineDataSource.CACHE, resource.state.value.source)
        assertEquals("缓存时间应保留", 42L, resource.state.value.updatedAtMillis)
        assertSame("错误应原样暴露", error, resource.state.value.error)
        assertFalse("失败后应清除刷新标记", resource.state.value.isRefreshing)
    }

    @Test
    fun networkFailureWithoutCacheExposesError() = runTest {
        val error = IOException("断网")
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(),
            fetcher = { throw error },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(1_000L),
        )

        resource.start(this)
        advanceUntilIdle()

        assertNull("无缓存时不应有数据", resource.state.value.data)
        assertNull("无缓存时来源为空", resource.state.value.source)
        assertSame("应暴露网络错误", error, resource.state.value.error)
        assertFalse("结束后不应仍在刷新", resource.state.value.isRefreshing)
    }

    @Test
    fun retryPolicyIsAppliedBeforePublishingNetworkValue() = runTest {
        var attempts = 0
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(),
            fetcher = {
                attempts++
                if (attempts < 3) throw IOException("第 $attempts 次失败") else "网络"
            },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(5_000L),
            retryPolicy = RetryPolicy(
                maxAttempts = 3,
                initialDelayMillis = 100L,
                maxDelayMillis = 1_000L,
                multiplier = 2.0,
                jitterRatio = 0.0,
            ),
        )

        resource.start(this)
        advanceUntilIdle()

        assertEquals("应重试到第三次成功", 3, attempts)
        assertEquals("应发布网络结果", "网络", resource.state.value.data)
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertNull("成功路径不应带错误", resource.state.value.error)
    }

    @Test
    fun cacheWriteFailureKeepsNetworkValueAndExposesError() = runTest {
        val cache = FakeOfflineCache<String>().apply {
            writeFailure = IOException("写缓存失败")
        }
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { "网络" },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(1_000L),
        )

        resource.start(this)
        advanceUntilIdle()

        assertEquals("缓存写入失败不得覆盖网络结果", "网络", resource.state.value.data)
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertNotNull("缓存写入失败应暴露在错误中", resource.state.value.error)
        assertTrue("错误应为缓存写入异常", resource.state.value.error is IOException)
    }

    @Test
    fun cacheReadFailureDoesNotDropNetworkValue() = runTest {
        val cache = FakeOfflineCache<String>().apply {
            readFailure = IOException("读缓存失败")
        }
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { "网络" },
            strategy = OfflineStrategy.STALE_WHILE_REVALIDATE,
            clock = FakeDuskClock(1_000L),
        )

        resource.start(this)
        advanceUntilIdle()

        assertEquals("缓存读取失败不应影响网络结果", "网络", resource.state.value.data)
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertNull("网络成功后不应保留缓存读取错误", resource.state.value.error)
    }

    @Test
    fun concurrentRefreshReusesSingleInFlightJob() = runTest {
        val gate = CompletableDeferred<String>()
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(),
            fetcher = { fetches++; gate.await() },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(0L),
        )

        val first = resource.refresh(this)
        val second = resource.refresh(this)
        assertSame("并发刷新应复用同一任务", first, second)

        runCurrent()
        assertEquals("单飞只应发起一次网络请求", 1, fetches)

        gate.complete("网络")
        advanceUntilIdle()
        assertTrue("任务应完成", first.isCompleted)

        val third = resource.refresh(this)
        advanceUntilIdle()
        assertEquals("完成后的刷新应发起新任务", 2, fetches)
        assertTrue("新任务应独立完成", third.isCompleted)
    }

    @Test
    fun startAndRefreshDuringCacheReadUpgradeToSingleNetworkFetch() = runTest {
        val readStarted = CompletableDeferred<Unit>()
        val readGate = CompletableDeferred<Unit>()
        val cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 900L)).apply {
            this.readStarted = readStarted
            this.readGate = readGate
        }
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { fetches++; "网络" },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_000L),
        )

        val startJob = resource.start(this)
        runCurrent()
        assertTrue("start 应进入缓存读取", readStarted.isCompleted)

        val refreshJob = resource.refresh(this)
        assertSame("缓存阶段收到 refresh 应升级并复用同一任务", startJob, refreshJob)
        readGate.complete(Unit)
        advanceUntilIdle()

        assertEquals("升级后只能发起一次网络请求", 1, fetches)
        assertEquals("网络", resource.state.value.data)
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertEquals("成功刷新应写回缓存", 1, cache.writes)
        assertFalse(resource.state.value.isRefreshing)
    }

    @Test
    fun concurrentRefreshOnFreshCacheSharesOneForcedNetworkFetch() = runTest {
        val fetchGate = CompletableDeferred<String>()
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 900L)),
            fetcher = { fetches++; fetchGate.await() },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_000L),
        )

        val first = resource.refresh(this)
        val second = resource.refresh(this)
        assertSame("并发 refresh 应共享同一任务", first, second)
        runCurrent()
        assertEquals("并发 refresh 只应发起一次网络请求", 1, fetches)

        fetchGate.complete("网络")
        advanceUntilIdle()
        assertEquals("网络", resource.state.value.data)
        assertFalse(resource.state.value.isRefreshing)
    }

    @Test
    fun refreshDuringNetworkFetchReusesTaskWithoutSecondRequest() = runTest {
        val fetchGate = CompletableDeferred<String>()
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(OfflineCacheEntry("过期缓存", 0L)),
            fetcher = { fetches++; fetchGate.await() },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(2_000L),
        )

        val startJob = resource.start(this)
        runCurrent()
        assertEquals("首次 start 应已发起网络请求", 1, fetches)

        val refreshJob = resource.refresh(this)
        assertSame("网络请求已发出时 refresh 应直接复用", startJob, refreshJob)
        fetchGate.complete("网络")
        advanceUntilIdle()

        assertEquals("已发出的网络请求不得重复", 1, fetches)
        assertEquals("网络", resource.state.value.data)
    }

    @Test
    fun canceledFirstTaskCannotOverwriteNewTaskOrClearItsRefreshingState() = runTest {
        val staleGate = CompletableDeferred<String>()
        val freshGate = CompletableDeferred<String>()
        var fetches = 0
        val cache = FakeOfflineCache<String>()
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = {
                fetches++
                when (fetches) {
                    1 -> withContext(NonCancellable) { staleGate.await() }
                    else -> freshGate.await()
                }
            },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(0L),
        )

        val first = resource.start(this)
        runCurrent()
        assertEquals(1, fetches)
        first.cancel()

        try {
            val second = resource.refresh(this)
            runCurrent()
            assertEquals("已取消任务不应阻止新任务启动", 2, fetches)
            assertTrue("新任务应处于刷新中", resource.state.value.isRefreshing)

            staleGate.complete("旧结果")
            runCurrent()
            assertTrue("旧任务迟到不得清除新任务刷新标记", resource.state.value.isRefreshing)
            assertNull("旧任务迟到不得写入状态", resource.state.value.data)
            assertEquals("旧任务迟到不得写缓存", 0, cache.writes)

            freshGate.complete("新结果")
            advanceUntilIdle()
            assertEquals("新结果应生效", "新结果", resource.state.value.data)
            assertEquals("只应写入新结果", 1, cache.writes)
            assertFalse(resource.state.value.isRefreshing)
            assertTrue("旧任务应已完成", first.isCompleted)
            assertTrue("新任务应已完成", second.isCompleted)
        } finally {
            staleGate.complete("旧结果")
            freshGate.complete("新结果")
            runCurrent()
        }
    }

    @Test
    fun refreshFailureKeepsOldCachedData() = runTest {
        val cache = FakeOfflineCache<String>()
        val error = IOException("刷新失败")
        var fetches = 0
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = {
                fetches++
                if (fetches == 1) "旧网络" else throw error
            },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(1_000L),
            retryPolicy = RetryPolicy(maxAttempts = 1),
        )

        resource.start(this)
        advanceUntilIdle()
        assertEquals("旧网络", resource.state.value.data)

        resource.refresh(this)
        advanceUntilIdle()

        assertEquals("刷新失败必须保留旧数据", "旧网络", resource.state.value.data)
        assertEquals("刷新失败后回退到缓存来源", OfflineDataSource.CACHE, resource.state.value.source)
        assertEquals(1_000L, resource.state.value.updatedAtMillis)
        assertSame("刷新错误应暴露", error, resource.state.value.error)
        assertFalse("失败后应清除刷新标记", resource.state.value.isRefreshing)
    }

    @Test
    fun refreshForcesNetworkEvenWhenCacheIsFresh() = runTest {
        var fetches = 0
        val cache = FakeOfflineCache<String>(OfflineCacheEntry("缓存", 900L))
        val resource = OfflineFirstResource(
            cache = cache,
            fetcher = { fetches++; "网络" },
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 1_000L,
            clock = FakeDuskClock(1_000L),
        )

        resource.start(this)
        advanceUntilIdle()
        assertEquals("start 不应请求网络", 0, fetches)

        resource.refresh(this)
        advanceUntilIdle()
        assertEquals("refresh 应强制请求网络", 1, fetches)
        assertEquals("应覆盖为网络数据", "网络", resource.state.value.data)
    }

    @Test
    fun cancellationPropagatesAndClearsRefreshingFlag() = runTest {
        val resource = OfflineFirstResource(
            cache = FakeOfflineCache<String>(),
            fetcher = { awaitCancellation() },
            strategy = OfflineStrategy.NETWORK_FIRST,
            clock = FakeDuskClock(0L),
        )

        val job = resource.start(this)
        runCurrent()
        assertTrue("加载中应标记刷新", resource.state.value.isRefreshing)

        job.cancelAndJoin()
        advanceUntilIdle()

        assertTrue("取消应立即穿透", job.isCancelled)
        assertFalse("取消后应清除刷新标记", resource.state.value.isRefreshing)
        assertNull("取消不应被当作加载错误", resource.state.value.error)
    }

    @Test
    fun negativeTtlIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            OfflineFirstResource(
                cache = FakeOfflineCache<String>(),
                fetcher = { "网络" },
                ttlMillis = -1L,
                clock = FakeDuskClock(0L),
            )
        }
    }
}
