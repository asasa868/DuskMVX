/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 业务摘要模型与可替换数据边界
 *
 * 摘要模型参与持久化与跨页面传递，统一使用编译期序列化；
 * 数据边界只依赖统一网关，测试可注入 MockWebServer，不触碰真实站点。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.Serializable
import java.net.URI

/** 业务模型使用不可变副本，不把远端可变对象暴露给界面。 */
@Serializable
data class Article(
    val id: Int,
    val title: String,
    val link: String,
    val author: String = "",
    val category: String = "",
    val shareUser: String = "",
    val niceDate: String = "",
    val chapterName: String = "",
    val superChapterName: String = "",
    val chapterId: Int = 0,
    val userId: Int = 0,
    val collect: Boolean = false,
    val fresh: Boolean = false,
    val projectLink: String = "",
    val envelopePic: String = "",
    val desc: String = "",
    val originId: Int = -1,
    val publishTime: Long = 0,
    val collectionEntry: Boolean = originId > 0,
    val linkOnly: Boolean = false,
) : FeedRow {
    companion object {
        /** 链接条目没有文章编号，禁止用网站或轮播编号调用站内收藏。 */
        fun linkEntry(title: String, link: String, author: String = "") = Article(0, title, link, author, linkOnly = true)
    }
}

/** 分页摘要。 */
data class ArticlePage(val items: List<Article>, val nextPage: Int, val over: Boolean)

/** 分类摘要。 */
data class Category(val id: Int, val name: String, val children: List<Category> = emptyList())

/** 公开示例使用的固定频道。 */
enum class Channel(val label: String) { HOME("首页"), TREE("体系"), PROJECT("项目"), QA("问答"), NAV("导航"), FAVORITES("收藏") }

/** 可替换的数据边界，让分页、失败和取消测试不依赖外部服务。 */
interface ArticleRepository {
    /** 读取一页文章。 */
    suspend fun page(channel: Channel, page: Int, categoryId: Int?): ArticlePage

    /** 读取分类树。 */
    suspend fun categories(channel: Channel): List<Category>
}

/** 基于统一网关的默认实现。 */
class WanRepository(private val gateway: WanGateway) : ArticleRepository {
    private val endpoints: WanEndpoints
        get() = gateway.endpoints

    override suspend fun page(channel: Channel, page: Int, categoryId: Int?): ArticlePage {
        val key = when (channel) {
            Channel.HOME, Channel.TREE -> PageKey(Feed.ARTICLES)
            Channel.PROJECT -> PageKey(Feed.PROJECTS, id = requireNotNull(categoryId))
            Channel.QA -> PageKey(Feed.QA)
            Channel.NAV -> {
                val rows = endpoints.loadFriends().filter { safeWebUrl(it.link) }
                    .map { it.readerArticle().copy(category = "常用网站") }
                return ArticlePage(rows, 1, true)
            }
            Channel.FAVORITES -> error("本地收藏不访问服务器")
        }
        // 旧入口接受从零开始的页码，也保留调用方显式传入的零值分类。
        val data = endpoints.loadArticlePage(key, page + key.feed.start, categoryId)
        val items = data.items.mapNotNull {
            if (!safeWebUrl(it.link)) null else it.copy(author = it.author.ifBlank { it.shareUser }, category = it.chapterName)
        }
        return data.copy(items = items, nextPage = data.nextPage - key.feed.start)
    }

    override suspend fun categories(channel: Channel): List<Category> {
        val result = endpoints.loadChapters(project = channel != Channel.TREE)
        fun category(row: Chapter): Category = Category(row.id, row.name, row.children.map(::category))
        return result.map(::category)
    }
}

/** 只接受具有有效主机名且不含用户信息的网页地址。 */
fun safeWebUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)
