/**
 * @projectName com.example.dusk.consumer23
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 11:30
 * @version 2.3.0
 * @description: 离线优先示例
 *
 * 缓存读写由宿主实现，框架只负责策略选择、TTL 判定、单飞刷新与状态发布。
 */
package com.example.dusk.consumer23

import com.lzq.dusk.core.state.OfflineCache
import com.lzq.dusk.core.state.OfflineCacheEntry
import com.lzq.dusk.core.state.OfflineFirstResource
import com.lzq.dusk.core.state.OfflineState
import com.lzq.dusk.core.state.OfflineStrategy
import com.lzq.dusk.core.state.RetryPolicy
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 缓存落盘格式：业务数据 + 写入时间，写入时间用于 TTL 判定。 */
@Serializable
private data class CachedArticle(val data: Article, val storedAtMillis: Long)

/** 用键值存储承载单条离线缓存。 */
class JsonArticleCache(
    private val store: KeyValueStore,
    private val key: String = "offline.article",
) : OfflineCache<Article> {
    override suspend fun read(): OfflineCacheEntry<Article>? {
        val raw = store.read(key) ?: return null
        val cached = Json.decodeFromString<CachedArticle>(raw)
        return OfflineCacheEntry(cached.data, cached.storedAtMillis)
    }

    override suspend fun write(data: Article, storedAtMillis: Long) {
        store.write(key, Json.encodeToString(CachedArticle(data, storedAtMillis)))
    }
}

/** 无参形态：默认 `STALE_WHILE_REVALIDATE` + 5 分钟 TTL。 */
fun articleResource(
    store: KeyValueStore,
    clock: DuskClock,
    fetch: suspend () -> Article,
): OfflineFirstResource<Article> = OfflineFirstResource(
    cache = JsonArticleCache(store),
    fetcher = fetch,
    clock = clock,
)

/** 有参形态：按业务指定策略、TTL 与重试策略。 */
fun cachedArticleResource(
    store: KeyValueStore,
    clock: DuskClock,
    strategy: OfflineStrategy,
    ttlMillis: Long,
    retryPolicy: RetryPolicy,
    fetch: suspend () -> Article,
): OfflineFirstResource<Article> = OfflineFirstResource(
    cache = JsonArticleCache(store),
    fetcher = fetch,
    strategy = strategy,
    ttlMillis = ttlMillis,
    clock = clock,
    retryPolicy = retryPolicy,
)

/** 订阅状态：首次先出缓存，随后被网络结果覆盖。 */
fun CoroutineScope.renderArticle(
    resource: OfflineFirstResource<Article>,
    render: (OfflineState<Article>) -> Unit,
) {
    resource.start(this)
    launch { resource.state.collect(render) }
}

/** 用户下拉刷新：忽略 TTL 直接请求网络。 */
fun refreshArticle(resource: OfflineFirstResource<Article>, scope: CoroutineScope) {
    resource.refresh(scope)
}

/** 只对网络类异常重试：最多 3 次、500ms 起、指数退避、20% 抖动。 */
val networkRetryPolicy = RetryPolicy(
    maxAttempts = 3,
    initialDelayMillis = 500L,
    maxDelayMillis = 30_000L,
    multiplier = 2.0,
    jitterRatio = 0.2,
    isRetryable = { error -> error is java.io.IOException },
)

/** 直接复用重试策略执行任意挂起逻辑。 */
suspend fun <T> withRetry(block: suspend (attempt: Int) -> T): T =
    networkRetryPolicy.execute(block)
