/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:00
 * @version 2.0.0
 * @description: 分页列表状态控制器
 *
 * 以不可变分页快照对外暴露列表、页码、刷新与加载更多状态；
 * 同一时刻只允许一个加载任务在跑，重复触发直接忽略，失败后保留既有数据并可重试。
 */
package com.lzq.dusk.core.state

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.util.DuskDispatchers

/** 不可变分页状态。 */
data class PageListState<T>(
    /** 已加载的数据。 */
    val items: List<T> = emptyList(),
    /** 当前已加载到的页码，零表示尚未加载。 */
    val page: Int = 0,
    /** 是否正在刷新。 */
    val isRefreshing: Boolean = false,
    /** 是否正在加载更多。 */
    val isLoadingMore: Boolean = false,
    /** 是否还有下一页。 */
    val hasMore: Boolean = true,
    /** 最近一次失败原因，成功后被清空。 */
    val error: Throwable? = null,
)

/**
 * 分页列表控制器。
 *
 * @param pageSize 每页期望条数，用于判断是否还有下一页。
 * @param dispatchers 调度器集合。
 * @param scope 外部作用域，为空时使用控制器自建作用域。
 * @param loader 分页加载器，入参为页码（从 1 开始）与每页条数。
 */
class PageListController<T>(
    private val pageSize: Int = 20,
    private val dispatchers: DuskDispatchers = DuskContainer.current().dispatchers,
    scope: CoroutineScope? = null,
    private val loader: suspend (page: Int, pageSize: Int) -> List<T>,
) {
    private val scope = scope ?: CoroutineScope(SupervisorJob() + dispatchers.default)
    private val stateFlow = MutableStateFlow(PageListState<T>())
    private val busy = AtomicBoolean(false)

    /** 当前分页状态。 */
    val state: StateFlow<PageListState<T>> = stateFlow.asStateFlow()

    /**
     * 从第一页重新加载。
     *
     * @return 本次加载任务；已有任务在执行时返回空值。
     */
    fun refresh(): Job? = reload(1)

    /**
     * 仅在空控制器上按保存的页码重新取数，完成前不发布中间页，避免列表截断滚动位置。
     * 不序列化条目，失效游标回退首页，数据缩短时以服务端返回的末页为准。
     */
    fun restoreThrough(page: Int, maxPages: Int = 20): Job? {
        require(maxPages > 0) { "最大恢复页数必须为正数" }
        return reload(if (page in 1..maxPages) page else 1, onlyIfEmpty = true)
    }

    private var retryPage = 1

    private fun reload(target: Int, onlyIfEmpty: Boolean = false): Job? {
        if (!busy.compareAndSet(false, true)) return null
        if (onlyIfEmpty && stateFlow.value.page != 0) {
            busy.set(false)
            return null
        }
        retryPage = target
        stateFlow.update { it.copy(isRefreshing = true, isLoadingMore = false, error = null) }
        return scope.launch {
            try {
                var page = 1
                var result = loader(page, pageSize)
                val items = result.toMutableList()
                while (page < target && result.size >= pageSize) {
                    result = loader(++page, pageSize)
                    items.addAll(result)
                }
                stateFlow.update {
                    it.copy(
                        items = items,
                        page = page,
                        isRefreshing = false,
                        isLoadingMore = false,
                        hasMore = result.size >= pageSize,
                        error = null,
                    )
                }
            } catch (cancellation: CancellationException) {
                stateFlow.update { it.copy(isRefreshing = false, isLoadingMore = false) }
                throw cancellation
            } catch (error: Throwable) {
                stateFlow.update { it.copy(isRefreshing = false, isLoadingMore = false, error = error) }
            } finally {
                busy.set(false)
            }
        }
    }

    /**
     * 加载下一页。
     *
     * @return 本次加载任务；已在加载、没有下一页或正在刷新时返回空值。
     */
    fun loadMore(): Job? {
        val current = stateFlow.value
        if (!current.hasMore || current.page == 0) return null
        if (!busy.compareAndSet(false, true)) return null
        stateFlow.update { it.copy(isLoadingMore = true, error = null) }
        return scope.launch {
            try {
                val nextPage = stateFlow.value.page + 1
                val result = loader(nextPage, pageSize)
                stateFlow.update {
                    it.copy(
                        items = it.items + result,
                        page = nextPage,
                        isLoadingMore = false,
                        hasMore = result.size >= pageSize,
                        error = null,
                    )
                }
            } catch (cancellation: CancellationException) {
                stateFlow.update { it.copy(isLoadingMore = false) }
                throw cancellation
            } catch (error: Throwable) {
                stateFlow.update { it.copy(isLoadingMore = false, error = error) }
            } finally {
                busy.set(false)
            }
        }
    }

    /** 失败后重试：尚未加载过数据时重新刷新，否则重新加载下一页。 */
    fun retry(): Job? = if (stateFlow.value.page == 0) reload(retryPage) else loadMore()

    /** 释放控制器自建作用域，外部传入的作用域不受影响。 */
    fun close() {
        scope.cancel()
    }
}
