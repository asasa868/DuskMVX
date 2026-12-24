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
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineCacheEntry
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request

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
            response.body?.string().orEmpty().ifBlank { throw WanFailure.Parse }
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
class WanArticleCache(
    private val store: KeyValueStore,
    private val article: Article,
) : OfflineCache<CachedArticle> {
    private val key = CACHE_KEY_PREFIX + Integer.toHexString(article.link.hashCode())

    override suspend fun read(): OfflineCacheEntry<CachedArticle>? {
        val raw = store.read(key) ?: return null
        val cached = runCatching { WanJson.decodeFromString(CachedArticle.serializer(), raw) }.getOrNull() ?: return null
        if (cached.link != article.link || cached.html.isBlank()) return null
        return OfflineCacheEntry(cached, cached.storedAtMillis)
    }

    override suspend fun write(data: CachedArticle, storedAtMillis: Long) {
        store.write(key, WanJson.encodeToString(CachedArticle.serializer(), data.copy(storedAtMillis = storedAtMillis)))
    }

    private companion object {
        /** 正文缓存键前缀。 */
        const val CACHE_KEY_PREFIX = "reader:"
    }
}

/**
 * 正文读取器。
 *
 * 同一链接复用同一个 [OfflineFirstResource]，重复进入阅读页不会重复发起请求；
 * 进程内资源表按访问顺序保留有界数量，超过上限时淘汰最久未使用的整页正文资源，
 * 避免连续阅读多篇文章后 HTML 永久驻留内存；缓存有效期 24 小时，时间来源由宿主注入，
 * 测试可直接推进虚拟时钟。
 *
 * @param store 宿主键值存储。
 * @param content 正文网络来源。
 * @param clock 时间来源。
 * @param maxResources 进程内最多保留的正文资源数，必须为正数。
 */
class WanArticleReader(
    private val store: KeyValueStore,
    private val content: ArticleContentSource,
    private val clock: DuskClock,
    private val maxResources: Int = DEFAULT_MAX_RESOURCES,
) {
    init {
        require(maxResources > 0) { "maxResources 必须为正数，实际为 $maxResources" }
    }

    private val resourceLock = Any()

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
                    cache = WanArticleCache(store, article),
                    fetcher = {
                        val html = content.fetch(article.link)
                        CachedArticle(link = article.link, title = article.title, html = html)
                    },
                    strategy = strategy,
                    ttlMillis = ARTICLE_TTL_MILLIS,
                    clock = clock,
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
