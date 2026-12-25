/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 业务错误与官方响应模型
 *
 * 错误分类只看框架结果与业务异常，不再引用已删除的 1.x 网络异常类型；
 * 所有需要持久化或跨页面传递的模型统一使用 kotlinx.serialization 编译期序列化。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import java.io.IOException
import java.io.InterruptedIOException

/** 业务层可恢复错误，取消始终向上传播。 */
sealed class WanFailure(message: String) : RuntimeException(message) {
    /** 登录已失效，需要重新登录。 */
    data object LoginRequired : WanFailure("登录已失效，请重新登录")

    /** 服务端明确的业务失败。 */
    data class Business(val code: Int, val detail: String) : WanFailure(detail.ifBlank { "操作失败，请重试" })

    /** 服务器状态异常。 */
    data class Http(val code: Int) : WanFailure("服务器暂时不可用（$code）")

    /** 网络不可用。 */
    data object Offline : WanFailure("网络连接不可用，请检查后重试")

    /** 请求超时。 */
    data object Timeout : WanFailure("请求超时，请重试")

    /** 响应结构变化或解码失败。 */
    data object Parse : WanFailure("响应结构已变化，请稍后重试")
}

/** 在页面恢复边界统一分类，不把取消转成失败。 */
fun wanFailure(error: Throwable): WanFailure = when (error) {
    is kotlinx.coroutines.CancellationException -> throw error
    is WanFailure -> error
    is SerializationException -> WanFailure.Parse
    is InterruptedIOException -> WanFailure.Timeout
    is IOException -> WanFailure.Offline
    is IllegalStateException, is NumberFormatException, is IllegalArgumentException -> WanFailure.Parse
    else -> WanFailure.Business(-1, error.message.orEmpty())
}

/** 官方响应信封的持久夹具模型；运行时由公开网络能力负责解包。 */
@Serializable
data class WanEnvelope<T>(val data: T? = null, val errorCode: Int = -1, val errorMsg: String? = null)

/** 供测试直接构造信封序列化器。 */
fun <T> wanEnvelopeSerializer(dataSerializer: KSerializer<T>) = WanEnvelope.serializer(dataSerializer)

/** 服务端分页状态，起点由具体列表声明。 */
@Serializable
data class PageBean<T>(
    val curPage: Int = 0,
    val datas: List<T>,
    val offset: Int = 0,
    val over: Boolean,
    val pageCount: Int = 0,
    val size: Int = 0,
    val total: Int = 0,
)

/** 添加站外收藏后服务端分配的收藏记录编号。 */
@Serializable
data class CollectionReceipt(val id: Int)

/** 异构页面只接收已解码的业务行，具体字段由各模型提供。 */
sealed interface FeedRow

/** 首页轮播摘要。 */
@Serializable
data class Banner(
    val id: Int = 0,
    val title: String = "",
    val desc: String = "",
    val imagePath: String = "",
    val url: String = "",
    val type: Int = 0,
    val order: Int = 0,
    val isVisible: Int = 1,
)

/** 轮播阅读入口，集中维护链接摘要的转换。 */
fun Banner.readerArticle(): Article = Article.linkEntry(title, url)

/** 热门搜索词。 */
@Serializable
data class HotKey(val id: Int = 0, val name: String = "", val link: String = "")

/** 常用或收藏网站。 */
@Serializable
data class Friend(
    val id: Int = 0,
    val name: String,
    val link: String,
    val icon: String = "",
    val category: String = "",
    val desc: String? = null,
) : FeedRow

/** 体系、教程、专栏和路线共享的章节结构。 */
@Serializable
data class Chapter(
    val id: Int,
    val name: String,
    val parentChapterId: Int = 0,
    val children: List<Chapter> = emptyList(),
    val articleList: List<Article>? = emptyList(),
    val cover: String? = "",
    val desc: String? = "",
    val lisense: String? = "",
    val lisenseLink: String? = "",
    val columnId: Int = 0,
    val subChapterId: Int = 0,
    val link: String? = "",
) : FeedRow

/** 导航中的一组文章。 */
@Serializable
data class NaviGroup(val cid: Int = 0, val name: String = "", val articles: List<Article> = emptyList()) : FeedRow

