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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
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
import kotlinx.serialization.json.JsonElement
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
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var respond: suspend (String, List<Any?>) -> JsonElement? = { name, _ ->
        json(
            when (name) {
                "articles", "search", "wxArticles", "questions", "square" -> """{"datas":[],"over":true}"""
                else -> "[]"
            },
        )
    }

    private fun model(): WanViewModel = testModel(calls) { name, args -> respond(name, args) }

    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun FeedState.ids(): List<Int> = items.map { it.int("id") }

    @Test
    fun homeLatestRefreshDropsSlowSuccessAndSlowFailureFromStaleRequest() = check {
        val slowSuccessGate = CompletableDeferred<Unit>()
        val slowFailureGate = CompletableDeferred<Unit>()
        var round = 0
        respond = { name, _ ->
            if (name == "articles") {
                when (++round) {
                    1 -> withContext(NonCancellable) {
                        slowSuccessGate.await()
                        json("""{"datas":[{"id":101,"title":"慢响应A","link":"https://example.com/a"}],"over":false}""")
                    }
                    2 -> json("""{"datas":[{"id":202,"title":"快响应B","link":"https://example.com/b"}],"over":true}""")
                    3 -> withContext(NonCancellable) {
                        slowFailureGate.await()
                        throw WanFailure.LoginRequired
                    }
                    else -> json("""{"datas":[{"id":303,"title":"最新C","link":"https://example.com/c","collect":true}],"over":false}""")
                }
            } else {
                json("[]")
            }
        }
        val model = model()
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
        respond = { name, _ ->
            when (name) {
                "search" -> when (++searchRound) {
                    1 -> withContext(NonCancellable) {
                        searchGate.await()
                        json("""{"datas":[{"id":1,"title":"旧搜索"}],"over":false}""")
                    }
                    else -> json("""{"datas":[{"id":2,"title":"新搜索"}],"over":true}""")
                }
                "wxArticles" -> when (++wxRound) {
                    1 -> withContext(NonCancellable) {
                        wxGate.await()
                        json("""{"datas":[{"id":10,"title":"旧公号"}],"over":false}""")
                    }
                    else -> json("""{"datas":[{"id":20,"title":"新公号"}],"over":false}""")
                }
                else -> json("[]")
            }
        }
        val model = model()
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
        assertEquals(listOf(0, 0), calls.filter { it.first == "search" }.map { it.second[0] })

        model.refresh(wxKey)
        runCurrent()
        model.refresh(wxKey)
        advanceUntilIdle()
        wxGate.complete(Unit)
        advanceUntilIdle()
        val wxState = model.state.value.pages.getValue(wxKey)
        assertEquals(listOf(20), wxState.ids())
        assertEquals(2, wxState.next)
        assertEquals(listOf(1, 1), calls.filter { it.first == "wxArticles" }.map { it.second[1] })
    }

    @Test
    fun homeRefreshInterruptsSlowAppendWithoutTailPollution() = check {
        val appendGate = CompletableDeferred<Unit>()
        var refreshRound = 0
        respond = { name, args ->
            if (name == "articles") {
                val page = args[0] as Int
                if (page == 0) {
                    refreshRound++
                    if (refreshRound == 1) {
                        json("""{"datas":[{"id":1,"title":"旧首屏"}],"over":false}""")
                    } else {
                        json("""{"datas":[{"id":100,"title":"新首屏"}],"over":true}""")
                    }
                } else {
                    withContext(NonCancellable) {
                        appendGate.await()
                        json("""{"datas":[{"id":999,"title":"迟到旧第二页"}],"over":false}""")
                    }
                }
            } else {
                json("[]")
            }
        }
        val model = model()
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
        respond = { name, args ->
            when (name) {
                "articles" -> when (args[0] as Int) {
                    0 -> json("""{"datas":[{"id":1,"title":"首页1"},{"id":1,"title":"首页重复1"}],"over":false}""")
                    1 -> if (failArticles) throw IOException("网络波动") else json("""{"datas":[{"id":1,"title":"跨页重复1"},{"id":2,"title":"首页2"}],"over":false}""")
                    else -> json("""{"datas":[],"over":true}""")
                }
                "search" -> when (args[0] as Int) {
                    0 -> json("""{"datas":[{"id":11,"title":"搜索1"}],"over":false}""")
                    1 -> if (failSearch) throw WanFailure.Timeout else json("""{"datas":[{"id":11,"title":"搜索重复1"},{"id":12,"title":"搜索2"}],"over":true}""")
                    else -> json("""{"datas":[],"over":true}""")
                }
                "wxArticles" -> when (args[1] as Int) {
                    1 -> json("""{"datas":[{"id":21,"title":"公号1"}],"over":false}""")
                    2 -> if (failWx) throw IOException("超时") else json("""{"datas":[{"id":22,"title":"公号2"}],"over":true}""")
                    else -> json("""{"datas":[],"over":true}""")
                }
                else -> json("[]")
            }
        }
        val model = model()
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
        assertEquals(listOf(0, 1, 1), calls.filter { it.first == "articles" }.map { it.second[0] })

        model.refresh(searchKey)
        advanceUntilIdle()
        model.append(searchKey)
        advanceUntilIdle()
        assertNotNull(model.state.value.pages.getValue(searchKey).error)
        failSearch = false
        model.retry(searchKey)
        advanceUntilIdle()
        assertEquals(listOf(11, 12), model.state.value.pages.getValue(searchKey).ids())
        assertEquals(listOf(0, 1, 1), calls.filter { it.first == "search" }.map { it.second[0] })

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
        assertEquals(listOf(1, 2, 2), calls.filter { it.first == "wxArticles" }.map { it.second[1] })
    }

    @Test
    fun cancelRunningRefreshAndAppendKeepsContentAndAllowsReload() = check {
        val gate = CompletableDeferred<Unit>()
        var blockAppend = false
        var blockRefresh = false
        respond = { name, args ->
            if (name == "articles") {
                val page = args[0] as Int
                if (page == 0 && blockRefresh) {
                    gate.await()
                } else if (page == 1 && blockAppend) {
                    gate.await()
                }
                json("""{"datas":[{"id":${page + 1}}],"over":false}""")
            } else {
                json("[]")
            }
        }
        val model = model()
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
        respond = { name, args ->
            if (name == "articles") {
                val page = args[0] as Int
                if (page == 1 && blockAppend) {
                    childJobRef = currentCoroutineContext().job
                    withContext(NonCancellable) {
                        gate.await()
                        json("""{"datas":[{"id":2}],"over":false}""")
                    }
                } else {
                    json("""{"datas":[{"id":1}],"over":false}""")
                }
            } else {
                json("[]")
            }
        }
        val model = model()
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
        val before = calls.size
        model.refresh(key, forceExtras = false)
        model.append(key)
        model.retry(key)
        advanceUntilIdle()
        assertEquals(before, calls.size)
        assertEquals(listOf(1), model.state.value.pages.getValue(key).ids())
    }

    @Test
    fun remainingFeedsUseUnifiedPagingWithTheirDeclaredOrigins() = check {
        respond = { name, args ->
            when (name) {
                "wxArticles" -> json("""{"datas":[{"id":${300 + (args[1] as Int)}}],"over":false}""")
                "questions" -> json("""{"datas":[{"id":${400 + (args[0] as Int)}}],"over":true}""")
                else -> json("[]")
            }
        }
        val model = model()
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
