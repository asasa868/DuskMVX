/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:40
 * @version 2.11.3
 * @description: 验证正文读取和缓存的容量边界
 *
 * 通过本地响应、内存键值存储与可控时钟覆盖编码、淘汰和离线回退。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.OfflineDataSource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.testing.fakes.FakeDuskClock
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WanArticleLimitsTest {
    @Test
    fun chunkedOversizeIsNeverPublishedOrCached() = runTest {
        MockWebServer().use { server ->
            val store = FakeKeyValueStore()
            val reader = WanArticleReader(store, HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L))
            val article = Article(1, "正文", server.url("/article").toString())
            server.enqueue(MockResponse().setChunkedBody("x".repeat(ARTICLE_BYTES + 1), 8192))

            val resource = reader.resource(article)
            resource.start(this).join()

            assertNull("不允许把超限响应或截断前缀作为正文发布", resource.state.value.data)
            assertOversize(resource.state.value.error)
            assertEquals("确定性超限只请求一次", 1, server.requestCount)
            assertTrue(store.values.value.keys.none { it == legacyKey(article) })
        }
    }

    @Test
    fun exactLimitPublishesTheCompleteDocument() = runTest {
        MockWebServer().use { server ->
            val html = "<p>" + "x".repeat(ARTICLE_BYTES - 7) + "</p>"
            server.enqueue(MockResponse().setBody(html))
            val article = Article(1, "正文", server.url("/article").toString())
            val reader = WanArticleReader(FakeKeyValueStore(), HttpArticleContentSource { OkHttpClient() }, FakeDuskClock(1_000L))

            val resource = reader.resource(article)
            resource.start(this).join()

            assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
            assertEquals(html, resource.state.value.data?.html)
            assertNull(resource.state.value.error)
        }
    }

    @Test
    fun malformedUtf8IsReportedAsParseFailure() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(Buffer().write(byteArrayOf(0xC3.toByte(), 0x28))))
            val source = HttpArticleContentSource { OkHttpClient() }

            val result = runCatching { source.fetch(server.url("/bad").toString()) }

            assertEquals(WanFailure.Parse, result.exceptionOrNull())
        }
    }

    @Test
    fun persistedTotalEvictsLeastRecentlyReadAcrossCacheInstances() = runTest {
        val store = FakeKeyValueStore()
        val articles = (1..9).map { Article(it, "正文", "https://example.com/$it") }
        val html = "x".repeat(ARTICLE_BYTES - 128)
        for (article in articles.take(8)) {
            WanArticleCache(store, article).write(CachedArticle(article.link, article.title, html), 1_000L)
        }
        assertNotNull(WanArticleCache(store, articles.first()).read())
        val last = articles.last()

        WanArticleCache(store, last).write(CachedArticle(last.link, last.title, html), 1_001L)

        assertNotNull(WanArticleCache(store, articles.first()).read())
        assertNull(WanArticleCache(store, articles[1]).read())
        assertNotNull(WanArticleCache(store, last).read())
        assertTrue(articles.mapNotNull { store.read(legacyKey(it)) }.sumOf { it.encodeToByteArray().size } <= CACHE_BYTES)
    }

    @Test
    fun compressedBodyIsLimitedAfterDecoding() = runTest {
        MockWebServer().use { server ->
            val compressed = ByteArrayOutputStream().apply {
                GZIPOutputStream(this).use { it.write(ByteArray(ARTICLE_BYTES + 1) { 'x'.code.toByte() }) }
            }.toByteArray()
            assertTrue(compressed.size < ARTICLE_BYTES)
            server.enqueue(MockResponse().setHeader("Content-Encoding", "gzip").setBody(Buffer().write(compressed)))

            val error = runCatching { HttpArticleContentSource { OkHttpClient() }.fetch(server.url("/gzip").toString()) }
                .exceptionOrNull()

            assertOversize(error)
        }
    }

    @Test
    fun declaredOversizeReportsFailureEvenForDirectHttpSource() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("x".repeat(ARTICLE_BYTES + 1)))

            val error = runCatching { HttpArticleContentSource { OkHttpClient() }.fetch(server.url("/large").toString()) }
                .exceptionOrNull()

            assertOversize(error)
        }
    }

    @Test
    fun declaredCharsetAndByteOrderMarkPreserveWholeChineseText() = runTest {
        MockWebServer().use { server ->
            val html = "<p>完整的中文正文</p>"
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=GB18030")
                .setBody(Buffer().write(html.toByteArray(charset("GB18030")))))
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html; charset=iso-8859-1")
                .setBody(Buffer().write(byteArrayOf(0xFF.toByte(), 0xFE.toByte())).write(html.toByteArray(Charsets.UTF_16LE))))
            val source = HttpArticleContentSource { OkHttpClient() }

            assertEquals(html, source.fetch(server.url("/declared").toString()))
            assertEquals(html, source.fetch(server.url("/bom").toString()))
        }
    }

    @Test
    fun customSourceOversizeRetainsPriorCachedHtmlAndReportsFailure() = runTest {
        val store = FakeKeyValueStore()
        val clock = FakeDuskClock(1_000L)
        val article = Article(1, "正文", "https://example.com/a")
        val cached = CachedArticle(article.link, article.title, "<p>旧正文</p>", clock.nowMillis())
        store.write(legacyKey(article), WanJson.encodeToString(CachedArticle.serializer(), cached))
        var requests = 0
        val reader = WanArticleReader(store, { requests++; "中".repeat(ARTICLE_BYTES / 3 + 1) }, clock)

        val resource = reader.resource(article)
        resource.start(this).join()

        assertEquals(OfflineDataSource.CACHE, resource.state.value.source)
        assertEquals(cached, resource.state.value.data)
        assertOversize(resource.state.value.error)
        assertEquals(1, requests)
        assertEquals(cached, WanArticleCache(store, article).read()?.data)
    }

    @Test
    fun expiredEntriesAreRemovedWithFreshnessAndRetentionKeptSeparate() = runTest {
        val store = FakeKeyValueStore()
        val clock = FakeDuskClock(1_000L)
        val old = Article(1, "旧正文", "https://example.com/old")
        val fresh = Article(2, "新正文", "https://example.com/new")
        val reader = WanArticleReader(store, { throw WanFailure.Offline }, clock)
        WanArticleCache(store, old).write(CachedArticle(old.link, old.title, "<p>旧正文</p>"), clock.nowMillis())
        clock.advanceBy(WAN_ARTICLE_CACHE_RETENTION_MILLIS)

        val stale = reader.resource(old, OfflineStrategy.CACHE_FIRST)
        stale.start(this).join()
        assertEquals(OfflineDataSource.CACHE, stale.state.value.source)
        assertEquals(WanFailure.Offline, stale.state.value.error)
        assertNotNull(store.read(legacyKey(old)))

        clock.advanceBy(1)
        WanArticleCache(store, fresh).write(CachedArticle(fresh.link, fresh.title, "<p>新正文</p>"), clock.nowMillis())
        assertNull(store.read(legacyKey(old)))
        assertNotNull(store.read(legacyKey(fresh)))
        val afterRestart = WanArticleReader(store, { throw WanFailure.Offline }, clock).resource(old)
        afterRestart.start(this).join()
        assertNull(afterRestart.state.value.data)
        assertEquals(WanFailure.Offline, afterRestart.state.value.error)
    }

    @Test
    fun legacyKeyRespectsLinkWithHashCollisionAndKeepsMissingTimestampReadable() = runTest {
        val clock = FakeDuskClock(1_000L)
        val owner = Article(1, "正文", "https://example.com/Aa")
        val collision = Article(2, "其他正文", "https://example.com/BB")
        val legacy = """{"link":"${owner.link}","title":"正文","html":"<p>旧格式</p>"}"""
        val key = legacyKey(owner)
        val store = FakeKeyValueStore(mapOf(key to legacy))
        assertEquals(key, legacyKey(collision))

        val policy = WanArticleCachePolicy(store, owner, clock)
        assertNull(WanArticleCachePolicy(store, collision, clock).read())
        assertEquals("<p>旧格式</p>", policy.read()?.data?.html)
        assertEquals(legacy, store.read(key))
        clock.advanceBy(WAN_ARTICLE_CACHE_RETENTION_MILLIS + 1)
        assertNull(policy.read())
        assertNull(store.read(key))
    }

    @Test
    fun legacyCacheWriteKeepsLinkValidationOnRead() = runTest {
        val owner = Article(1, "正文", "https://example.com/Aa")
        val collision = Article(2, "其他正文", "https://example.com/BB")
        val store = FakeKeyValueStore()
        val data = CachedArticle(owner.link, owner.title, "<p>完整正文</p>", 1_000L)

        WanArticleCache(store, collision).write(data, data.storedAtMillis)

        assertNull(WanArticleCache(store, collision).read())
        assertEquals(data, WanArticleCache(store, owner).read()?.data)

        val before = store.values.value.toMap()
        val other = data.copy(link = collision.link, title = collision.title)
        assertTrue(runCatching { WanArticleCache(store, collision).write(other, 2_000L) }.isFailure)
        assertEquals(before, store.values.value)
        assertEquals(data, WanArticleCache(store, owner).read()?.data)
    }

    @Test
    fun corruptOrOversizeLegacyEntriesAreDiscardedAndCanBeRefetched() = runTest {
        val corrupt = Article(1, "正文", "https://example.com/corrupt")
        val large = Article(2, "正文", "https://example.com/large")
        val store = FakeKeyValueStore(mapOf(
            legacyKey(corrupt) to "{",
            legacyKey(large) to WanJson.encodeToString(
                CachedArticle.serializer(), CachedArticle(large.link, large.title, "中".repeat(ARTICLE_BYTES / 3 + 1)),
            ),
        ))
        val clock = FakeDuskClock(1_000L)
        assertNull(WanArticleCachePolicy(store, corrupt, clock).read())
        assertNull(WanArticleCachePolicy(store, large, clock).read())
        assertNull(store.read(legacyKey(corrupt)))
        assertNull(store.read(legacyKey(large)))

        val reader = WanArticleReader(store, { "<p>恢复后的完整正文</p>" }, clock)
        val resource = reader.resource(corrupt)
        resource.start(this).join()

        assertEquals(OfflineDataSource.NETWORK, resource.state.value.source)
        assertEquals("<p>恢复后的完整正文</p>", resource.state.value.data?.html)
        assertNull(resource.state.value.error)
    }

    @Test
    fun simultaneousWritesRespectEntryCapAndKeepOtherKeys() = runTest {
        val backing = FakeKeyValueStore(mapOf("profile" to "保留"))
        val store = object : KeyValueStore by backing {
            override suspend fun read(key: String): String? = backing.read(key).also { yield() }
        }
        val entries = (1..WAN_ARTICLE_CACHE_MAX_ENTRIES + 6).map { Article(it, "正文", "https://example.com/$it") }

        entries.map { article ->
            async { WanArticleCache(store, article).write(CachedArticle(article.link, article.title, "<p>正文</p>"), 1_000L) }
        }.awaitAll()

        assertEquals(WAN_ARTICLE_CACHE_MAX_ENTRIES, backing.values.value.keys.count { it.startsWith("reader:") })
        assertEquals("保留", store.read("profile"))
    }

    private fun assertOversize(error: Throwable?) {
        assertTrue("超限必须是可识别的业务失败", error is WanFailure.Business)
        assertEquals(WAN_ARTICLE_TOO_LARGE_CODE, (error as WanFailure.Business).code)
    }

    private fun legacyKey(article: Article) = "reader:" + Integer.toHexString(article.link.hashCode())

    private companion object {
        const val ARTICLE_BYTES = 1024 * 1024
        const val CACHE_BYTES = 8 * ARTICLE_BYTES
    }
}
