/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 09:10
 * @version 2.1.0
 * @description: 离线优先的单资源加载原语
 *
 * 缓存读写由宿主通过 [OfflineCache] 提供，本类只负责策略选择、TTL 判定、
 * 单飞刷新与状态发布；缓存异常不会覆盖网络结果，取消立即穿透。
 */
package com.lzq.dusk.core.state

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.util.DuskClock

/** 离线优先策略。 */
enum class OfflineStrategy {
    /** 缓存未过期时直接使用缓存，过期后先发缓存再后台刷新。 */
    CACHE_FIRST,

    /** 优先请求网络，失败时回退缓存并记录错误。 */
    NETWORK_FIRST,

    /** 立即发布缓存（无论是否过期），随后后台刷新覆盖。 */
    STALE_WHILE_REVALIDATE,
}

/** 当前数据的来源。 */
enum class OfflineDataSource {
    /** 来自宿主的离线缓存。 */
    CACHE,

    /** 来自本次网络请求。 */
    NETWORK,
}

/**
 * 离线优先资源的不可变状态快照。
 *
 * @param data 当前可展示的数据，首次加载完成前为空。
 * @param source 当前数据的来源，尚无数据时为空。
 * @param updatedAtMillis 当前数据的写入时间（毫秒），尚无数据时为空。
 * @param isRefreshing 是否有进行中的加载任务。
 * @param error 最近一次失败；缓存读写异常也会在此暴露，但不会覆盖已有的网络结果。
 */
data class OfflineState<T>(
    val data: T?,
    val source: OfflineDataSource?,
    val updatedAtMillis: Long?,
    val isRefreshing: Boolean,
    val error: Throwable?,
)

/**
 * 一条缓存记录。
 *
 * @param data 缓存数据。
 * @param storedAtMillis 写入缓存时的毫秒时间，用于 TTL 判定。
 */
data class OfflineCacheEntry<T>(
    val data: T,
    val storedAtMillis: Long,
)

/**
 * 宿主提供的离线缓存读写边界。
 *
 * 框架不绑定任何持久化实现，宿主可用文件、数据库或键值存储自行实现。
 */
interface OfflineCache<T> {
    /** 读取缓存，不存在时返回空值；失败时抛出异常。 */
    suspend fun read(): OfflineCacheEntry<T>?

    /** 写入缓存，失败时抛出异常。 */
    suspend fun write(data: T, storedAtMillis: Long)
}

/**
 * 离线优先的单资源加载器。
 *
 * 内部只允许一个进行中的加载任务：并发的 [start] / [refresh] 返回同一个 [Job]；
 * 状态一律通过 [state] 的不可变快照发布。
 *
 * @param cache 缓存读写实现。
 * @param fetcher 网络加载逻辑，失败时抛出异常。
 * @param strategy 离线优先策略，默认先发缓存再刷新。
 * @param ttlMillis 缓存有效期毫秒数，不得为负数。
 * @param clock 时间读取实现，用于 TTL 判定与缓存时间戳。
 * @param retryPolicy 网络加载使用的重试策略。
 */
