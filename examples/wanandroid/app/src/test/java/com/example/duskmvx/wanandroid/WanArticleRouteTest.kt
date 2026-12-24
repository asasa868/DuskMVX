/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:35
 * @version 2.11.0
 * @description: 深链文章解析状态回归
 *
 * 覆盖浏览记录命中、首页命中、首页未开始/加载中、加载失败与已加载无匹配等状态，
 * 以及浏览记录后续新增后重新解析，确保深链页不会永久停在加载占位。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.WanFailure
import com.example.duskmvx.wanandroid.core.WanJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 深链解析状态机回归。 */
class WanArticleRouteTest {
    private val parse: (JsonObject) -> Article? = { row ->
        val id = row["id"]?.jsonPrimitive?.intOrNull ?: 0
        if (id > 0) Article(id, "文章$id", "https://example.com/$id") else null
    }

    private fun row(id: Int): JsonObject = WanJson.parseToJsonElement("""{"id":$id}""").jsonObject

    @Test
    fun historyHitResolvesWithoutWaitingForHome() {
        val article = Article(7, "历史文章", "https://example.com/7")
        val state = resolveWanArticleRoute(7, listOf(article), FeedState(started = true, error = WanFailure.Offline), parse)
        assertEquals(WanArticleRouteState.Found(article), state)
    }

    @Test
    fun homeFeedHitResolvesWhenHistoryMisses() {
        val state = resolveWanArticleRoute(
            3,
            emptyList(),
            FeedState(items = listOf(row(3)), started = true),
            parse,
        )
        assertEquals(WanArticleRouteState.Found(Article(3, "文章3", "https://example.com/3")), state)
    }

    @Test
    fun homeNotStartedOrLoadingReportsLoading() {
        assertEquals(WanArticleRouteState.Loading, resolveWanArticleRoute(3, emptyList(), null, parse))
        assertEquals(WanArticleRouteState.Loading, resolveWanArticleRoute(3, emptyList(), FeedState(), parse))
        assertEquals(
            WanArticleRouteState.Loading,
            resolveWanArticleRoute(3, emptyList(), FeedState(started = true, loading = true), parse),
        )
    }

    @Test
    fun homeFailureReportsRetryableFailure() {
        val state = resolveWanArticleRoute(
            3,
            emptyList(),
            FeedState(started = true, error = WanFailure.Business(-1, "首页服务繁忙")),
            parse,
        )
        assertEquals(WanArticleRouteState.Failed("首页服务繁忙"), state)
    }

    @Test
    fun loadedHomeWithoutMatchReportsMissing() {
        val state = resolveWanArticleRoute(
            3,
            emptyList(),
            FeedState(items = listOf(row(1), row(2)), started = true),
            parse,
        )
        assertTrue(state is WanArticleRouteState.Missing)
        assertTrue((state as WanArticleRouteState.Missing).message.contains("3"))
    }

    @Test
    fun loadedEmptyHomeReportsMissingWithReloadHint() {
        val state = resolveWanArticleRoute(3, emptyList(), FeedState(started = true), parse)
        assertEquals(WanArticleRouteState.Missing("首页暂无文章，请重新加载"), state)
    }

    @Test
    fun historyAddedLaterResolvesOnReparse() {
        val home = FeedState(items = listOf(row(1)), started = true)
        assertTrue(resolveWanArticleRoute(9, emptyList(), home, parse) is WanArticleRouteState.Missing)
        val added = Article(9, "随后打开的旧文章", "https://example.com/9")
        assertEquals(WanArticleRouteState.Found(added), resolveWanArticleRoute(9, listOf(added), home, parse))
    }

    @Test
    fun unparseableHomeRowFallsBackToMissingInsteadOfCrashing() {
        val bad = WanJson.parseToJsonElement("""{"id":0}""").jsonObject
        val state = resolveWanArticleRoute(5, emptyList(), FeedState(items = listOf(bad), started = true), parse)
        assertTrue(state is WanArticleRouteState.Missing)
    }
}
