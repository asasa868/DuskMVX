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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 深链解析状态机回归。 */
class WanArticleRouteTest {
    private fun row(id: Int) = Article(id, "文章$id", "https://example.com/$id")

    @Test
    fun historyHitResolvesWithoutWaitingForHome() {
        val article = Article(7, "历史文章", "https://example.com/7")
        val state = resolveWanArticleRoute(7, listOf(article), FeedState(started = true, error = WanFailure.Offline))
        assertEquals(WanArticleRouteState.Found(article), state)
    }

    @Test
    fun homeFeedHitResolvesWhenHistoryMisses() {
        val state = resolveWanArticleRoute(
            3,
            emptyList(),
            FeedState(items = listOf(row(3)), started = true),
        )
        assertEquals(WanArticleRouteState.Found(Article(3, "文章3", "https://example.com/3")), state)
    }

    @Test
    fun homeNotStartedOrLoadingReportsLoading() {
        assertEquals(WanArticleRouteState.Loading, resolveWanArticleRoute(3, emptyList(), null))
        assertEquals(WanArticleRouteState.Loading, resolveWanArticleRoute(3, emptyList(), FeedState()))
        assertEquals(
            WanArticleRouteState.Loading,
            resolveWanArticleRoute(3, emptyList(), FeedState(started = true, loading = true)),
        )
    }

    @Test
    fun homeFailureReportsRetryableFailure() {
        val state = resolveWanArticleRoute(
            3,
            emptyList(),
            FeedState(started = true, error = WanFailure.Business(-1, "首页服务繁忙")),
        )
        assertEquals(WanArticleRouteState.Failed("首页服务繁忙"), state)
    }

    @Test
    fun loadedHomeWithoutMatchReportsMissing() {
        val state = resolveWanArticleRoute(
            3,
            emptyList(),
            FeedState(items = listOf(row(1), row(2)), started = true),
        )
        assertTrue(state is WanArticleRouteState.Missing)
        assertTrue((state as WanArticleRouteState.Missing).message.contains("3"))
    }

    @Test
    fun loadedEmptyHomeReportsMissingWithReloadHint() {
        val state = resolveWanArticleRoute(3, emptyList(), FeedState(started = true))
        assertEquals(WanArticleRouteState.Missing("首页暂无文章，请重新加载"), state)
    }

    @Test
    fun historyAddedLaterResolvesOnReparse() {
        val home = FeedState(items = listOf(row(1)), started = true)
        assertTrue(resolveWanArticleRoute(9, emptyList(), home) is WanArticleRouteState.Missing)
        val added = Article(9, "随后打开的旧文章", "https://example.com/9")
        assertEquals(WanArticleRouteState.Found(added), resolveWanArticleRoute(9, listOf(added), home))
    }

    @Test
    fun unparseableHomeRowFallsBackToMissingInsteadOfCrashing() {
        val bad = com.example.duskmvx.wanandroid.core.Todo(id = 0)
        val state = resolveWanArticleRoute(5, emptyList(), FeedState(items = listOf(bad), started = true))
        assertTrue(state is WanArticleRouteState.Missing)
    }
}