/** 工具摘要。 */
@Serializable
data class Tool(
    val id: Int = 0,
    val name: String = "",
    val link: String = "",
    val icon: String? = "",
    val desc: String? = "",
    val isNew: Int = 0,
) : FeedRow

/** 公众号目录。 */
@Serializable
data class WxChapter(val id: Int = 0, val name: String = "") : FeedRow

/** 待办实体，保留筛选和恢复所需字段。 */
@Serializable
data class Todo(
    val id: Int = 0,
    val title: String = "",
    val content: String = "",
    val date: Long = 0,
    val dateStr: String = "",
    val status: Int = 0,
    val type: Int = 0,
    val priority: Int = 0,
    val userId: Int = 0,
    val completeDate: Long? = 0,
) : FeedRow

/** 用户积分摘要。 */
@Serializable
data class CoinInfo(
    val coinCount: Int = 0,
    val level: Int = 0,
    val rank: String? = "",
    val userId: Int = 0,
    val username: String? = "",
) : FeedRow

/** 积分变化记录。 */
@Serializable
data class CoinRecord(
    val id: Int = 0,
    val coinCount: Int = 0,
    val reason: String? = "",
    val desc: String? = "",
    val userName: String? = "",
    val date: Long = 0,
) : FeedRow

/** 用户公开信息，刻意不声明口令字段。 */
@Serializable
data class User(
    val id: Int = 0,
    val nickname: String? = "",
    val username: String? = "",
    val email: String? = "",
    val publicName: String? = "",
    val admin: Boolean = false,
    val coinCount: Int = 0,
    val collectIds: List<Int>? = emptyList(),
) {
    /** 展示名优先昵称，其次用户名。 */
    val displayName: String
        get() = nickname.orEmpty().ifBlank { username.orEmpty() }.ifBlank { "读者" }
}

/** 个人页联合响应。 */
@Serializable
data class UserInfo(val coinInfo: CoinInfo = CoinInfo(), val userInfo: User = User())

/** 分享响应包含积分头部和文章分页。 */
@Serializable
data class SharePage(val coinInfo: CoinInfo = CoinInfo(), val shareArticles: PageBean<Article>)

/** 站内消息。 */
@Serializable
data class Message(
    val id: Int = 0,
    val title: String? = "",
    val content: String? = "",
    val niceDate: String? = "",
    val tagName: String? = "",
    val fullLink: String? = "",
    val userId: Int = 0,
) : FeedRow

/** 问答评论支持递归回复。 */
@Serializable
data class Comment(
    val id: Int = 0,
    val content: String? = "",
    val contentMd: String? = "",
    val niceDate: String? = "",
    val userName: String? = "",
    val zan: Int = 0,
    val replyComments: List<Comment>? = emptyList(),
    val rootCommentId: Int = 0,
) : FeedRow

/** 鸿蒙首页中的三组章节。 */
@Serializable
data class Harmony(
    val links: Chapter? = null,
    @SerialName("open_sources") val openSources: Chapter? = null,
    val tools: Chapter? = null,
)

/** 同一章节可能属于多个分组，分组名参与行身份。 */
data class HarmonySection(val name: String, val chapter: Chapter) : FeedRow

/** 构件分类以包名作为搜索条件。 */
data class MavenPackage(val name: String) : FeedRow

/** 构件分组下的版本列表，映射键为构件名。 */
@Serializable
data class MavenArtifact(
    val groupName: String = "",
    val artifactMap: Map<String, List<@Serializable(with = MavenVersionSerializer::class) MavenVersion>> = emptyMap(),
) {
    /** 纯版本字符串缺少坐标时，使用所在分组和构件名。 */
    fun versions(): List<MavenVersion> = artifactMap.flatMap { (name, entries) ->
        entries.map { it.copy(group = it.group.ifBlank { groupName }, artifact = it.artifact.ifBlank { name }) }
    }
}

/** 可复制的构件坐标。 */
@Serializable
data class MavenVersion(val group: String = "", val artifact: String = "", val version: String) : FeedRow

/** 服务端版本条目既可为字符串也可为对象，仅在序列化边界统一两种形式。 */
private object MavenVersionSerializer : JsonTransformingSerializer<MavenVersion>(MavenVersion.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonPrimitive && element.isString) JsonObject(mapOf("version" to element)) else element
}
