/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/27 09:43
 * @version 2.11.3
 * @description: 为离线正文键实施容量与保留期限制
 *
 * 保留现有正文键和序列化格式，用独立索引追踪总量及最近访问顺序。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineCacheEntry
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import okio.utf8Size

internal const val WAN_ARTICLE_CACHE_MAX_BYTES = 8 * 1024 * 1024
internal const val WAN_ARTICLE_CACHE_MAX_ENTRIES = 64
internal const val WAN_ARTICLE_CACHE_RETENTION_MILLIS = 7 * 24 * 60 * 60 * 1000L

internal class WanArticleCachePolicy(
    private val store: KeyValueStore,
    private val article: Article,
    private val clock: DuskClock? = null,
    private val sites: WanArticleSites = wanArticleSites,
    private val legacyWrites: Boolean = false,
) : OfflineCache<CachedArticle> {
    private val key = articleCacheKey(article.link)
    private val rule = sites.rule(article.link)

    override suspend fun read(): OfflineCacheEntry<CachedArticle>? = mutex.withLock {
        val nowMillis = clock?.nowMillis()
        val index = loadIndex()
        val expired = evictExpired(index, nowMillis)
        if (key in expired) {
            saveIndex(index)
            return@withLock null
        }
        val raw = store.read(key)
        if (raw == null) {
            if (index.remove(key) != null || expired.isNotEmpty()) saveIndex(index)
            return@withLock null
        }
        val size = if (raw.length <= WAN_ARTICLE_CACHE_MAX_BYTES) raw.utf8Size() else Long.MAX_VALUE
        val cached = if (size <= WAN_ARTICLE_CACHE_MAX_BYTES) decodeArticle(raw) else null
        if (cached != null && cached.link != article.link) {
            // 旧键可能相撞。读错链接时保留真正拥有该键的正文，也不刷新它的访问顺序。
            if (expired.isNotEmpty()) saveIndex(index)
            return@withLock null
        }
        val storedAt = cached?.storedAtMillis?.takeIf { it > 0L }
            ?: index[key]?.storedAtMillis?.takeIf { it > 0L }
            ?: nowMillis ?: 0L
        if (cached == null || !isValidArticle(cached) || isExpired(storedAt, nowMillis)) {
            store.remove(key)
            index.remove(key)
            saveIndex(index)
            return@withLock null
        }
        val record = ArticleCacheRecord(key, size, storedAt)
        if (index.values.lastOrNull() != record || expired.isNotEmpty()) {
            index.remove(key)
            makeRoom(index, size)
            index[key] = record
            saveIndex(index)
        }
        OfflineCacheEntry(cached, cached.storedAtMillis)
    }

    override suspend fun write(data: CachedArticle, storedAtMillis: Long) {
        val sameLink = data.link == article.link
        // 旧入口允许通过同一历史键写入，仍以实际正文链接判定，并在读取时复核链接。
        if (!sameLink && (!legacyWrites || articleCacheKey(data.link) != key)) throw WanFailure.Parse
        data.html.validateArticleHtml().validateArticleContent(
            if (sameLink) article.title else data.title,
            if (sameLink) rule else sites.rule(data.link),
        )
        val raw = WanJson.encodeToString(CachedArticle.serializer(), data.copy(storedAtMillis = storedAtMillis))
        val size = raw.utf8Size()
        if (size > WAN_ARTICLE_CACHE_MAX_BYTES) {
            throw WanFailure.Business(WAN_ARTICLE_TOO_LARGE_CODE, "正文存储记录超过大小上限")
        }
        mutex.withLock {
            val index = loadIndex()
            val existing = store.read(key)?.takeIf { it.length <= WAN_ARTICLE_CACHE_MAX_BYTES }?.let(::decodeArticle)
            if (existing != null && existing.link != data.link &&
                !isExpired(index[key]?.storedAtMillis ?: existing.storedAtMillis, storedAtMillis) && isValidArticle(existing)
            ) throw WanFailure.Parse
            evictExpired(index, storedAtMillis)
            val previous = index.remove(key)
            // 宿主的批量写入可能不支持事务。先登记较大的体积，写入失败时也涵盖旧值。
            val reserved = maxOf(previous?.bytes ?: 0L, size)
            makeRoom(index, reserved)
            index[key] = ArticleCacheRecord(key, reserved, storedAtMillis)
            store.writeAll(linkedMapOf(indexKey to encodeIndex(index), key to raw))
            if (reserved != size) {
                index[key] = ArticleCacheRecord(key, size, storedAtMillis)
                saveIndex(index)
            }
        }
    }

    private suspend fun evictExpired(index: MutableMap<String, ArticleCacheRecord>, nowMillis: Long?): List<String> =
        index.values.filter { isExpired(it.storedAtMillis, nowMillis) }.map { record ->
            store.remove(record.key)
            index.remove(record.key)
            record.key
        }

    private suspend fun makeRoom(index: MutableMap<String, ArticleCacheRecord>, incomingBytes: Long) {
        var total = index.values.sumOf { it.bytes }
        val entries = index.values.iterator()
        while (index.size >= WAN_ARTICLE_CACHE_MAX_ENTRIES || total + incomingBytes > WAN_ARTICLE_CACHE_MAX_BYTES) {
            val oldest = entries.next()
            store.remove(oldest.key)
            total -= oldest.bytes
            entries.remove()
        }
    }

    private suspend fun loadIndex(): MutableMap<String, ArticleCacheRecord> {
        val raw = store.read(indexKey) ?: return linkedMapOf()
        val records = if (raw.length <= maxIndexLength) {
            try {
                WanJson.decodeFromString<List<ArticleCacheRecord>>(raw)
            } catch (_: SerializationException) {
                emptyList()
            }
        } else {
            emptyList()
        }
        return records.filter { articleKeyPattern.matches(it.key) && it.bytes in 1L..WAN_ARTICLE_CACHE_MAX_BYTES.toLong() }
            .associateByTo(linkedMapOf(), ArticleCacheRecord::key)
    }

    private suspend fun saveIndex(index: Map<String, ArticleCacheRecord>) = store.write(indexKey, encodeIndex(index))

    private fun encodeIndex(index: Map<String, ArticleCacheRecord>) = WanJson.encodeToString(index.values.toList())

    private fun decodeArticle(raw: String): CachedArticle? = try {
        WanJson.decodeFromString(CachedArticle.serializer(), raw)
    } catch (_: SerializationException) {
        null
    }

    /** 大小与内容都合格的缓存才算有效；旧版本存下的验证页、登录页在这里被淘汰。 */
    private fun isValidArticle(cached: CachedArticle): Boolean = try {
        cached.html.validateArticleHtml()
        cached.html.validateArticleContent(cached.title, sites.rule(cached.link))
        true
    } catch (_: WanFailure) {
        false
    }

    private fun isExpired(storedAtMillis: Long, nowMillis: Long?): Boolean =
        nowMillis != null && storedAtMillis > 0L && nowMillis - storedAtMillis > WAN_ARTICLE_CACHE_RETENTION_MILLIS

    private companion object {
        fun articleCacheKey(link: String): String = "reader:" + Integer.toHexString(link.hashCode())

        const val indexKey = "reader-index:v1"
        const val maxIndexLength = WAN_ARTICLE_CACHE_MAX_ENTRIES * 128
        val articleKeyPattern = Regex("reader:[0-9a-f]{1,8}")
        // 多个策略或读取器可能操作同一宿主存储，索引更新必须串行。
        val mutex = Mutex()
    }
}

@Serializable
private data class ArticleCacheRecord(val key: String, val bytes: Long, val storedAtMillis: Long)
