/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 12:10
 * @version 1.6.0
 * @description: 暮光阅读分页列表控制器迁移回归与并发竞态测试
 *
 * 验证首页、全局搜索与公众号内搜索三条路径接入通用分页列表控制器后的行为，
 * 覆盖慢前快后结果覆盖、刷新打断在途追加、追加失败不跳页重试、主动取消后恢复、
 * 视图模型销毁清理以及未迁移列表保留旧控制器行为，所有注释仅使用中文。
 */
package com.example.duskmvx.wanandroid.core

import android.content.Context
import androidx.lifecycle.ViewModelStore
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.page.PageLoadStatus
import com.lzq.dawn.page.RefreshPolicy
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.startCoroutine

/** 基于可控挂起接口验证暮光阅读首页与搜索迁移后的分页并发、错误重试、取消与清理。 */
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

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

    private fun model(): WanViewModel {
        val app = RuntimeEnvironment.getApplication() as android.app.Application
        DawnBridge.init(app)
        val prefs = app.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
        val api = Proxy.newProxyInstance(WanApi::class.java.classLoader, arrayOf(WanApi::class.java)) { _, method, args ->
            val values = args.orEmpty().dropLast(1)
            calls += method.name to values
            @Suppress("UNCHECKED_CAST")
            val continuation = args!!.last() as Continuation<JsonElement?>
            val work: suspend () -> JsonElement? = { respond(method.name, values) }
            work.startCoroutine(continuation)
            COROUTINE_SUSPENDED
        } as WanApi
        return WanViewModel(WanClient(api, WanStorage(prefs).apply { saveUser(User(id = 99)) }), PersistentCookieJar(prefs))
    }

    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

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
        model.refresh(key, forceExtras = false, policy = RefreshPolicy.LATEST)
        runCurrent()
        model.refresh(key, forceExtras = false, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        // 迟到的旧成功不能覆盖快速结果 B。
        slowSuccessGate.complete(Unit)
        advanceUntilIdle()
        val stateAfterB = model.pageListState(key)!!.value
        assertEquals(listOf(202), stateAfterB.items.map { it.int("id") })
        assertTrue(stateAfterB.endReached)
        assertSame(PageLoadStatus.Idle, stateAfterB.refreshStatus)

        // 迟到的旧非取消登录失效异常不能覆盖 C，也不触发登出。
        model.refresh(key, forceExtras = false, policy = RefreshPolicy.LATEST)
        runCurrent()
        model.refresh(key, forceExtras = false, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        slowFailureGate.complete(Unit)
        advanceUntilIdle()
        val stateAfterC = model.pageListState(key)!!.value
        assertEquals(listOf(303), stateAfterC.items.map { it.int("id") })
        assertFalse(stateAfterC.endReached)
        assertSame(PageLoadStatus.Idle, stateAfterC.refreshStatus)
        assertEquals(99, model.storage.user.value.id)
        assertNull(model.state.value.pages.getValue(key).error)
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
        model.refresh(searchKey, policy = RefreshPolicy.LATEST)
        runCurrent()
        model.refresh(searchKey, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        searchGate.complete(Unit)
        advanceUntilIdle()
        val searchState = model.pageListState(searchKey)!!.value
        assertEquals(listOf(2), searchState.items.map { it.int("id") })
        assertTrue(searchState.endReached)
        assertEquals(listOf(0, 0), calls.filter { it.first == "search" }.map { it.second[0] })

        model.refresh(wxKey, policy = RefreshPolicy.LATEST)
        runCurrent()
        model.refresh(wxKey, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        wxGate.complete(Unit)
        advanceUntilIdle()
        val wxState = model.pageListState(wxKey)!!.value
        assertEquals(listOf(20), wxState.items.map { it.int("id") })
        assertEquals(2, wxState.nextKey)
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
        assertTrue(model.pageListState(key)!!.value.isAppending)

        model.refresh(key, forceExtras = false, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        appendGate.complete(Unit)
        advanceUntilIdle()

        val state = model.pageListState(key)!!.value
        assertEquals(listOf(100), state.items.map { it.int("id") })
        assertTrue(state.endReached)
        assertSame(PageLoadStatus.Idle, state.appendStatus)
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
        assertEquals(listOf(1), model.pageListState(homeKey)!!.value.items.map { it.int("id") })
        model.append(homeKey)
        advanceUntilIdle()
        assertTrue(model.pageListState(homeKey)!!.value.appendStatus is PageLoadStatus.Error)
        assertEquals(1, model.pageListState(homeKey)!!.value.nextKey)
        failArticles = false
        model.retry(homeKey)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.pageListState(homeKey)!!.value.items.map { it.int("id") })
        assertEquals(listOf(0, 1, 1), calls.filter { it.first == "articles" }.map { it.second[0] })

        model.refresh(searchKey, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        model.append(searchKey)
        advanceUntilIdle()
        assertTrue(model.pageListState(searchKey)!!.value.appendStatus is PageLoadStatus.Error)
        failSearch = false
        model.retry(searchKey)
        advanceUntilIdle()
        assertEquals(listOf(11, 12), model.pageListState(searchKey)!!.value.items.map { it.int("id") })
        assertEquals(listOf(0, 1, 1), calls.filter { it.first == "search" }.map { it.second[0] })

        model.refresh(wxKey, policy = RefreshPolicy.LATEST)
        advanceUntilIdle()
        model.append(wxKey)
        advanceUntilIdle()
        assertTrue(model.pageListState(wxKey)!!.value.appendStatus is PageLoadStatus.Error)
        assertEquals(2, model.pageListState(wxKey)!!.value.nextKey)
        failWx = false
        model.retry(wxKey)
        advanceUntilIdle()
        assertEquals(listOf(21, 22), model.pageListState(wxKey)!!.value.items.map { it.int("id") })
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
        assertEquals(listOf(1), model.pageListState(key)!!.value.items.map { it.int("id") })

        // 在途追加被取消后保留第一页内容，随后可继续追加。
        blockAppend = true
        model.append(key)
        runCurrent()
        assertTrue(model.pageListState(key)!!.value.isAppending)
        model.cancel(key)
        advanceUntilIdle()
        val afterCancelAppend = model.pageListState(key)!!.value
        assertEquals(listOf(1), afterCancelAppend.items.map { it.int("id") })
        assertSame(PageLoadStatus.Cancelled, afterCancelAppend.appendStatus)
        blockAppend = false
        model.append(key)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.pageListState(key)!!.value.items.map { it.int("id") })

        // 在途刷新被取消后保留已有两页内容，并可再次刷新。
        blockRefresh = true
        model.refresh(key, forceExtras = false)
        runCurrent()
        assertTrue(model.pageListState(key)!!.value.isRefreshing)
        model.cancel(key)
        advanceUntilIdle()
        val afterCancelRefresh = model.pageListState(key)!!.value
        assertEquals(listOf(1, 2), afterCancelRefresh.items.map { it.int("id") })
        assertSame(PageLoadStatus.Cancelled, afterCancelRefresh.refreshStatus)
        blockRefresh = false
        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        assertEquals(listOf(1), model.pageListState(key)!!.value.items.map { it.int("id") })
        assertSame(PageLoadStatus.Idle, model.pageListState(key)!!.value.refreshStatus)
    }

    @Test
    fun viewModelStoreClearClosesControllersCancelsInFlightAndRejectsFurtherCalls() = check {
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
        assertTrue(model.tasks.value.activeByKey.isEmpty())
        val finalState = model.pageListState(key)!!.value
        assertEquals(listOf(1), finalState.items.map { it.int("id") })

        val refreshRejected = runCatching { model.refresh(key, forceExtras = false) }.exceptionOrNull()
        val appendRejected = runCatching { model.append(key) }.exceptionOrNull()
        val retryRejected = runCatching { model.retry(key) }.exceptionOrNull()
        assertTrue(refreshRejected is IllegalStateException)
        assertTrue(appendRejected is IllegalStateException)
        assertTrue(retryRejected is IllegalStateException)
    }

    @Test
    fun unmigratedFeedsKeepExistingPageControllerBehavior() = check {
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
        assertNull(model.pageListState(plainWxKey))
        assertNull(model.pageListState(qaKey))

        model.enter(plainWxKey)
        model.enter(qaKey)
        advanceUntilIdle()
        assertEquals(listOf(301), model.state.value.pages.getValue(plainWxKey).items.map { it.int("id") })
        assertEquals(2, model.state.value.pages.getValue(plainWxKey).next)
        assertEquals(listOf(401), model.state.value.pages.getValue(qaKey).items.map { it.int("id") })
        assertTrue(model.state.value.pages.getValue(qaKey).over)
    }
}
