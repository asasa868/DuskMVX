/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:00
 * @version 2.11.0
 * @description: 深链文章页的解析状态
 *
 * 按编号先在浏览记录、再在首页已加载数据中匹配文章；未命中时根据首页加载状态区分
 * 加载中、加载失败与已加载但无此文章，供界面给出重试入口而不是永久停在占位。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.safeWebUrl

/** 收藏键和纯链接编号不代表原文编号。 */
internal fun Article.matchesWanArticleNumber(number: Int): Boolean = number > 0 && !linkOnly &&
    (if (collectionEntry || originId > 0) originId else id) == number && safeWebUrl(link)

/** 深链文章页的解析结果。 */
sealed interface WanArticleRouteState {
    /** 已找到目标文章。 */
    data class Found(val article: Article) : WanArticleRouteState

    /** 首页尚未加载完成。 */
    data object Loading : WanArticleRouteState

    /** 首页加载失败，可重试。 */
    data class Failed(val message: String) : WanArticleRouteState

    /** 首页已加载但没有该文章，可重新加载。 */
    data class Missing(val message: String) : WanArticleRouteState
}

/**
 * 解析深链文章。
 *
 * @param id 深链中的文章编号。
 * @param history 当前浏览记录快照。
 * @param home 首页状态；尚未请求时为空。
 */
fun resolveWanArticleRoute(
    id: Int,
    history: List<Article>,
    home: FeedState?,
): WanArticleRouteState {
    history.firstOrNull { it.matchesWanArticleNumber(id) }?.let { return WanArticleRouteState.Found(it) }
    if (home != null) {
        home.items.forEach { row ->
            val article = row as? Article
            if (article != null && article.matchesWanArticleNumber(id)) return WanArticleRouteState.Found(article)
        }
    }
    home?.error?.let { failure ->
        return WanArticleRouteState.Failed(failure.message?.takeIf(String::isNotBlank) ?: "首页加载失败，请重试")
    }
    if (home?.started != true || home.loading) return WanArticleRouteState.Loading
    val message = if (home.items.isNullOrEmpty()) "首页暂无文章，请重新加载" else "未找到编号为 $id 的文章"
    return WanArticleRouteState.Missing(message)
}
