/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:10
 * @version 2.11.3
 * @description: 列表与旧文章仓库共用的取数和分页转换
 *
 * 取数使用服务端页码并保留原始行，旧仓库单独处理本地页码和摘要。
 */
package com.example.duskmvx.wanandroid.core

/** 首页和章节共用文章接口，只有章节允许按作者和排序筛选。 */
internal suspend fun WanApi.loadArticlePage(
    key: PageKey,
    page: Int,
    categoryId: Int? = key.id.takeIf { it > 0 },
): ArticlePage {
    val data = when (key.feed) {
        Feed.HOME -> articles(page)
        Feed.ARTICLES -> articles(page, categoryId, key.query.takeIf(String::isNotBlank), key.order.takeIf { it > 0 })
        Feed.PROJECTS -> projects(page, key.id)
        Feed.QA -> questions(page)
        else -> error("不支持的文章列表：${key.feed}")
    }.wanValue()
    return ArticlePage(data.datas, page + 1, data.over)
}

/** 分类树的层级由调用方按所需模型转换。 */
internal suspend fun WanApi.loadChapters(project: Boolean): List<Chapter> =
    (if (project) projectTree() else tree()).wanValue()

/** 旧导航和常用网站共用站点列表，分组导航仍走独立接口。 */
internal suspend fun WanApi.loadFriends(): List<Friend> = friends().wanValue()
