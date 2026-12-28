/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.1.0
 * @description: 文章正文离线缓存
 *
 * 正文按文章链接缓存在现有 `KeyValueStore` 中（kotlinx.serialization JSON），
 * 读取统一走框架的 `OfflineFirstResource`：先发缓存再后台刷新，
 * 断网时保留上一次正文并暴露错误，由界面决定标注离线。
 * 写入缓存之前先校验内容：站点返回的验证页、登录页、错误页与空壳页不会进入缓存。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.state.RetryPolicy
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/** 只对明确列出的站点和正文容器放宽弱关键词判定，强拦截和体积上限始终生效。 */
internal data class WanArticleSiteRule(val bodyId: String) {
    init {
        require(bodyId.isNotBlank())
    }
}

internal class WanArticleSites(rules: Map<String, WanArticleSiteRule>) {
    private val byHost = rules.toMap()

    fun rule(link: String): WanArticleSiteRule? {
        val url = link.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        return byHost[url.host]
    }
}

internal val wanArticleSites = WanArticleSites(mapOf("mp.weixin.qq.com" to WanArticleSiteRule("js_content")))

/** 在线验证成功后，由宿主提供同篇文章的独立快照。禁止将整站登录凭证复制到正文请求。 */
internal fun interface VerifiedArticleSource {
    suspend fun snapshot(link: String): CachedArticle?
}

/** 通过验证后只接收来自允许站点的同篇正文，空结果与不匹配结果不动旧缓存。 */
internal suspend fun backfillVerifiedArticle(
    article: Article,
    source: VerifiedArticleSource,
    store: KeyValueStore,
    clock: DuskClock,
    sites: WanArticleSites = wanArticleSites,
): Boolean {
    val rule = sites.rule(article.link) ?: return false
    val candidate = source.snapshot(article.link) ?: return false
    if (candidate.link != article.link) return false
    val page = scanArticlePage(candidate.html.validateArticleHtml(), rule.bodyId)
    if (!page.siteBody || !page.confirms(article.title)) return false
    WanArticleCachePolicy(store, article, clock, sites).write(candidate.copy(title = article.title), clock.nowMillis())
    return true
}

/** 一篇正文的离线快照。 */
@Serializable
data class CachedArticle(
    val link: String,
    val title: String,
    val html: String,
    val storedAtMillis: Long = 0L,
)

/** 正文网络来源：返回原始 HTML，失败时抛出 [WanFailure]。 */
fun interface ArticleContentSource {
    /** 拉取指定地址的正文 HTML。 */
    suspend fun fetch(url: String): String
}

/**
 * 基于共享 OkHttp 客户端的正文来源。
 *
 * 复用网络插件的客户端，登录 Cookie、超时与代理配置和接口请求保持一致。
 *
 * @param clientProvider 惰性提供客户端，避免在容器初始化前触碰网络运行时。
 */
class HttpArticleContentSource(private val clientProvider: () -> OkHttpClient) : ArticleContentSource {
    override suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        clientProvider().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw WanFailure.Http(response.code)
            // 站点常以 302 把抓取引到验证页或登录页；落地地址已经说明来意时不再读取正文。
            if (response.request.url != request.url) redirectProblem(response.request.url)?.let { throw it.failure() }
            response.body.contentType().articleProblem()?.let { throw it.failure() }
            response.body.readBoundedArticle()
        }
    }
}

/**
 * 单篇文章的键值缓存。
 *
 * 键由文章链接派生，值与链接不一致时视为无效缓存，避免旧版本数据串到新文章。
 *
 * @param store 宿主键值存储。
 * @param article 当前文章。
 */
class WanArticleCache(store: KeyValueStore, article: Article) :
    OfflineCache<CachedArticle> by WanArticleCachePolicy(store, article, legacyWrites = true)

/**
 * 正文读取器。
 *
 * 同一链接复用同一个 [OfflineFirstResource]，重复进入阅读页不会重复发起请求；
 * 进程内资源表按访问顺序保留有界数量，超过上限时淘汰最久未使用的整页正文资源，
 * 避免连续阅读多篇文章后正文永久驻留内存。缓存新鲜期为 24 小时，正文仍可在保留期内离线回退。
 *
 * @param store 宿主键值存储。
 * @param content 正文网络来源。
 * @param clock 时间来源。
 * @param maxResources 进程内最多保留的正文资源数，必须为正数。
 */
class WanArticleReader(
    private val store: KeyValueStore,
    content: ArticleContentSource,
    private val clock: DuskClock,
    private val maxResources: Int = DEFAULT_MAX_RESOURCES,
) {
    init {
        require(maxResources > 0) { "maxResources 必须为正数，实际为 $maxResources" }
    }

    private val resourceLock = Any()
    private val boundedContent = BoundedArticleContentSource(content)

    // 访问顺序表：命中会移动到队尾，插入超过上限时淘汰队首的最久未使用资源。
    private val resources = object : LinkedHashMap<String, OfflineFirstResource<CachedArticle>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OfflineFirstResource<CachedArticle>>): Boolean =
            size > maxResources
    }

    /** 取回（必要时创建）指定文章的离线优先资源。 */
    fun resource(article: Article, strategy: OfflineStrategy = OfflineStrategy.STALE_WHILE_REVALIDATE): OfflineFirstResource<CachedArticle> =
        synchronized(resourceLock) {
            resources.getOrPut(article.link + "|" + strategy.name) {
                OfflineFirstResource(
                    cache = WanArticleCachePolicy(store, article, clock),
                    fetcher = {
                        // 站点会把验证页、登录页或错误页以 200 返回，交付与写入缓存之前先确认拿到的是文章。
                        val html = boundedContent.fetch(article.link).validateArticleContent(article.title, wanArticleSites.rule(article.link))
                        CachedArticle(link = article.link, title = article.title, html = html)
                    },
                    strategy = strategy,
                    ttlMillis = ARTICLE_TTL_MILLIS,
                    clock = clock,
                    retryPolicy = RetryPolicy { error -> !error.isDeterministicArticleFailure() },
                )
            }
        }

    /** 当前进程内保留的正文资源数量，供容量回归断言。 */
    internal fun cachedResourceCount(): Int = synchronized(resourceLock) { resources.size }

    companion object {
        /** 进程内默认最多保留的正文资源数。 */
        const val DEFAULT_MAX_RESOURCES: Int = 8

        /** 正文缓存有效期：24 小时。 */
        const val ARTICLE_TTL_MILLIS: Long = 24 * 60 * 60 * 1000L
    }
}
