package com.example.duskmvx.wanandroid.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.lzq.dawn.network.DawnNetWork
import com.lzq.dawn.network.core.IResponseCode
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.http.GET
import retrofit2.http.Url
import java.net.URI
import java.util.concurrent.TimeUnit

/** 业务模型使用不可变副本，不把远端可变对象暴露给界面。 */
data class Article(val id: Int, val title: String, val link: String, val author: String = "", val category: String = "",
    val shareUser: String = "", val niceDate: String = "", val chapterName: String = "", val superChapterName: String = "",
    val chapterId: Int = 0, val userId: Int = 0, val collect: Boolean = false, val fresh: Boolean = false,
    val projectLink: String = "", val envelopePic: String = "", val desc: String = "", val originId: Int = -1, val publishTime: Long = 0,
    val collectionEntry: Boolean = originId>0, val linkOnly: Boolean = false) {
    companion object {
        /** 链接条目没有文章编号，禁止用网站或轮播编号调用站内收藏。 */
        fun linkEntry(title: String, link: String, author: String = "") = Article(0,title,link,author,linkOnly=true)
    }
}
data class ArticlePage(val items: List<Article>, val nextPage: Int, val over: Boolean)
data class Category(val id: Int, val name: String, val children: List<Category> = emptyList())
enum class Channel(val label: String) { HOME("首页"), TREE("体系"), PROJECT("项目"), QA("问答"), NAV("导航"), FAVORITES("收藏") }

/** 使用公开网络封装和信封字段映射；请求取消由 Retrofit 传递至底层调用。 */
class WanService(private val base: String = "https://wanandroid.com/", private val cookies: okhttp3.CookieJar = okhttp3.CookieJar.NO_COOKIES) : DawnNetWork<WanApi>(WanApi::class.java) {
    override fun getBaseUrl() = base
    override fun isDebug() = false
    override fun createRequestHeader(builder: Request.Builder) = builder.header("User-Agent", "DuskMVX-WanAndroid/1.0")
    override fun getHttpResponseCode() = object : IResponseCode {
        override fun getCodeName() = "errorCode"
        override fun getMessageName() = "errorMsg"
        override fun getDataName() = "data"
        override fun isSuccessCode() = 0
    }
    override fun getErrorExceptionHandler() = object : com.lzq.dawn.network.error.IErrorHandler {
        override fun handleError(dawnException: com.lzq.dawn.network.error.DawnException) {
            throw if (dawnException.code == -1001) WanFailure.LoginRequired else WanFailure.Business(dawnException.code, dawnException.message.orEmpty())
        }
    }
    override fun createOkhttpClient(): OkHttpClient = super.createOkhttpClient().newBuilder()
        .cookieJar(cookies)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS).build()
}

/** 可替换的数据边界，让分页、失败和取消测试不依赖外部服务。 */
interface ArticleRepository {
    suspend fun page(channel: Channel, page: Int, categoryId: Int?): ArticlePage
    suspend fun categories(channel: Channel): List<Category>
}

/** 兼容公开网络能力演示的匿名只读边界；完整客户端由 WanClient 提供。 */
class WanRepository(private val api: WanApi = WanService().getApiService()) : ArticleRepository {
    override suspend fun page(channel: Channel, page: Int, categoryId: Int?): ArticlePage {
        val path = when (channel) {
            Channel.HOME, Channel.TREE -> "article/list/$page/json" + (categoryId?.let { "?cid=$it" } ?: "")
            Channel.PROJECT -> "project/list/${page + 1}/json?cid=${requireNotNull(categoryId)}"
            Channel.QA -> "wenda/list/${page + 1}/json"
            Channel.NAV -> "friend/json"
            Channel.FAVORITES -> error("本地收藏不访问服务器")
        }
        val data = api.get(path)
        if (channel == Channel.NAV) {
            requireArray(data)
            return ArticlePage(data.asJsonArray.map { e ->
                val row = requireObject(e)
                Article.linkEntry(row.requiredString("name"), row.requiredString("link")).copy(category="常用网站")
            }.filter { safeWebUrl(it.link) }, 1, true)
        }
        return parsePage(data, page)
    }

    override suspend fun categories(channel: Channel): List<Category> {
        val data = api.get(if (channel == Channel.TREE) "tree/json" else "project/tree/json")
        requireArray(data)
        fun parse(element: JsonElement): Category {
            val row = requireObject(element)
            return Category(row.requiredInt("id"), row.requiredString("name"), row.getAsJsonArray("children")?.map(::parse).orEmpty())
        }
        return data.asJsonArray.map(::parse)
    }

    companion object {
        /** 字段改变时报告可恢复错误，禁止以空列表掩盖结构损坏。 */
        fun parsePage(data: JsonElement, requestedPage: Int): ArticlePage {
            val root = requireObject(data)
            val rows = root["datas"] ?: throw JsonParseException("接口结构变化：缺少文章列表，请重试")
            requireArray(rows)
            val over = root["over"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
                ?: throw JsonParseException("接口结构变化：缺少分页终止标志")
            val items = rows.asJsonArray.map { element ->
                val row = requireObject(element)
                Article(row.requiredInt("id"), row.requiredString("title"), row.requiredString("link"),
                    row.optionalString("author").ifBlank { row.optionalString("shareUser") }, row.optionalString("chapterName"))
            }.filter { safeWebUrl(it.link) }
            return ArticlePage(items, requestedPage + 1, over)
        }
    }
}

fun safeWebUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)

private fun requireObject(value: JsonElement): JsonObject =
    value.takeIf { it.isJsonObject }?.asJsonObject ?: throw JsonParseException("接口结构变化：需要对象")
private fun requireArray(value: JsonElement) {
    if (!value.isJsonArray) throw JsonParseException("接口结构变化：需要数组")
}
private fun JsonObject.requiredString(key: String): String = get(key)
    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
    ?: throw JsonParseException("接口结构变化：缺少字段 $key")
private fun JsonObject.requiredInt(key: String): Int = get(key)
    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt
    ?: throw JsonParseException("接口结构变化：缺少编号 $key")
private fun JsonObject.optionalString(key: String): String = get(key)
    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString.orEmpty()
