/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 统一分页并发、重试、取消与生命周期回归
 *
 * 2.0 的首页、搜索与公众号文章共用同一套页面状态：慢前快后不得覆盖、刷新打断在途追加、
 * 追加失败不跳页、主动取消保留内容、控制器关闭后不再发起请求。
 */
package com.example.duskmvx.wanandroid.core

import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** 基于可控挂起接口验证统一分页的并发、错误重试、取消与清理。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanPageListControllerTest {
    private val calls = mutableListOf<Pair<PageKey, Int>>()
    private val extras = mutableListOf<String>()

    private fun model(source: TestArticleFeed) = feedModel(calls, extras, source)

    private fun pages(key: PageKey) = calls.filter { it.first == key }.map { it.second }

    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun FeedState.ids(): List<Int> = items.map { (it as Article).id }

    @Test
    fun shortPagesKeepCursorAcrossAppendFailureAndRetry() = check {
        for (key in listOf(PageKey(Feed.SEARCH, query = "短页"), PageKey(Feed.QA))) {
            val first = Article(7, "第一条", "https://example.com/7", collect = true)
            val second = Article(8, "第二条", "https://example.com/8")
            var fail = true
            val model = model { _, page ->
                when {
                    page == key.feed.start -> articlePage(false, first, first)
                    fail -> throw WanFailure.Timeout
                    else -> articlePage(true, first, second)
                }
            }
            fun page() = model.state.value.pages.getValue(key)
            model.enter(key)
            assertTrue(page().loading)
            advanceUntilIdle()
            assertEquals(listOf(7), page().ids())
            assertEquals(key.feed.start + 1, page().next)
            assertFalse(page().over)

            model.append(key)
            assertTrue(page().appending)
            advanceUntilIdle()
            assertEquals(WanFailure.Timeout, page().error)
            assertEquals(listOf(7), page().ids())
            assertEquals(key.feed.start + 1, page().next)
            assertTrue(page().retryAppend)
            model.append(key)
            advanceUntilIdle()
            assertEquals(listOf(key.feed.start, key.feed.start + 1), pages(key))

            fail = false
            model.retry(key)
            advanceUntilIdle()
            assertEquals(listOf(7, 8), page().ids())
            assertEquals(key.feed.start + 2, page().next)
            assertTrue(page().over)
            assertFalse(page().retryAppend)
            assertNull(page().error)
            assertEquals(true, model.state.value.favoriteSnapshots[articleIdentity(first)])
            assertEquals(listOf(key.feed.start, key.feed.start + 1, key.feed.start + 1), pages(key))
        }
    }

    @Test
    fun reducerIgnoresCancelledRefreshAndAnIdenticalRevisionFromAnotherSession() {
        val key = PageKey(Feed.UNREAD)
        val initial = WanState(unread = 9)
        val request = FeedReducer.refresh(initial, key)
        val loading = FeedReducer.begin(initial, request)
        val cancelled = FeedReducer.cancel(loading, key)
        val retry = FeedReducer.refresh(cancelled, key)
        val reloading = FeedReducer.begin(cancelled, retry)
        val newSession = loading.copy(session = 1)
        val response = FeedPage(emptyList(), key.feed.start + 1, false)
        for (state in listOf(cancelled, reloading, newSession)) {
            assertEquals(state, FeedReducer.success(state, request, response, signedIn = true))
            assertEquals(state, FeedReducer.failure(state, request, WanFailure.LoginRequired))
            assertEquals(9, state.unread)
        }
        val accepted = FeedReducer.success(reloading, retry, response, signedIn = true)
        assertEquals(0, accepted.unread)
        assertFalse(accepted.pages.getValue(key).loading)
        assertEquals(accepted, FeedReducer.failure(accepted, retry, WanFailure.Timeout))
    }

    @Test
    fun guestPrivatePageKeepsItsOneBasedCursorWithoutNetwork() = check {
        val model = model { _, _ -> error("游客不应请求私有页面") }
        model.storage.saveUser(User())
        val key = PageKey(Feed.UNREAD)
        model.enter(key)
        model.retry(key)
        model.append(key)
        advanceUntilIdle()
        val page = model.state.value.pages.getValue(key)
        assertEquals(WanFailure.LoginRequired, page.error)
        assertEquals(1, page.next)
        assertFalse(page.loading)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun immediateFeedFixtureDoesNotIntroduceAnExtraSuspension() = check {
        val api = fakeWanApi(mutableListOf()) { _, _ -> articlePage(true) }
        val result = async(start = CoroutineStart.UNDISPATCHED) { api.articles(0).wanValue() }

        assertTrue("同步夹具不应额外排队，影响取消与刷新顺序", result.isCompleted)
        assertTrue(result.await().over)
    }

    @Test
    fun homeLatestRefreshDropsSlowSuccessAndSlowFailureFromStaleRequest() = check {
        val slowSuccessGate = CompletableDeferred<Unit>()
        val slowFailureGate = CompletableDeferred<Unit>()
        var round = 0
        val model = model { key, _ ->
            assertEquals(PageKey(Feed.HOME), key)
            when (++round) {
                1 -> withContext(NonCancellable) {
                    slowSuccessGate.await()
                    articlePage(false, Article(101, "慢响应A", "https://example.com/a"))
                }
                2 -> articlePage(true, Article(202, "快响应B", "https://example.com/b"))
                3 -> withContext(NonCancellable) {
                    slowFailureGate.await()
                    throw WanFailure.LoginRequired
                }
                else -> articlePage(false, Article(303, "最新C", "https://example.com/c", collect = true))
            }
        }
        val key = PageKey(Feed.HOME)
        model.refresh(key, forceExtras = false)
        runCurrent()
        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        // 迟到的旧成功不能覆盖快速结果 B。
        slowSuccessGate.complete(Unit)
        advanceUntilIdle()
        val stateAfterB = model.state.value.pages.getValue(key)
        assertEquals(listOf(202), stateAfterB.ids())
        assertTrue(stateAfterB.over)
        assertFalse(stateAfterB.loading)

        // 迟到的旧非取消登录失效异常不能覆盖 C，也不触发登出。
        model.refresh(key, forceExtras = false)
        runCurrent()
        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        slowFailureGate.complete(Unit)
        advanceUntilIdle()
        val stateAfterC = model.state.value.pages.getValue(key)
        assertEquals(listOf(303), stateAfterC.ids())
        assertFalse(stateAfterC.over)
        assertFalse(stateAfterC.loading)
        assertEquals(99, model.storage.user.value.id)
        assertNull(stateAfterC.error)
    }

    @Test
    fun searchAndScopedWxLatestRefreshEnforceStartPageAndLatestWins() = check {
        val searchGate = CompletableDeferred<Unit>()
        val wxGate = CompletableDeferred<Unit>()
        var searchRound = 0
        var wxRound = 0
        val model = model { key, _ ->
            when (key.feed) {
                Feed.SEARCH -> when (++searchRound) {
                    1 -> withContext(NonCancellable) {
                        searchGate.await()
                        articlePage(false, Article(1, "旧搜索", ""))
                    }
                    else -> articlePage(true, Article(2, "新搜索", ""))
                }
                Feed.WX -> when (++wxRound) {
                    1 -> withContext(NonCancellable) {
                        wxGate.await()
                        articlePage(false, Article(10, "旧公号", ""))
                    }
                    else -> articlePage(false, Article(20, "新公号", ""))
                }
                else -> error("意外的列表请求：$key")
            }
        }
        val searchKey = PageKey(Feed.SEARCH, query = "Kotlin")
        val wxKey = PageKey(Feed.WX, id = 408, query = "Compose")
        model.refresh(searchKey)
        runCurrent()
        model.refresh(searchKey)
        advanceUntilIdle()
        searchGate.complete(Unit)
        advanceUntilIdle()
        val searchState = model.state.value.pages.getValue(searchKey)
        assertEquals(listOf(2), searchState.ids())
        assertTrue(searchState.over)
        assertEquals(listOf(0, 0), pages(searchKey))

        model.refresh(wxKey)
        runCurrent()
        model.refresh(wxKey)
        advanceUntilIdle()
        wxGate.complete(Unit)
        advanceUntilIdle()
        val wxState = model.state.value.pages.getValue(wxKey)
        assertEquals(listOf(20), wxState.ids())
        assertEquals(2, wxState.next)
        assertEquals(listOf(1, 1), pages(wxKey))
    }

    @Test
    fun homeRefreshInterruptsSlowAppendWithoutTailPollution() = check {
        val appendGate = CompletableDeferred<Unit>()
        var refreshRound = 0
        val model = model { key, page ->
            assertEquals(PageKey(Feed.HOME), key)
            if (page == 0) {
                refreshRound++
                if (refreshRound == 1) {
                    articlePage(false, Article(1, "旧首屏", ""))
                } else {
                    articlePage(true, Article(100, "新首屏", ""))
                }
            } else {
                withContext(NonCancellable) {
                    appendGate.await()
                    articlePage(false, Article(999, "迟到旧第二页", ""))
                }
            }
        }
        val key = PageKey(Feed.HOME)
        model.enter(key)
        advanceUntilIdle()
        model.append(key)
        runCurrent()
        assertTrue(model.state.value.pages.getValue(key).appending)

        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        appendGate.complete(Unit)
        advanceUntilIdle()

        val state = model.state.value.pages.getValue(key)
        assertEquals(listOf(100), state.ids())
        assertTrue(state.over)
        assertFalse(state.appending)
    }

    @Test
    fun homeSearchAndScopedWxRetryFailedAppendWithoutPageSkipAndDedupe() = check {
        var failArticles = true
        var failSearch = true
        var failWx = true
        val model = model { key, page ->
            when (key.feed) {
                Feed.HOME -> when (page) {
                    0 -> articlePage(false, Article(1, "首页1", ""), Article(1, "首页重复1", ""))
                    1 -> if (failArticles) throw IOException("网络波动") else articlePage(false, Article(1, "跨页重复1", ""), Article(2, "首页2", ""))
                    else -> articlePage(true)
                }
                Feed.SEARCH -> when (page) {
                    0 -> articlePage(false, Article(11, "搜索1", ""))
                    1 -> if (failSearch) throw WanFailure.Timeout else articlePage(true, Article(11, "搜索重复1", ""), Article(12, "搜索2", ""))
                    else -> articlePage(true)
                }
                Feed.WX -> when (page) {
                    1 -> articlePage(false, Article(21, "公号1", ""))
                    2 -> if (failWx) throw IOException("超时") else articlePage(true, Article(22, "公号2", ""))
                    else -> articlePage(true)
                }
                else -> error("意外的列表请求：$key")
            }
        }
        val homeKey = PageKey(Feed.HOME)
        val searchKey = PageKey(Feed.SEARCH, query = "Dawn")
        val wxKey = PageKey(Feed.WX, id = 408, query = "Page")

        model.enter(homeKey)
        advanceUntilIdle()
        assertEquals(listOf(1), model.state.value.pages.getValue(homeKey).ids())
        model.append(homeKey)
        advanceUntilIdle()
        assertNotNull(model.state.value.pages.getValue(homeKey).error)
        assertTrue(model.state.value.pages.getValue(homeKey).retryAppend)
        assertEquals(1, model.state.value.pages.getValue(homeKey).next)
        failArticles = false
        model.retry(homeKey)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.state.value.pages.getValue(homeKey).ids())
        assertEquals(listOf(0, 1, 1), pages(homeKey))

        model.refresh(searchKey)
        advanceUntilIdle()
        model.append(searchKey)
        advanceUntilIdle()
        assertNotNull(model.state.value.pages.getValue(searchKey).error)
        failSearch = false
        model.retry(searchKey)
        advanceUntilIdle()
        assertEquals(listOf(11, 12), model.state.value.pages.getValue(searchKey).ids())
        assertEquals(listOf(0, 1, 1), pages(searchKey))

        model.refresh(wxKey)
        advanceUntilIdle()
        model.append(wxKey)
        advanceUntilIdle()
        assertNotNull(model.state.value.pages.getValue(wxKey).error)
        assertEquals(2, model.state.value.pages.getValue(wxKey).next)
        failWx = false
        model.retry(wxKey)
        advanceUntilIdle()
        assertEquals(listOf(21, 22), model.state.value.pages.getValue(wxKey).ids())
        assertEquals(listOf(1, 2, 2), pages(wxKey))
    }

    @Test
    fun cancelRunningRefreshAndAppendKeepsContentAndAllowsReload() = check {
        val gate = CompletableDeferred<Unit>()
        var blockAppend = false
        var blockRefresh = false
        val model = model { key, page ->
            assertEquals(PageKey(Feed.HOME), key)
            if (page == 0 && blockRefresh) {
                gate.await()
            } else if (page == 1 && blockAppend) {
                gate.await()
            }
            articlePage(false, Article(page + 1, "", ""))
        }
        val key = PageKey(Feed.HOME)
        model.enter(key)
        advanceUntilIdle()
        assertEquals(listOf(1), model.state.value.pages.getValue(key).ids())

        // 在途追加被取消后保留第一页内容，随后可继续追加。
        blockAppend = true
        model.append(key)
        runCurrent()
        assertTrue(model.state.value.pages.getValue(key).appending)
        model.cancel(key)
        advanceUntilIdle()
        val afterCancelAppend = model.state.value.pages.getValue(key)
        assertEquals(listOf(1), afterCancelAppend.ids())
        assertTrue(afterCancelAppend.cancelled)
        assertFalse(afterCancelAppend.appending)
        blockAppend = false
        model.append(key)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.state.value.pages.getValue(key).ids())

        // 在途刷新被取消后保留已有两页内容，并可再次刷新。
        blockRefresh = true
        model.refresh(key, forceExtras = false)
        runCurrent()
        assertTrue(model.state.value.pages.getValue(key).loading)
        model.cancel(key)
        advanceUntilIdle()
        val afterCancelRefresh = model.state.value.pages.getValue(key)
        assertEquals(listOf(1, 2), afterCancelRefresh.ids())
        assertTrue(afterCancelRefresh.cancelled)
        assertFalse(afterCancelRefresh.loading)
        blockRefresh = false
        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        assertEquals(listOf(1), model.state.value.pages.getValue(key).ids())
        assertFalse(model.state.value.pages.getValue(key).cancelled)
    }

    @Test
    fun viewModelStoreClearCancelsInFlightAndStopsFurtherRequests() = check {
        val gate = CompletableDeferred<Unit>()
        var blockAppend = false
        var childJobRef: kotlinx.coroutines.Job? = null
        val model = model { key, page ->
            assertEquals(PageKey(Feed.HOME), key)
            if (page == 1 && blockAppend) {
                childJobRef = currentCoroutineContext().job
                withContext(NonCancellable) {
                    gate.await()
                    articlePage(false, Article(2, "", ""))
                }
            } else {
                articlePage(false, Article(1, "", ""))
            }
        }
        val store = ViewModelStore().apply { put("wan", model) }
        val key = PageKey(Feed.HOME)
        model.enter(key)
        advanceUntilIdle()
        blockAppend = true
        model.append(key)
        runCurrent()
        val inFlightJob = childJobRef
        assertNotNull(inFlightJob)

        store.clear()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(inFlightJob!!.isCancelled)
        assertEquals(listOf(1), model.state.value.pages.getValue(key).ids())

        // 控制器关闭后不再发起新请求，也不会把失败写回页面。
        val before = calls.size + extras.size
        model.refresh(key, forceExtras = false)
        model.append(key)
        model.retry(key)
        advanceUntilIdle()
        assertEquals(before, calls.size + extras.size)
        assertEquals(listOf(1), model.state.value.pages.getValue(key).ids())
    }

    @Test
    fun remainingFeedsUseUnifiedPagingWithTheirDeclaredOrigins() = check {
        val model = model { key, page ->
            when (key.feed) {
                Feed.WX -> articlePage(false, Article(300 + page, "", ""))
                Feed.QA -> articlePage(true, Article(400 + page, "", ""))
                else -> error("意外的列表请求：$key")
            }
        }
        val plainWxKey = PageKey(Feed.WX, id = 408)
        val qaKey = PageKey(Feed.QA)
        assertNull("未进入页面时不应提前创建状态", model.state.value.pages[plainWxKey])
        assertNull(model.state.value.pages[qaKey])

        model.enter(plainWxKey)
        model.enter(qaKey)
        advanceUntilIdle()
        val wxState = model.state.value.pages.getValue(plainWxKey)
        assertEquals(listOf(301), wxState.ids())
        assertEquals(2, wxState.next)
        val qaState = model.state.value.pages.getValue(qaKey)
        assertEquals(listOf(401), qaState.ids())
        assertTrue(qaState.over)
    }
}
