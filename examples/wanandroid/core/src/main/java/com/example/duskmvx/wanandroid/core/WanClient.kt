/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 页面身份、动态行读取与分页入口
 *
 * 全部请求经 [WanApi] 走 `DuskNetwork`，动态行改用 kotlinx.serialization 的 JSON 类型；
 * 分页终止以服务器 `over` 标志为准，结构变化直接抛可恢复错误，绝不以空列表掩盖。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.util.DuskClock
import kotlinx.serialization.Serializable

/** 各列表明确声明服务端页码起点，不对外暴露隐式偏移。 */
@Serializable
enum class Feed(val start: Int = 0, val title: String) {
    HOME(title = "推荐"), QA(1, "问答"), SQUARE(title = "广场"), LATEST(title = "最新项目"),
    TREE(title = "体系"), PROJECT_TREE(title = "项目"), TUTORIALS(title = "教程"), HARMONY(title = "鸿蒙"),
    COLUMNS(title = "专栏"), ROUTES(title = "路线"),
    WX_CHAPTERS(title = "公众号"), WX(1, "公众号文章"), NAV(title = "导航"), FRIENDS(title = "常用网站"),
    TOOLS(title = "工具"), MAVEN(title = "Maven 查询"), MAVEN_SEARCH(title = "构件版本"),
    ARTICLES(title = "章节文章"), PROJECTS(1, "项目文章"), SEARCH(title = "搜索结果"),
    COLLECTIONS(title = "我的收藏"), USER_TOOLS(title = "收藏网站"),
    TODOS(1, "待办"), RANKING(1, "积分排行榜"), COINS(1, "我的积分"), SHARES(1, "分享文章"),
    PRIVATE(1, "私密文章"), UNREAD(1, "未读消息"), READ(1, "已读消息"),
    HISTORY(title = "浏览记录"), COMMENTS(title = "问答评论"),
}

/** 账号私有列表在游客态直接展示登录入口，不发送探测请求。 */
val Feed.requiresLogin: Boolean
    get() = this in setOf(Feed.COLLECTIONS, Feed.USER_TOOLS, Feed.TODOS, Feed.COINS, Feed.PRIVATE, Feed.UNREAD, Feed.READ)

/** 页面身份包含查询条件，避免子页切换或搜索竞争覆盖另一页。 */
@Serializable
data class PageKey(
    val feed: Feed,
    val id: Int = 0,
    val query: String = "",
    val order: Int = 0,
    val status: Int? = null,
    val type: Int? = null,
    val priority: Int? = null,
) {
    /** 稳定任务键。 */
    val taskKey: String
        get() = "${feed.name}:$id:$query:$order:$status:$type:$priority"
}

/** 解包后的列表和附加摘要。 */
data class FeedPage(val items: List<FeedRow>, val next: Int, val over: Boolean, val header: CoinInfo? = null)

/**
 * 全部页面共用的请求入口。
 *
 * @param api 官方接口挂起契约，生产走统一网关，测试可直接注入假实现。
 * @param storage 本地存储，用于浏览记录等离线数据。
 * @param baseUrl 当前服务地址，随收藏请求入队，调试切换地址后旧任务不会打到新服务。
 * @param content 正文网络来源，默认复用网络插件的客户端。
 * @param clock 时间来源，用于正文缓存的 TTL 判定。
 */
