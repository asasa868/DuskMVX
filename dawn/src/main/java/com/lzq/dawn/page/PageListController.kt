/**
 * @projectName com.lzq.dawn.page
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:22
 * @version 1.6.0
 * @description: 可组合到视图模型中的分页列表控制器
 *
 * 统一支持页码与游标两种分页模式，内部复用既有页面控制器管理监督子任务与寿命周期；
 * 构造、刷新、加载更多、重试、取消、重置与关闭必须在主线程调用，状态读取与句柄取消线程安全；
 * 刷新默认采用运行中忽略重复触发策略，支持显式指定最新结果获胜以拦截慢请求覆盖快请求。
 */
package com.lzq.dawn.page

import android.os.Looper
import androidx.annotation.MainThread
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 可组合到现有视图模型中的分页列表控制器，支持页码与游标两种分页模式。
 *
 * 构造、刷新、加载更多、重试、取消、重置与关闭均要求在主线程调用；
 * 状态读取与单任务句柄取消可在任意线程安全执行。
 * 内部复用页面控制器管理任务生命周期；传入作用域必须包含宿主任务，
 * 宿主取消时自动清理，显式关闭不取消借用的宿主作用域。
 */
class PageListController<T : Any, K : Any> private constructor(
    parentScope: CoroutineScope,
    private val initialKey: K?,
    private val itemKey: ((T) -> Any)?,
    private val loader: PageLoader<T, K>,
) : PageStateSource<PageListState<T, K>>, AutoCloseable {

    private val controller = PageController<PageListState<T, K>, Nothing>(PageListState(), parentScope)
    private val parent = parentScope.coroutineContext[Job]!!
    private val lock = Any()
    private val cleanupSupervisor = SupervisorJob(parent)
    private val cleanupScope = CoroutineScope(parentScope.coroutineContext + cleanupSupervisor + Dispatchers.Main.immediate)
    private val lifetime = Job(parent)

    private var closed = false
    private var generation = 0L
    private var refreshHandle: TaskHandle? = null
    private var appendHandle: TaskHandle? = null

    /** 当前不可变分页列表状态流，初值立即可读。 */
    override val state: StateFlow<PageListState<T, K>> = controller.state

    init {
        lifetime.invokeOnCompletion { markClosed() }
        if (!parent.isActive) {
            markClosed()
        }
    }

    /**
     * 发起首次加载或刷新；失败或取消时完整保留当前已加载列表与分页进度。
     *
     * @param policy 刷新并发策略，默认为运行中忽略重复触发。
     * @return 本次刷新对应的任务句柄；被忽略时返回未接受的独立已完成句柄。
     * @throws IllegalStateException 非主线程调用或控制器已关闭时抛出。
     */
    @MainThread
    fun refresh(policy: RefreshPolicy = RefreshPolicy.IGNORE_WHILE_RUNNING): TaskHandle {
        requireMainThread()
        val expectedGen: Long
        val previousAppend: TaskHandle?
        synchronized(lock) {
            check(!closed) { "分页控制器已经关闭" }
            if (policy == RefreshPolicy.IGNORE_WHILE_RUNNING && state.value.isRefreshing) {
                return rejectedHandle()
            }
            expectedGen = ++generation
            previousAppend = appendHandle
            appendHandle = null
        }
        previousAppend?.cancel()
        controller.updateState {
            it.copy(
                refreshStatus = PageLoadStatus.Loading,
                appendStatus = PageLoadStatus.Idle,
            )
        }
        // 对内部固定使用最新获胜策略，避免活动同键切换策略触发异常。
        val handle = controller.launchTask(
            key = REFRESH_TASK_KEY,
            policy = TaskPolicy.LATEST,
            onFailure = TaskFailure { task, error ->
                if (isCurrentGeneration(expectedGen)) {
                    task.updateState { old ->
                        old.copy(refreshStatus = PageLoadStatus.Error(error))
                    }
                }
            },
            block = PageTask { task ->
                val result = loader.load(initialKey)
                val sanitized = sanitizeItems(result.items)
                val endReached = result.endReached || result.nextKey == null
                if (isCurrentGeneration(expectedGen)) {
                    task.updateState {
                        PageListState(
                            items = sanitized,
                            nextKey = result.nextKey,
                            hasLoaded = true,
                            endReached = endReached,
                            refreshStatus = PageLoadStatus.Idle,
                            appendStatus = PageLoadStatus.Idle,
                        )
                    }
                }
            },
        )
        registerHandle(handle, expectedGen, isRefresh = true)
        observeExternalCancellation(handle, expectedGen, isRefresh = true)
        return handle
    }

    /**
     * 基于当前分页锚点追加下一页；未首载、已末页、出错或已有加载中请求时忽略。
     *
     * @return 本次追加对应的任务句柄；前置条件不满足或运行中重复触发时返回未接受句柄。
     * @throws IllegalStateException 非主线程调用或控制器已关闭时抛出。
     */
    @MainThread
    fun loadMore(): TaskHandle = startAppend(allowFromError = false)

    /**
     * 根据当前失败或未完成通道恢复加载。
     *
     * 追加失败时仅重试当前页码或游标的加载更多；
     * 否则若处于刷新失败、刷新取消或尚未加载状态则发起刷新；其余情况忽略。
     * @return 触发重试的任务句柄，或无需重试时返回未接受句柄。
     * @throws IllegalStateException 非主线程调用或控制器已关闭时抛出。
     */
    @MainThread
    fun retry(): TaskHandle {
        requireMainThread()
        checkOpen()
        val current = state.value
        return when {
            current.appendStatus is PageLoadStatus.Error -> startAppend(allowFromError = true)
            current.refreshStatus is PageLoadStatus.Error ||
                current.refreshStatus is PageLoadStatus.Cancelled ||
                !current.hasLoaded -> refresh(RefreshPolicy.IGNORE_WHILE_RUNNING)
            else -> rejectedHandle()
        }
    }

    /**
     * 主动取消在途的刷新与加载更多请求；保留已有列表数据并将活动通道置为取消态。
     *
     * @throws IllegalStateException 非主线程调用时抛出。
     */
    @MainThread
    fun cancel() {
        requireMainThread()
        val pendingRefresh: TaskHandle?
        val pendingAppend: TaskHandle?
        synchronized(lock) {
            if (closed) return
            generation++
            pendingRefresh = refreshHandle
            pendingAppend = appendHandle
            refreshHandle = null
            appendHandle = null
        }
        pendingRefresh?.cancel()
        pendingAppend?.cancel()
        controller.updateState { old ->
            val nextRefresh = if (old.refreshStatus is PageLoadStatus.Loading) PageLoadStatus.Cancelled else old.refreshStatus
            val nextAppend = if (old.appendStatus is PageLoadStatus.Loading) PageLoadStatus.Cancelled else old.appendStatus
            if (nextRefresh == old.refreshStatus && nextAppend == old.appendStatus) {
                old
            } else {
                old.copy(refreshStatus = nextRefresh, appendStatus = nextAppend)
            }
        }
    }

    /**
     * 取消在途请求并清空已加载列表与分页进度，恢复初始未加载状态。
     *
     * @throws IllegalStateException 非主线程调用或控制器已关闭时抛出。
     */
    @MainThread
    fun reset() {
        requireMainThread()
        val pendingRefresh: TaskHandle?
        val pendingAppend: TaskHandle?
        synchronized(lock) {
            check(!closed) { "分页控制器已经关闭" }
            generation++
            pendingRefresh = refreshHandle
            pendingAppend = appendHandle
            refreshHandle = null
            appendHandle = null
        }
        pendingRefresh?.cancel()
        pendingAppend?.cancel()
        controller.updateState { PageListState() }
    }

    /**
     * 幂等关闭本控制器并取消其自身子任务，不取消借用的宿主作用域。
     *
     * @throws IllegalStateException 非主线程调用时抛出。
     */
    @MainThread
    override fun close() {
        requireMainThread()
        markClosed()
        controller.close()
    }

    private fun startAppend(allowFromError: Boolean): TaskHandle {
        requireMainThread()
        val targetKey: K?
        val expectedGen: Long
        synchronized(lock) {
            check(!closed) { "分页控制器已经关闭" }
            val current = state.value
            val eligible = if (allowFromError) {
                current.hasLoaded &&
                    !current.endReached &&
                    current.nextKey != null &&
                    current.refreshStatus !is PageLoadStatus.Loading &&
                    current.refreshStatus !is PageLoadStatus.Error &&
                    current.appendStatus is PageLoadStatus.Error
            } else {
                current.canLoadMore
            }
            if (!eligible || (controller.tasks.value.activeByKey[APPEND_TASK_KEY] ?: 0) > 0) {
                return rejectedHandle()
            }
            targetKey = current.nextKey
            expectedGen = generation
        }
        val previousAppendStatus = state.value.appendStatus
        controller.updateState { it.copy(appendStatus = PageLoadStatus.Loading) }
        val handle = controller.launchTask(
            key = APPEND_TASK_KEY,
            policy = TaskPolicy.IGNORE_WHILE_RUNNING,
            onFailure = TaskFailure { task, error ->
                if (isCurrentGeneration(expectedGen)) {
                    task.updateState { old ->
                        old.copy(appendStatus = PageLoadStatus.Error(error))
                    }
                }
            },
            block = PageTask { task ->
                val result = loader.load(targetKey)
                val endReached = result.endReached || result.nextKey == null
                if (isCurrentGeneration(expectedGen)) {
                    task.updateState { old ->
                        old.copy(
                            items = mergeItems(old.items, result.items),
                            nextKey = result.nextKey,
                            endReached = endReached,
                            appendStatus = PageLoadStatus.Idle,
                        )
                    }
                }
            },
        )
        if (!handle.accepted) {
            if (isCurrentGeneration(expectedGen) && state.value.appendStatus is PageLoadStatus.Loading) {
                controller.updateState { it.copy(appendStatus = previousAppendStatus) }
            }
            return handle
        }
        registerHandle(handle, expectedGen, isRefresh = false)
        observeExternalCancellation(handle, expectedGen, isRefresh = false)
        return handle
    }

    private fun registerHandle(handle: TaskHandle, expectedGen: Long, isRefresh: Boolean) {
        synchronized(lock) {
            if (closed || generation != expectedGen || !handle.job.isActive) return
            if (isRefresh) {
                refreshHandle = handle
            } else {
                appendHandle = handle
            }
        }
    }

    private fun observeExternalCancellation(handle: TaskHandle, expectedGen: Long, isRefresh: Boolean) {
        handle.job.invokeOnCompletion { cause ->
            val shouldMarkCancelled = synchronized(lock) {
                if (isRefresh) {
                    if (refreshHandle === handle) refreshHandle = null
                } else {
                    if (appendHandle === handle) appendHandle = null
                }
                !closed && cause is CancellationException && generation == expectedGen
            }
            if (shouldMarkCancelled) {
                if (isMainThread()) {
                    markChannelCancelled(expectedGen, isRefresh)
                } else {
                    cleanupScope.launch(Dispatchers.Main.immediate) {
                        markChannelCancelled(expectedGen, isRefresh)
                    }
                }
            }
        }
    }

    private fun markChannelCancelled(expectedGen: Long, isRefresh: Boolean) {
        if (!isCurrentGeneration(expectedGen)) return
        try {
            controller.updateState { old ->
                if (isRefresh) {
                    if (old.refreshStatus is PageLoadStatus.Loading) {
                        old.copy(refreshStatus = PageLoadStatus.Cancelled)
                    } else {
                        old
                    }
                } else {
                    if (old.appendStatus is PageLoadStatus.Loading) {
                        old.copy(appendStatus = PageLoadStatus.Cancelled)
                    } else {
                        old
                    }
                }
            }
        } catch (_: IllegalStateException) {
            // 与关闭并发发生时忽略状态回写
        }
    }

    private fun sanitizeItems(items: List<T>): List<T> {
        val distinct = if (itemKey == null) items else items.distinctBy(itemKey)
        if (distinct.isEmpty()) return emptyList()
        return Collections.unmodifiableList(ArrayList(distinct))
    }

    private fun mergeItems(existing: List<T>, incoming: List<T>): List<T> {
        if (incoming.isEmpty()) return existing
        val combined = ArrayList<T>(existing.size + incoming.size)
        combined.addAll(existing)
        combined.addAll(incoming)
        val distinct = if (itemKey == null) combined else combined.distinctBy(itemKey)
        if (distinct.isEmpty()) return emptyList()
        return Collections.unmodifiableList(ArrayList(distinct))
    }

    private fun checkOpen() {
        synchronized(lock) {
            check(!closed) { "分页控制器已经关闭" }
        }
    }

    private fun isCurrentGeneration(expectedGen: Long): Boolean = synchronized(lock) {
        !closed && generation == expectedGen
    }

    private fun markClosed() {
        synchronized(lock) {
            if (closed) return
            closed = true
            generation++
            refreshHandle = null
            appendHandle = null
        }
        cleanupSupervisor.cancel()
        lifetime.cancel()
    }

    private fun rejectedHandle(): TaskHandle = RejectedTaskHandle(Job().also { it.complete() })

    private class RejectedTaskHandle(override val job: Job) : TaskHandle {
        override val accepted: Boolean = false
        override fun cancel() {
            job.cancel()
        }
    }

    companion object {
        private const val REFRESH_TASK_KEY = "refresh"
        private const val APPEND_TASK_KEY = "append"

        /**
         * 创建页码模式的分页列表控制器。
         *
         * @param parentScope 宿主协程作用域，必须包含宿主任务。
         * @param startPage 首次加载使用的起始页码，默认为零。
         * @param itemKey 可选条目唯一键提取器，配置后按首次出现顺序自动去重。
         * @param loader 页码分页加载器。
         * @return 页码模式分页列表控制器实例。
         * @throws IllegalStateException 不在主线程构造时抛出。
         * @throws IllegalArgumentException 传入作用域不包含宿主任务时抛出。
         */
        @MainThread
        fun <T : Any> indexed(
            parentScope: CoroutineScope,
            startPage: Int = 0,
            itemKey: ((T) -> Any)? = null,
            loader: IndexedPageLoader<T>,
        ): PageListController<T, Int> {
            return PageListController(
                parentScope = parentScope,
                initialKey = startPage,
                itemKey = itemKey,
                loader = PageLoader { page -> loader.load(requireNotNull(page)) },
            )
        }

        /**
         * 创建游标模式的分页列表控制器。
         *
         * @param parentScope 宿主协程作用域，必须包含宿主任务。
         * @param initialCursor 首次加载使用的初始游标，默认为空。
         * @param itemKey 可选条目唯一键提取器，配置后按首次出现顺序自动去重。
         * @param loader 游标分页加载器。
         * @return 游标模式分页列表控制器实例。
         * @throws IllegalStateException 不在主线程构造时抛出。
         * @throws IllegalArgumentException 传入作用域不包含宿主任务时抛出。
         */
        @MainThread
        fun <T : Any, K : Any> cursor(
            parentScope: CoroutineScope,
            initialCursor: K? = null,
            itemKey: ((T) -> Any)? = null,
            loader: PageLoader<T, K>,
        ): PageListController<T, K> {
            return PageListController(
                parentScope = parentScope,
                initialKey = initialCursor,
                itemKey = itemKey,
                loader = loader,
            )
        }
    }
}

private fun isMainThread(): Boolean =
    Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper()

private fun requireMainThread() {
    check(isMainThread()) {
        "分页控制器的此操作必须在主线程调用"
    }
}
