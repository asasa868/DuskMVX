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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.longOrNull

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
data class FeedPage(val items: List<JsonObject>, val next: Int, val over: Boolean, val header: JsonObject? = null)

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
        val raw: JsonElement = when (key.feed) {
            Feed.HOME -> api.articles(page)
            Feed.QA -> api.questions(page)
            Feed.SQUARE -> api.square(page)
            Feed.LATEST -> api.latestProjects(page)
            Feed.TREE -> api.tree()
            Feed.PROJECT_TREE -> api.projectTree()
            Feed.TUTORIALS -> api.tutorials()
            Feed.HARMONY -> api.harmony()
            Feed.COLUMNS -> api.columns()
            Feed.ROUTES -> api.routes()
            Feed.WX_CHAPTERS -> api.wxChapters()
            Feed.WX -> api.wxArticles(key.id, page, key.query.takeIf(String::isNotBlank))
            Feed.NAV -> api.navigation()
            Feed.FRIENDS -> api.friends()
            Feed.TOOLS -> api.tools()
            Feed.MAVEN -> api.mavenPackages()
            Feed.MAVEN_SEARCH -> api.mavenSearch(key.query)
            Feed.ARTICLES -> api.articles(page, key.id.takeIf { it > 0 }, key.query.takeIf(String::isNotBlank), key.order.takeIf { it > 0 })
            Feed.PROJECTS -> api.projects(page, key.id)
            Feed.SEARCH -> api.search(page, key.query)
            Feed.COLLECTIONS -> api.collections(page)
            Feed.USER_TOOLS -> api.userTools()
            Feed.TODOS -> api.todos(page, key.status, key.type, key.priority, key.order.takeIf { it in 1..4 } ?: 4)
            Feed.RANKING -> api.ranking(page)
            Feed.COINS -> api.coins(page)
            Feed.SHARES -> api.shares(key.id, page)
            Feed.PRIVATE -> api.privateArticles(page)
            Feed.UNREAD -> api.unread(page)
            Feed.READ -> api.read(page)
            Feed.HISTORY -> WanJson.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Article.serializer()), storage.history())
            Feed.COMMENTS -> api.comments(key.id)
        }
        if (key.feed == Feed.HARMONY) {
            val root = raw.jsonObject
            val sections = listOf("links" to "链接", "open_sources" to "开源项目", "tools" to "工具")
                .mapNotNull { (field, name) ->
                    root.objectOrNull(field)?.let { chapter -> JsonObject(chapter + ("section" to JsonPrimitive(name))) }
                }
            return FeedPage(sections, page + 1, true)
        }
        if (key.feed == Feed.MAVEN_SEARCH) {
            val rows = raw.jsonArray.flatMap { group ->
                val versions = group.jsonObject.objectOrNull("artifactMap") ?: return@flatMap emptyList()
                versions.values.flatMap { value -> value.jsonArray.map { it.jsonObject } }
            }
            return FeedPage(rows, page + 1, true)
        }
        val nested = if (key.feed in setOf(Feed.SHARES, Feed.PRIVATE)) raw.jsonObject["shareArticles"] else raw
        if (nested is JsonArray) {
            return FeedPage(
                nested.map { element ->
                    element.asObjectOrNull() ?: JsonObject(mapOf("name" to JsonPrimitive(element.jsonPrimitive.content)))
                },
                page + 1,
                true,
            )
        }
        val obj = nested?.jsonObject ?: throw WanFailure.Parse
        val rows = obj["datas"]
        val over = obj.booleanOrNull("over")
        if (rows !is JsonArray || over == null) throw WanFailure.Parse
        val header = if (key.feed in setOf(Feed.SHARES, Feed.PRIVATE)) raw.jsonObject.objectOrNull("coinInfo") else null
        return FeedPage(rows.map { it.jsonObject }, page + 1, key.feed == Feed.COMMENTS || over, header)
    }

    /** 将阅读摘要从不可信字段规范化，空链接不会进入阅读器。 */
    fun article(row: JsonObject): Article = Article(
        id = row.int("id"),
        title = row.text("title").ifBlank { row.text("name") },
        link = row.text("link"),
        author = row.text("author"),
        category = row.text("chapterName"),
        shareUser = row.text("shareUser"),
        niceDate = row.text("niceDate"),
        chapterName = row.text("chapterName"),
        superChapterName = row.text("superChapterName"),
        chapterId = row.int("chapterId"),
        userId = row.int("userId"),
        collect = row.bool("collect"),
        fresh = row.bool("fresh"),
        projectLink = row.text("projectLink"),
        envelopePic = row.text("envelopePic"),
        desc = row.text("desc"),
        originId = row.int("originId", -1),
        publishTime = (row["publishTime"] as? JsonPrimitive)?.takeUnless { it is kotlinx.serialization.json.JsonNull }?.longOrNull ?: 0,
        collectionEntry = row.bool("collectionEntry") || row.int("originId", -1) > 0,
        linkOnly = row.bool("linkOnly"),
    )

    /** 解析公开用户信息，忽略服务端可能回传的敏感字段。 */
    fun user(raw: JsonElement): User = WanJson.decodeFromJsonElement(User.serializer(), raw)

    /** 收藏网站阅读入口，集中维护链接摘要的转换。 */
    fun toolArticle(row: JsonObject): Article = Article.linkEntry(row.text("name"), row.text("link"))

    /** 收藏夹阅读入口，集中维护收藏记录摘要的转换。 */
    fun collectionArticle(row: JsonObject): Article = article(row).copy(collect = true, collectionEntry = true)

    /** 泛型模型读取用于页面摘要。 */
    inline fun <reified T> decode(raw: JsonElement): T = WanJson.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), raw)
}
