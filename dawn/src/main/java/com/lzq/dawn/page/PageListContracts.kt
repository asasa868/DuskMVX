/**
 * @projectName com.lzq.dawn.page
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:22
 * @version 1.6.0
 * @description: 分页列表控制器的公开契约模型与加载器接口
 *
 * 声明分页阶段状态、刷新并发策略、单页返回模型、列表不可变状态快照及页码或游标加载器接口；
 * 不引入分页框架或界面库依赖，不内置缓存层，仅用于状态承载与并发控制策略约定。
 */
package com.lzq.dawn.page

/** 分页通道的加载阶段状态，取消态与错误态相互独立。 */
sealed interface PageLoadStatus {
    /** 空闲状态：尚未发起请求或最近一次请求已正常完成。 */
    data object Idle : PageLoadStatus

    /** 请求正在执行中。 */
    data object Loading : PageLoadStatus

    /** 最近一次请求被取消，保留已有列表与分页进度。 */
    data object Cancelled : PageLoadStatus

    /**
     * 最近一次请求因非取消异常失败，保留已有列表与重试锚点。
     *
     * @property cause 导致本次请求失败的原始异常。
     */
    data class Error(val cause: Throwable) : PageLoadStatus
}

/** 刷新并发策略，供调用方按页面交互语义显式选择。 */
enum class RefreshPolicy {
    /** 逻辑刷新仍在进行时忽略新触发，返回未接受的已完成句柄。 */
    IGNORE_WHILE_RUNNING,

    /** 立即使旧刷新与在途追加失效并取消，启动新一轮刷新并保留最新结果。 */
    LATEST,
}

/**
 * 单页数据源返回结果。
 *
 * @property items 本页返回的数据条目列表。
 * @property nextKey 下一页分页键或游标；为空时默认表示已无更多数据。
 * @property endReached 是否已到达末页；未显式指定时当下一页键为空即为真。
 */
data class PageResult<T : Any, K : Any>(
    val items: List<T>,
    val nextKey: K? = null,
    val endReached: Boolean = (nextKey == null),
)

/**
 * 分页列表的不可变状态快照。
 *
 * @property items 当前已加载并保留的不可变条目列表。
 * @property nextKey 下一次加载更多将使用的分页键或游标。
 * @property hasLoaded 是否至少成功完成过一次首载或刷新。
 * @property endReached 是否已确认到达末页且不可继续追加。
 * @property refreshStatus 首载与下拉刷新通道的当前状态。
 * @property appendStatus 加载更多通道的当前状态。
 */
data class PageListState<T : Any, K : Any>(
    val items: List<T> = emptyList(),
    val nextKey: K? = null,
    val hasLoaded: Boolean = false,
    val endReached: Boolean = false,
    val refreshStatus: PageLoadStatus = PageLoadStatus.Idle,
    val appendStatus: PageLoadStatus = PageLoadStatus.Idle,
) {
    /** 至少成功加载过一次、当前列表为空且不处于刷新或刷新异常中的空内容判断。 */
    val isEmpty: Boolean
        get() = hasLoaded && items.isEmpty() && refreshStatus == PageLoadStatus.Idle

    /** 当前是否正在执行首载或刷新。 */
    val isRefreshing: Boolean
        get() = refreshStatus is PageLoadStatus.Loading

    /** 当前是否正在执行加载更多。 */
    val isAppending: Boolean
        get() = appendStatus is PageLoadStatus.Loading

    /** 当前是否满足发起加载更多的全部前置条件。 */
    val canLoadMore: Boolean
        get() = hasLoaded &&
            !endReached &&
            nextKey != null &&
            refreshStatus !is PageLoadStatus.Loading &&
            refreshStatus !is PageLoadStatus.Error &&
            appendStatus !is PageLoadStatus.Loading &&
            appendStatus !is PageLoadStatus.Error
}

/** 通用分页加载器，适用于游标或自定义分页键模式。 */
fun interface PageLoader<T : Any, K : Any> {
    /**
     * 按传入分页键加载单页数据。
     *
     * 从主线程立即调度入口开始执行，耗时操作需由调用方显式切换调度器。
     * @param key 本次请求的分页键或游标，首刷时可为空。
     * @return 本页加载结果与下一页分页信息。
     */
    suspend fun load(key: K?): PageResult<T, K>
}

/** 页码分页加载器，入参为非空整数页码。 */
fun interface IndexedPageLoader<T : Any> {
    /**
     * 按整数页码加载单页数据。
     *
     * 从主线程立即调度入口开始执行，耗时操作需由调用方显式切换调度器。
     * @param page 本次请求的整数页码。
     * @return 本页加载结果与下一页分页信息。
     */
    suspend fun load(page: Int): PageResult<T, Int>
}
