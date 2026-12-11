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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
) {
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
        val path = when (channel) {
            Channel.HOME, Channel.TREE -> "article/list/$page/json" + (categoryId?.let { "?cid=$it" } ?: "")
            Channel.PROJECT -> "project/list/${page + 1}/json?cid=${requireNotNull(categoryId)}"
            Channel.QA -> "wenda/list/${page + 1}/json"
            Channel.NAV -> "friend/json"
            Channel.FAVORITES -> error("本地收藏不访问服务器")
        }
        val data = gateway.required(endpoints.get(path))
        if (channel == Channel.NAV) {
            val rows = requireArray(data)
            return ArticlePage(
                rows.map { element ->
                    val row = requireObject(element)
                    Article.linkEntry(row.requiredString("name"), row.requiredString("link")).copy(category = "常用网站")
                }.filter { safeWebUrl(it.link) },
                1,
                true,
            )
        }
        return parsePage(data, page)
    }

    override suspend fun categories(channel: Channel): List<Category> {
        val data = gateway.required(endpoints.get(if (channel == Channel.TREE) "tree/json" else "project/tree/json"))
        requireArray(data)
        fun parse(element: JsonElement): Category {
            val row = requireObject(element)
            return Category(
                row.requiredInt("id"),
                row.requiredString("name"),
                row.get("children")?.let { children -> requireArray(children).map(::parse) }.orEmpty(),
            )
        }
        return requireArray(data).map(::parse)
    }

    companion object {
        /** 字段改变时报告可恢复错误，禁止以空列表掩盖结构损坏。 */
        fun parsePage(data: JsonElement, requestedPage: Int): ArticlePage {
            val root = requireObject(data)
            val rows = root["datas"] ?: throw WanFailure.Parse
            val array = requireArray(rows)
            val over = root["over"]?.jsonPrimitive?.booleanOrNull ?: throw WanFailure.Parse
            val items = array.map { element ->
                val row = requireObject(element)
                Article(
                    row.requiredInt("id"),
                    row.requiredString("title"),
                    row.requiredString("link"),
                    row.optionalString("author").ifBlank { row.optionalString("shareUser") },
                    row.optionalString("chapterName"),
                )
            }.filter { safeWebUrl(it.link) }
            return ArticlePage(items, requestedPage + 1, over)
        }

        private fun requireObject(value: JsonElement): JsonObject =
            value as? JsonObject ?: throw WanFailure.Parse

        private fun requireArray(value: JsonElement): JsonArray =
            value as? JsonArray ?: throw WanFailure.Parse

        private fun JsonObject.requiredString(key: String): String {
            val primitive = get(key)?.jsonPrimitive ?: throw WanFailure.Parse
            if (primitive.isString.not()) throw WanFailure.Parse
            return primitive.content
        }

        private fun JsonObject.requiredInt(key: String): Int =
            (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull ?: throw WanFailure.Parse

        private fun JsonObject.optionalString(key: String): String =
            (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.takeUnless { it is kotlinx.serialization.json.JsonNull }?.content.orEmpty()
    }
}

/** 只接受具有有效主机名且不含用户信息的网页地址。 */
fun safeWebUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)