class WanClient(
    val api: WanApi,
    val storage: WanStorage,
    val baseUrl: String = "",
    content: ArticleContentSource = HttpArticleContentSource { com.lzq.dusk.network.http.DuskNetworkRuntime.network().client },
    clock: DuskClock = DuskClock { System.currentTimeMillis() },
) {
    /** 正文离线读取器，同一篇文章复用同一个资源。 */
    val articleReader: WanArticleReader = WanArticleReader(storage.keyValueStore, content, clock)

    /** 取回指定文章的正文离线资源。 */
    fun articleResource(article: Article): com.lzq.dusk.core.state.OfflineFirstResource<CachedArticle> = articleReader.resource(article)

    /** 根据显式页面身份读取一页，所有分页终止以服务器标志为准。 */
    suspend fun page(key: PageKey, page: Int): FeedPage {
        fun single(rows: List<FeedRow>) = FeedPage(rows, page + 1, true)
        fun PageBean<out FeedRow>.asPage(header: CoinInfo? = null) =
            FeedPage(datas, page + 1, key.feed == Feed.COMMENTS || over, header)

        return when (key.feed) {
            Feed.HOME -> api.articles(page).wanValue().asPage()
            Feed.QA -> api.questions(page).wanValue().asPage()
            Feed.SQUARE -> api.square(page).wanValue().asPage()
            Feed.LATEST -> api.latestProjects(page).wanValue().asPage()
            Feed.TREE -> single(api.tree().wanValue())
            Feed.PROJECT_TREE -> single(api.projectTree().wanValue())
            Feed.TUTORIALS -> single(api.tutorials().wanValue())
            Feed.HARMONY -> api.harmony().wanValue().let { groups ->
                single(listOfNotNull(
                    groups.links?.let { HarmonySection("链接", it) },
                    groups.openSources?.let { HarmonySection("开源项目", it) },
                    groups.tools?.let { HarmonySection("工具", it) },
                ))
            }
            Feed.COLUMNS -> single(api.columns().wanValue())
            Feed.ROUTES -> single(api.routes().wanValue())
            Feed.WX_CHAPTERS -> single(api.wxChapters().wanValue())
            Feed.WX -> api.wxArticles(key.id, page, key.query.takeIf(String::isNotBlank)).wanValue().asPage()
            Feed.NAV -> single(api.navigation().wanValue())
            Feed.FRIENDS -> single(api.friends().wanValue())
            Feed.TOOLS -> single(api.tools().wanValue())
            Feed.MAVEN -> single(api.mavenPackages().wanValue().map(::MavenPackage))
            Feed.MAVEN_SEARCH -> single(api.mavenSearch(key.query).wanValue().flatMap(MavenArtifact::versions))
            Feed.ARTICLES -> api.articles(page, key.id.takeIf { it > 0 }, key.query.takeIf(String::isNotBlank), key.order.takeIf { it > 0 }).wanValue().asPage()
            Feed.PROJECTS -> api.projects(page, key.id).wanValue().asPage()
            Feed.SEARCH -> api.search(page, key.query).wanValue().asPage()
            Feed.COLLECTIONS -> api.collections(page).wanValue().let { FeedPage(it.datas.map(Article::asCollection), page + 1, it.over) }
            Feed.USER_TOOLS -> single(api.userTools().wanValue())
            Feed.TODOS -> api.todos(page, key.status, key.type, key.priority, key.order.takeIf { it in 1..4 } ?: 4).wanValue().asPage()
            Feed.RANKING -> api.ranking(page).wanValue().asPage()
            Feed.COINS -> api.coins(page).wanValue().asPage()
            Feed.SHARES -> api.shares(key.id, page).wanValue().let { it.shareArticles.asPage(it.coinInfo) }
            Feed.PRIVATE -> api.privateArticles(page).wanValue().let { it.shareArticles.asPage(it.coinInfo) }
            Feed.UNREAD -> api.unread(page).wanValue().asPage()
            Feed.READ -> api.read(page).wanValue().asPage()
            Feed.HISTORY -> single(storage.history())
            Feed.COMMENTS -> api.comments(key.id).wanValue().asPage()
        }
    }
}

/** 收藏夹编号标识收藏记录，阅读器收藏操作仍需区分原文章编号。 */
fun Article.asCollection(): Article = copy(collect = true, collectionEntry = true)

/** 站点编号不可作为站内文章编号。 */
fun Friend.readerArticle(): Article = Article.linkEntry(name, link)
