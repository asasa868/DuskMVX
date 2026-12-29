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

import androidx.annotation.AnyThread
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.util.DuskDispatchers
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive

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
 * @param scope 宿主作用域，取消会传递给控制器，关闭控制器不会取消宿主。
 * @param loader 分页加载器，入参为页码（从 1 开始）与每页条数。
 */
@AnyThread
class PageListController<T>(
    private val pageSize: Int = 20,
    private val dispatchers: DuskDispatchers = DuskContainer.current().dispatchers,
    scope: CoroutineScope? = null,
    private val loader: suspend (page: Int, pageSize: Int) -> List<T>,
) {
    private val scope = CoroutineScope(
        (scope?.coroutineContext ?: dispatchers.default) + SupervisorJob(scope?.coroutineContext?.get(Job)),
    )
    private val stateFlow = MutableStateFlow(PageListState<T>())
    private val busy = AtomicBoolean(false)
    private var failedRequest: Request? = null

    private data class Request(val target: Int, val append: Boolean)

    /** 当前分页状态。 */
    val state: StateFlow<PageListState<T>> = stateFlow.asStateFlow()

    /**
     * 从第一页重新加载。
     *
     * @return 本次加载任务；已有任务在执行或已关闭时返回空值。
     */
    fun refresh(): Job? = load { Request(target = 1, append = false) }

    /**
     * 仅在空控制器上按保存的页码重新取数，完成前不发布中间页，避免列表截断滚动位置。
     * 不序列化条目，失效游标回退首页，数据缩短时以服务端返回的末页为准。
     */
    fun restoreThrough(page: Int, maxPages: Int = 20): Job? {
        require(maxPages > 0) {
            DuskErrorText.resolveKey("dusk_error_page_list_maximum_restore_page_count_must_positive")
        }
        val target = if (page in 1..maxPages) page else 1
        return load { if (it.page == 0) Request(target, append = false) else null }
    }

    /**
     * 加载下一页。
     *
     * @return 本次加载任务；尚未加载首页、没有下一页、正在加载或已关闭时返回空值。
     */
    fun loadMore(): Job? = load { current ->
        if (current.hasMore && current.page > 0) Request(current.page + 1, append = true) else null
    }

    /** 重试最近失败的刷新、恢复或追加，沿用原目标页。无失败记录、正在加载或已关闭时返回空值。 */
    fun retry(): Job? = load { failedRequest }

    private fun load(select: (PageListState<T>) -> Request?): Job? {
        // 取得独占权后再读取快照和失败动作，避免并发请求使用过期页码。
        if (!scope.isActive || !busy.compareAndSet(false, true)) return null
        val current = stateFlow.value
        val request = select(current)
        if (request == null) {
            busy.set(false)
            return null
        }
        stateFlow.value = current.copy(isRefreshing = !request.append, isLoadingMore = request.append, error = null)
        var completed = current

        // 任务可能在执行协程体前就被取消，只有完成后才发布最终快照并放行下一次请求。
        fun finish(cause: Throwable?) {
            val next = when (cause) {
                null -> completed
                is CancellationException -> current
                else -> current.copy(error = cause)
            }
            if (cause !is CancellationException) failedRequest = request.takeIf { next.error != null }
            stateFlow.value = next
            busy.set(false)
        }

        val job = try {
            scope.async {
                completed = try {
                    fetch(request, current)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Throwable) {
                    current.copy(error = error)
                }
            }
        } catch (error: Throwable) {
            finish(error)
            throw error
        }
        job.invokeOnCompletion { finish(it) }
        return job
    }

    private suspend fun fetch(request: Request, current: PageListState<T>): PageListState<T> {
        var page = if (request.append) request.target else 1
        var result = loader(page, pageSize)
        if (request.append) {
            return PageListState(items = current.items + result, page = page, hasMore = result.size >= pageSize)
        }
        val items = result.toMutableList()
        while (page < request.target && result.size >= pageSize) {
            currentCoroutineContext().ensureActive()
            result = loader(++page, pageSize)
            items.addAll(result)
        }
        return PageListState(items = items, page = page, hasMore = result.size >= pageSize)
    }

    /** 释放控制器自建作用域，外部传入的作用域不受影响。 */
    fun close() {
        scope.cancel()
    }
}
