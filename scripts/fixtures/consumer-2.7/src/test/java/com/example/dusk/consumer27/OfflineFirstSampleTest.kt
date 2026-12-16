/**
 * @projectName com.example.dusk.consumer27
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.7.0
 * @description: 外部消费夹具单元测试
 *
 * 用假时钟与内存键值存储验证离线优先的三条策略、TTL、错误回退与重试，
 * 全部为纯 JVM 用例，不依赖 Robolectric 或真机。
 */
package com.example.dusk.consumer27

import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.state.RetryPolicy
import com.lzq.dusk.core.util.DuskVersion
import com.lzq.dusk.storage.keyvalue.KeyValueStoreFeatureFlagStore
import com.lzq.dusk.storage.keyvalue.MemoryKeyValueStore
import com.lzq.dusk.testing.fakes.FakeDuskClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 离线优先、重试与功能开关的外部消费用例。 */
class OfflineFirstSampleTest {
    @Test
    fun singleCoordinateMatchesPublishedVersion() {
        // 坐标的组名与制品名由测试独立写死，改错坐标会直接失败，不能再用同一属性自比较。
        val coordinate = requireNotNull(System.getProperty("duskCoordinate"))
        val parts = coordinate.split(':')
        assertEquals(3, parts.size)
        // 主库坐标形态随渠道不同：JitPack 多模块仓库是 com.github.asasa868.DuskMVX:dusk，
        // 候选仓库与 Maven Central 是 com.github.asasa868:DuskMVX / io.github.asasa868:Dusk。
        assertTrue(parts[0] in setOf("com.github.asasa868", "com.github.asasa868.DuskMVX", "io.github.asasa868"))
        assertTrue(parts[1] in setOf("DuskMVX", "dusk", "Dusk"))
        assertFalse(coordinate.endsWith(":ksp"))
        val consumerVersion = requireNotNull(System.getProperty("duskVersion"))
        assertEquals(PublishedVersion.runtimeVersion(consumerVersion, "2.7.0"), DuskVersion.CURRENT)
    }

    @Test
    fun cacheFirstSkipsNetworkWhenCacheIsFresh() = runBlocking {
        val store = MemoryKeyValueStore()
        val clock = FakeDuskClock(1_000L)
        JsonArticleCache(store).write(Article(1L, "缓存标题", "旧内容"), 900L)
        var fetchCount = 0
        val resource = cachedArticleResource(
            store = store,
            clock = clock,
            strategy = OfflineStrategy.CACHE_FIRST,
            ttlMillis = 60_000L,
            retryPolicy = RetryPolicy(maxAttempts = 1, initialDelayMillis = 0L),
            fetch = {
                fetchCount++
                Article(1L, "网络标题", "新内容")
            },
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            resource.start(scope).join()
            val state = resource.state.value
            assertEquals(OfflineDataSource.CACHE, state.source)
            assertEquals("缓存标题", state.data?.title)
            assertEquals(0, fetchCount)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun staleWhileRevalidatePublishesCacheThenNetwork() = runBlocking {
        val store = MemoryKeyValueStore()
        val clock = FakeDuskClock(1_000L)
        JsonArticleCache(store).write(Article(1L, "缓存标题", "旧内容"), 900L)
        var fetchCount = 0
        val resource = articleResource(
            store = store,
            clock = clock,
            fetch = {
                fetchCount++
                Article(1L, "网络标题", "新内容")
            },
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            resource.refresh(scope).join()
            val state = resource.state.value
            assertEquals(OfflineDataSource.NETWORK, state.source)
            assertEquals("网络标题", state.data?.title)
            assertEquals(1, fetchCount)
            assertEquals("网络标题", JsonArticleCache(store).read()?.data?.title)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun networkFirstFallsBackToCacheOnFailure() = runBlocking {
        val store = MemoryKeyValueStore()
        val clock = FakeDuskClock(1_000L)
        JsonArticleCache(store).write(Article(2L, "离线标题", "缓存内容"), 900L)
        val resource = cachedArticleResource(
            store = store,
            clock = clock,
            strategy = OfflineStrategy.NETWORK_FIRST,
            ttlMillis = 60_000L,
            retryPolicy = RetryPolicy(maxAttempts = 1, initialDelayMillis = 0L),
            fetch = { error("模拟断网") },
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            resource.refresh(scope).join()
            val state = resource.state.value
            assertEquals(OfflineDataSource.CACHE, state.source)
            assertEquals("离线标题", state.data?.title)
            assertNotNull(state.error)
            assertFalse(state.isRefreshing)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun retryPolicyRetriesUntilSuccess() = runBlocking {
        val policy = RetryPolicy(
            maxAttempts = 3,
            initialDelayMillis = 0L,
            multiplier = 1.0,
            jitterRatio = 0.0,
        )
        var lastAttempt = 0
        val value = policy.execute { attempt ->
            lastAttempt = attempt
            if (attempt < 3) error("第 $attempt 次失败") else "成功"
        }
        assertEquals(3, lastAttempt)
        assertEquals("成功", value)
    }

    @Test
    fun debugOverrideWinsOverRemoteAndCache() = runBlocking {
        val store = MemoryKeyValueStore()
        val clock = FakeDuskClock(2_000L)
        val flags = remoteFeatureFlags(
            store = store,
            clock = clock,
            defaults = mapOf("offline_reading" to "true"),
            fetch = { mapOf("offline_reading" to "false") },
        )
        flags.load()
        assertFalse(flags.boolean("offline_reading", default = true))
        flags.override("offline_reading", "true")
        assertTrue(flags.boolean("offline_reading", default = false))
        flags.override("offline_reading", null)
        assertFalse(flags.boolean("offline_reading", default = true))
        assertEquals(
            mapOf("offline_reading" to "false"),
            KeyValueStoreFeatureFlagStore(store, "consumer27.flags").read(),
        )
    }
}
