/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:09"
 * @version 2.11.3
 * @description 阅读页的文章引用与来源解析
 *
 * 返回栈只保存文章身份、来源及离线打开必需的摘要，教程顺序从当前页面重建。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.Feed
import com.example.duskmvx.wanandroid.core.FeedState
import com.example.duskmvx.wanandroid.core.PageKey
import com.example.duskmvx.wanandroid.core.safeWebUrl
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.Serializable

/** 收藏记录编号与原文编号不同，纯链接则只能按完整地址匹配。 */
@Serializable
internal data class ReaderReference(
    val id: Int,
    val link: String,
    val title: String,
    val author: String,
    val source: PageKey?,
    val originId: Int,
    val collectionEntry: Boolean,
    val linkOnly: Boolean,
) : DuskRoute {
    constructor(article: Article, source: PageKey?) : this(
        article.id, article.link, article.title, article.author, source,
        article.originId, article.collectionEntry, article.linkOnly,
    )

    val pageKey: PageKey get() = source ?: PageKey(Feed.HOME)

    fun matches(article: Article): Boolean {
        if (linkOnly || id <= 0) {
            return (article.linkOnly || article.id <= 0) && link == article.link && safeWebUrl(article.link)
        }
        return !article.linkOnly && id == article.id && collectionEntry == article.collectionEntry &&
            originId == article.originId && safeWebUrl(article.link)
    }

    fun fallback(): Article? = if (safeWebUrl(link)) {
        Article(id, title, link, author, originId = originId, collectionEntry = collectionEntry, linkOnly = linkOnly)
    } else null
}

internal fun resolveReader(reference: ReaderReference, page: FeedState?, history: List<Article>): ReaderDestination? {
    val items = page?.items.orEmpty()
    val current = items.firstOrNull { it is Article && reference.matches(it) } as? Article
    val article = current ?: history.firstOrNull(reference::matches) ?: reference.fallback() ?: return null
    val siblings = if (current != null && reference.source?.order == 1) items.filterIsInstance<Article>() else emptyList()
    return ReaderDestination(article, siblings)
}
