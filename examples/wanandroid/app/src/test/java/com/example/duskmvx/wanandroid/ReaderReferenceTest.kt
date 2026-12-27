/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:07"
 * @version 2.11.3
 * @description 阅读路由与旧版兼容回归
 *
 * 验证长列表不占用返回栈，旧版路由仍可恢复教程顺序。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.PageKey
import com.example.duskmvx.wanandroid.core.WanFailure
import com.example.duskmvx.wanandroid.core.WanJson
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderReferenceTest {
    private val target = Article(7, "标题", "https://example.com/7", "作者")
    private val source = PageKey(Feed.ARTICLES, id = 9, query = "教程 / +", order = 1)

    @Test
    fun restoredPaneUsesCurrentTutorialBeforeHistoryAndFallback() {
        val reference = ReaderReference(target.copy(desc = "长摘要".repeat(5000)), source)
        val encoded = WanRoutes.encodeReference(reference)
        assertTrue(encoded.length < 512)
        val restored = requireNotNull(WanRoutes.decodeReference(encoded))
        assertEquals(source, restored.source)
        val fresh = target.copy(title = "页面新标题")
        val history = target.copy(title = "历史标题")
        val rows = listOf(target.copy(id = 6, link = "https://example.com/6"), fresh)
        val page = FeedState(items = rows, started = true)
        val offline = FeedState(started = true, error = WanFailure.Offline)

        assertEquals(ReaderDestination(fresh, rows), resolveReader(restored, page, listOf(history)))
        assertEquals(ReaderDestination(history), resolveReader(restored, offline, listOf(history)))
        assertEquals(ReaderDestination(target), resolveReader(restored, null, emptyList()))
        assertEquals(ReaderDestination(fresh), resolveReader(restored.copy(source = PageKey(Feed.HOME)), page, emptyList()))
    }

    @Test
    fun externalLinksAndCollectionEntriesKeepDistinctIdentitiesOffline() {
        val link = Article.linkEntry("链接", "https://example.com/p?q=a+b#中文", "作者")
        val other = link.copy(link = "https://example.com/other")
        val collection = target.copy(originId = 37, collectionEntry = true)
        for (entry in listOf(link, collection)) {
            val restored = requireNotNull(WanRoutes.decodeReference(WanRoutes.encodeReader(ReaderDestination(entry))))
            assertEquals(ReaderDestination(entry), resolveReader(restored, null, listOf(other, target)))
        }
    }

    @Test
    fun missingReferenceCanResolveAfterRefreshingItsSource() {
        val missing = ReaderReference(target.copy(link = ""), source)
        val unsafe = target.copy(link = "javascript:void(0)")
        assertNull(resolveReader(missing, null, listOf(unsafe)))
        assertNull(resolveReader(missing, FeedState(started = true), emptyList()))
        val loaded = FeedState(started = true, items = listOf(target))
        assertEquals(ReaderDestination(target, listOf(target)), resolveReader(missing, loaded, emptyList()))
    }

    @Test
    fun encodedReaderIsIndependentOfTutorialLength() {
        val rows = List(5000) { target.copy(id = it, link = "https://example.com/$it") }
        val small = WanRoutes.encodeReader(ReaderDestination(target, listOf(target)))
        val large = WanRoutes.encodeReader(ReaderDestination(target, rows))

        assertEquals(small.length, large.length)
        assertEquals(small, large)
        assertTrue(large.length < 512)
        assertEquals(ReaderDestination(target), WanRoutes.decodeReader(large))
    }

    @Test
    fun oldBase64RetainsOriginalRowsAndOrder() {
        val destination = ReaderDestination(target, listOf(target.copy(id = 6), target))
        val json = WanJson.encodeToString(ReaderDestination.serializer(), destination)
        val old = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())

        assertEquals(destination, WanRoutes.decodeReader(old))
        assertNull(WanRoutes.decodeReader("!"))
        assertNull(WanRoutes.decodeReader("e30"))
    }
}