class OfflineFirstResource<T>(
    private val cache: OfflineCache<T>,
    private val fetcher: suspend () -> T,
    private val strategy: OfflineStrategy = OfflineStrategy.STALE_WHILE_REVALIDATE,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val clock: DuskClock = DuskContainer.current().clock,
    private val retryPolicy: RetryPolicy = RetryPolicy(),
) {
    init {
        require(ttlMillis >= 0L) { "ttlMillis 不得为负数，实际为 $ttlMillis" }
    }

    private val stateFlow = MutableStateFlow(OfflineState<T>(null, null, null, false, null))
    private val gate = Any()
    private var inFlight: Job? = null

    /** 当前资源状态。 */
    val state: StateFlow<OfflineState<T>> = stateFlow.asStateFlow()

    /**
     * 按策略开始加载，已有进行中的任务时直接复用。
     *
     * 与 [refresh] 的区别只在于是否强制请求网络：`CACHE_FIRST` 下缓存未过期时不会发起网络请求。
     *
     * @param scope 承载加载任务的作用域。
     * @return 本次加载任务，重复调用返回同一个进行中的任务。
     */
    fun start(scope: CoroutineScope): Job = launchLoad(scope, forceNetwork = false)

    /**
     * 强制刷新资源，忽略 TTL 直接请求网络。
     *
     * @param scope 承载加载任务的作用域。
     * @return 本次加载任务，重复调用返回同一个进行中的任务。
     */
    fun refresh(scope: CoroutineScope): Job = launchLoad(scope, forceNetwork = true)

    private fun launchLoad(scope: CoroutineScope, forceNetwork: Boolean): Job = synchronized(gate) {
        val running = inFlight
        if (running != null && !running.isCompleted) return running
        val job = scope.launch(start = CoroutineStart.LAZY) { load(forceNetwork) }
        inFlight = job
        job.invokeOnCompletion {
            synchronized(gate) { if (inFlight === job) inFlight = null }
        }
        job.start()
        job
    }

    private suspend fun load(forceNetwork: Boolean) {
        markRefreshing()
        var cacheFailure: Throwable? = null
        try {
            val cached = try {
                cache.read()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                cacheFailure = error
                null
            }
            val fresh = cached != null && !isExpired(cached)
            val loadNetwork = forceNetwork || when (strategy) {
                OfflineStrategy.CACHE_FIRST -> !fresh
                OfflineStrategy.NETWORK_FIRST -> true
                OfflineStrategy.STALE_WHILE_REVALIDATE -> true
            }

            if (strategy != OfflineStrategy.NETWORK_FIRST && cached != null) {
                publish(cached.data, OfflineDataSource.CACHE, cached.storedAtMillis, loadNetwork, cacheFailure)
            } else if (cacheFailure != null) {
                val current = stateFlow.value
                publish(current.data, current.source, current.updatedAtMillis, loadNetwork, cacheFailure)
            }
            if (!loadNetwork) return
            fetchAndStore(cached, cacheFailure)
        } finally {
            clearRefreshing()
        }
    }

    private suspend fun fetchAndStore(cached: OfflineCacheEntry<T>?, cacheFailure: Throwable?) {
        val value = try {
            retryPolicy.execute { fetcher() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            if (cacheFailure != null && cacheFailure !== error) error.addSuppressed(cacheFailure)
            val current = stateFlow.value
            publish(
                data = cached?.data ?: current.data,
                source = if (cached != null) OfflineDataSource.CACHE else current.source,
                updatedAtMillis = cached?.storedAtMillis ?: current.updatedAtMillis,
                isRefreshing = false,
                error = error,
            )
            return
        }

        val storedAt = clock.nowMillis()
        publish(value, OfflineDataSource.NETWORK, storedAt, false, null)
        try {
            cache.write(value, storedAt)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            // 缓存写入失败不影响已拿到的网络结果，但必须暴露给调用方。
            publish(value, OfflineDataSource.NETWORK, storedAt, false, error)
        }
    }

    private fun isExpired(entry: OfflineCacheEntry<T>): Boolean =
        clock.nowMillis() - entry.storedAtMillis > ttlMillis

    private fun publish(
        data: T?,
        source: OfflineDataSource?,
        updatedAtMillis: Long?,
        isRefreshing: Boolean,
        error: Throwable?,
    ) {
        stateFlow.value = OfflineState(data, source, updatedAtMillis, isRefreshing, error)
    }

    private fun markRefreshing() {
        val current = stateFlow.value
        if (!current.isRefreshing) stateFlow.value = current.copy(isRefreshing = true)
    }

    private fun clearRefreshing() {
        val current = stateFlow.value
        if (current.isRefreshing) stateFlow.value = current.copy(isRefreshing = false)
    }

    companion object {
        /** 默认缓存有效期：5 分钟。 */
        const val DEFAULT_TTL_MILLIS: Long = 5 * 60 * 1000L
    }
}
