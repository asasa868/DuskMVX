package com.example.duskmvx.wanandroid.core

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken

/** 各列表明确声明服务端页码起点，不对外暴露隐式偏移。 */
enum class Feed(val start: Int = 0, val title: String) {
    HOME(title="推荐"), QA(1,"问答"), SQUARE(title="广场"), LATEST(title="最新项目"),
    TREE(title="体系"), PROJECT_TREE(title="项目"), TUTORIALS(title="教程"), HARMONY(title="鸿蒙"), COLUMNS(title="专栏"), ROUTES(title="路线"),
    WX_CHAPTERS(title="公众号"), WX(1,"公众号文章"), NAV(title="导航"), FRIENDS(title="常用网站"), TOOLS(title="工具"), MAVEN(title="Maven 查询"), MAVEN_SEARCH(title="构件版本"),
    ARTICLES(title="章节文章"), PROJECTS(1,"项目文章"), SEARCH(title="搜索结果"), COLLECTIONS(title="我的收藏"), USER_TOOLS(title="收藏网站"),
    TODOS(1,"待办"), RANKING(1,"积分排行榜"), COINS(1,"我的积分"), SHARES(1,"分享文章"), PRIVATE(1,"私密文章"), UNREAD(1,"未读消息"), READ(1,"已读消息"),
    HISTORY(title="浏览记录"), COMMENTS(title="问答评论")
}
/** 账号私有列表在游客态直接展示登录入口，不发送探测请求。 */
val Feed.requiresLogin: Boolean get() = this in setOf(Feed.COLLECTIONS,Feed.USER_TOOLS,Feed.TODOS,Feed.COINS,Feed.PRIVATE,Feed.UNREAD,Feed.READ)

/** 页面身份包含查询条件，避免子页切换或搜索竞争覆盖另一页。 */
data class PageKey(val feed: Feed, val id: Int = 0, val query: String = "", val order: Int = 0, val status: Int? = null, val type: Int? = null, val priority: Int? = null) {
    val taskKey get() = "${feed.name}:$id:$query:$order:$status:$type:$priority"
}
/** 解包后的列表和附加摘要。 */
data class FeedPage(val items: List<JsonObject>, val next: Int, val over: Boolean, val header: JsonObject? = null)

/** 全部页面共用同一公开网络服务，不另建请求栈。 */
class WanClient(val api: WanApi, val storage: WanStorage) {
    private val gson = Gson()
    /** 根据显式页面身份读取一页，所有分页终止以服务器标志为准。 */
    suspend fun page(key: PageKey, page: Int): FeedPage {
        val raw: JsonElement = when(key.feed) {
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
            Feed.HISTORY -> gson.toJsonTree(storage.history())
            Feed.COMMENTS -> api.comments(key.id)
        }
        if (key.feed == Feed.HARMONY) {
            val root = raw.asJsonObject
            return FeedPage(listOf("links" to "链接", "open_sources" to "开源项目", "tools" to "工具").flatMap { (field, name) ->
                listOfNotNull(root[field]?.takeIf { it.isJsonObject }?.asJsonObject?.deepCopy()?.apply { addProperty("section", name) })
            }, page + 1, true)
        }
        if (key.feed == Feed.MAVEN_SEARCH) {
            val rows = raw.asJsonArray.flatMap { group -> group.asJsonObject.getAsJsonObject("artifactMap").entrySet().flatMap { (_, versions) -> versions.asJsonArray.map { it.asJsonObject } } }
            return FeedPage(rows, page + 1, true)
        }
        val nested = if (key.feed in setOf(Feed.SHARES, Feed.PRIVATE)) raw.asJsonObject["shareArticles"] else raw
        if (nested.isJsonArray) return FeedPage(nested.asJsonArray.map { element ->
            if (element.isJsonObject) element.asJsonObject else JsonObject().apply { addProperty("name", element.asString) }
        }, page + 1, true)
        val obj = nested.asJsonObject
        val rows = obj["datas"] ?: throw JsonParseException("缺少列表字段")
        if (!rows.isJsonArray || obj["over"]?.isJsonPrimitive != true || !obj["over"].asJsonPrimitive.isBoolean) throw JsonParseException("分页格式已变化")
        return FeedPage(rows.asJsonArray.map { it.asJsonObject }, page + 1, key.feed == Feed.COMMENTS || obj["over"].asBoolean, if (key.feed in setOf(Feed.SHARES, Feed.PRIVATE)) raw.asJsonObject["coinInfo"]?.asJsonObject else null)
    }
    /** 将阅读摘要从不可信字段规范化，空链接不会进入阅读器。 */
    fun article(row: JsonObject): Article = Article(row.int("id"), row.text("title").ifBlank { row.text("name") }, row.text("link"),
        row.text("author"), row.text("chapterName"), row.text("shareUser"), row.text("niceDate"), row.text("chapterName"), row.text("superChapterName"),
        row.int("chapterId"), row.int("userId"), row.bool("collect"), row.bool("fresh"), row.text("projectLink"), row.text("envelopePic"), row.text("desc"), row.int("originId", -1), row["publishTime"]?.takeUnless { it.isJsonNull }?.asLong ?: 0,
        collectionEntry=row.bool("collectionEntry") || row.int("originId",-1)>0,linkOnly=row.bool("linkOnly"))
    /** 解析公开用户信息，忽略服务端可能回传的敏感字段。 */
    fun user(raw: JsonElement): User = gson.fromJson(raw, User::class.java)
    /** 收藏网站阅读入口，集中维护链接摘要的转换。 */
    fun toolArticle(row: JsonObject): Article = Article.linkEntry(row.text("name"),row.text("link"))
    /** 收藏夹阅读入口，集中维护收藏记录摘要的转换。 */
    fun collectionArticle(row: JsonObject): Article = article(row).copy(collect=true,collectionEntry=true)
    /** 泛型模型读取用于页面摘要。 */
    inline fun <reified T> decode(raw: JsonElement): T = Gson().fromJson(raw, object : TypeToken<T>() {}.type)
}

/** 缺省字符串兼容可选字段和显式空值。 */
fun JsonObject.text(key: String): String = get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
/** 缺省编号不触发强制拆箱异常。 */
fun JsonObject.int(key: String, fallback: Int = 0): Int = get(key)?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull() ?: fallback
/** 读取可选布尔字段。 */
fun JsonObject.bool(key: String): Boolean = get(key)?.takeIf { it.isJsonPrimitive }?.asString == "true"
