/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 09:41"
 * @version 2.11.3
 * @description 列表分页与请求版本归约
 *
 * 请求固定会话、版本与页码，只有仍在等待该请求的页面可以接收结果。
 */
package com.example.duskmvx.wanandroid.core

internal object FeedReducer {
    data class Request(val key: PageKey, val session: Long, val revision: Long, val page: Int, val append: Boolean)

    fun refresh(state: WanState, key: PageKey): Request =
        Request(key, state.session, (state.pages[key]?.revision ?: 0L) + 1, key.feed.start, append = false)

    fun append(state: WanState, key: PageKey, retry: Boolean = false): Request? {
        val current = state.pages[key] ?: return null
        if (current.loading || current.over || current.appending) return null
        if (current.error != null && !(retry && current.retryAppend)) return null
        return Request(key, state.session, current.revision, current.next, append = true)
    }

    fun begin(state: WanState, request: Request): WanState {
        val current = state.pages[request.key] ?: FeedState(next = request.page)
        val page = if (request.append) {
            current.copy(appending = true, error = null, cancelled = false)
        } else {
            current.copy(started = true, loading = true, appending = false, error = null,
                revision = request.revision, retryAppend = false, cancelled = false)
        }
        return state.withPage(request.key, page)
    }

    fun loginRequired(state: WanState, key: PageKey): WanState =
        state.withPage(key, FeedState(started = true, next = key.feed.start, error = WanFailure.LoginRequired))

    fun cancel(state: WanState, key: PageKey): WanState {
        val current = state.pages[key] ?: FeedState(next = key.feed.start)
        // 取消后可能立即重试同一页，迟到的失败不能结束新请求。
        val revision = if (current.loading || current.appending) current.revision + 1 else current.revision
        return state.withPage(key, current.copy(loading = false, appending = false, cancelled = true, revision = revision))
    }

    fun success(state: WanState, request: Request, result: FeedPage, signedIn: Boolean): WanState {
        val current = activePage(state, request) ?: return state
        val key = request.key
        val rows = if (request.append) current.items + result.items else result.items
        val page = FeedState(
            items = rows.distinctBy(::rowIdentity), started = true, next = result.next, over = result.over,
            revision = request.revision, header = if (request.append) current.header else result.header,
        )
        // 这里只更新服务端快照，队列意图和已确认收藏仍由收藏网关裁决。
        val snapshots = if (signedIn && key.feed != Feed.HISTORY) {
            state.favoriteSnapshots + result.items.filterIsInstance<Article>().filter { it.link.isNotBlank() }
                .associate { articleIdentity(it) to it.collect }
        } else state.favoriteSnapshots
        return state.copy(
            pages = state.pages + (key to page),
            favoriteSnapshots = snapshots,
            unread = if (!request.append && key.feed == Feed.UNREAD) 0 else state.unread,
        )
    }

    fun failure(state: WanState, request: Request, error: WanFailure): WanState {
        val current = activePage(state, request) ?: return state
        return state.withPage(request.key, current.copy(
            loading = false, appending = false, error = error, retryAppend = request.append,
        ))
    }

    private fun activePage(state: WanState, request: Request): FeedState? {
        val page = state.pages[request.key] ?: return null
        if (state.session != request.session || page.revision != request.revision) return null
        return page.takeIf { if (request.append) it.appending && it.next == request.page else it.loading }
    }

    private fun WanState.withPage(key: PageKey, page: FeedState) = copy(pages = pages + (key to page))
}
