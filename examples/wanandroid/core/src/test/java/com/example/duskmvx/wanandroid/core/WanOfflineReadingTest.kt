/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.1.0
 * @description: 正文离线缓存回归
 *
 * 覆盖缓存命中、TTL 过期与离线回退：时间全部来自假时钟，不依赖真实网络与系统时间。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 正文缓存的写入、命中与离线回退。 */
@OptIn(ExperimentalCoroutinesApi::class)
class WanOfflineReadingTest {
    private val store = FakeKeyValueStore()
    private val clock = FakeDuskClock(1_000L)
    private val article = Article(7, "文章", "https://example.com/article")

    @Test
    fun onlineLoadWritesCacheAndOfflineRefreshKeepsCachedHtml() = runTest {
        var html = "<p>第一次正文</p>"
        var offline = false
        val reader = WanArticleReader(store, { if (offline) throw WanFailure.Offline else html }, clock)
        val resource = reader.resource(article)

        resource.start(this).join()
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertEquals(html, resource.state.value.data?.html)
        assertTrue("正文必须写入键值缓存", store.values.value.keys.any { it.startsWith("reader:") })

        html = "<p>第二次正文</p>"
        offline = true
        resource.refresh(this).join()
        val state = resource.state.value
        assertEquals("断网时保留上一次正文", "<p>第一次正文</p>", state.data?.html)
        assertEquals(OfflineDataSource.CACHE, state.source)
        assertEquals(WanFailure.Offline, state.error)
        assertNotNull(state.updatedAtMillis)
    }

    @Test
    fun cacheExpiresAfterTtlOnlyForCacheFirstStrategy() = runTest {
        val cache = WanArticleCache(store, article)
        cache.write(CachedArticle(article.link, article.title, "<p>缓存正文</p>"), clock.nowMillis())
        var fetches = 0
        val fetcher: suspend () -> CachedArticle = {
            fetches++
            CachedArticle(article.link, article.title, "<p>网络正文</p>")
        }

        clock.advanceBy(TTL_MILLIS - 1)
        val fresh = OfflineFirstResource(cache, fetcher, OfflineStrategy.CACHE_FIRST, TTL_MILLIS, clock)
        fresh.start(this).join()
        assertEquals("未过期时直接命中缓存", 0, fetches)
        assertEquals(OfflineDataSource.CACHE, fresh.state.value.source)

        clock.advanceBy(2L)
        val expired = OfflineFirstResource(WanArticleCache(store, article), fetcher, OfflineStrategy.CACHE_FIRST, TTL_MILLIS, clock)
        expired.start(this).join()
        assertEquals("超过 TTL 后必须请求网络", 1, fetches)
        assertEquals(OfflineDataSource.NETWORK, expired.state.value.source)
    }

    @Test
    fun staleWhileRevalidatePublishesCacheBeforeNetwork() = runTest {
        WanArticleCache(store, article).write(CachedArticle(article.link, article.title, "<p>旧正文</p>"), clock.nowMillis())
        val gate = CompletableDeferred<Unit>()
        var fetches = 0
        val resource = OfflineFirstResource(
            WanArticleCache(store, article),
            {
                fetches++
                gate.await()
                CachedArticle(article.link, article.title, "<p>新正文</p>")
            },
            OfflineStrategy.STALE_WHILE_REVALIDATE,
            TTL_MILLIS,
            clock,
        )
        resource.start(this)
        runCurrent()
        // 缓存先发布，界面无需等待网络即可展示正文。
        assertEquals("<p>旧正文</p>", resource.state.value.data?.html)
        assertEquals(OfflineDataSource.CACHE, resource.state.value.source)
        assertTrue(resource.state.value.isRefreshing)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, fetches)
        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertEquals("<p>新正文</p>", resource.state.value.data?.html)
    }

    @Test
    fun cachedResourcesEvictLeastRecentlyUsedWhenOverCapacity() {
        val reader = WanArticleReader(store, { "<p>$it</p>" }, clock, maxResources = 2)
        val first = Article(1, "文章一", "https://example.com/1")
        val second = Article(2, "文章二", "https://example.com/2")
        val third = Article(3, "文章三", "https://example.com/3")

        val firstResource = reader.resource(first)
        val secondResource = reader.resource(second)
        assertEquals(2, reader.cachedResourceCount())
        assertSame("命中复用同一资源并刷新最近使用顺序", firstResource, reader.resource(first))

        reader.resource(third)
        assertEquals("超过上限后淘汰最久未使用的资源", 2, reader.cachedResourceCount())
        assertSame("最近命中的资源仍保留", firstResource, reader.resource(first))
        val secondAgain = reader.resource(second)
        assertNotSame("被淘汰的文章重新创建资源", secondResource, secondAgain)
        assertEquals(2, reader.cachedResourceCount())
    }

    private companion object {
        /** 与实现一致的缓存有效期。 */
        const val TTL_MILLIS: Long = 24 * 60 * 60 * 1000L
    }
}
