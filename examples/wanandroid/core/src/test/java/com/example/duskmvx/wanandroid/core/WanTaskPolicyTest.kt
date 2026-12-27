/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 页面任务调度策略回归
 *
 * 2.0 不再暴露 1.x 的 `TaskPolicy` 与任务表，三种策略改为通过公开页面行为验证：
 * 运行中忽略、最新获胜与并行执行都必须成立，且取消不会留下失败提示。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.network.http.DuskHttpResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 以公开状态断言三种任务策略。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanTaskPolicyTest {
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var respond: suspend (String, List<Any?>) -> DuskHttpResult<*> = { name, _ ->
        when (name) {
            "articles", "collections" -> articlePage(true, Article(1, "文章", "https://example.com/a"))
            else -> success(emptyList<Nothing>())
        }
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
    fun expiredAppendDropsPrivateRowsAndLoginResumesFromFirstPageOnlyOnce() = check {
        val key = PageKey(Feed.COLLECTIONS)
        val model = testModel(calls) { name, args ->
            when (name) {
                "collections" -> if (args.first() == 1) throw WanFailure.LoginRequired else articlePage(false, Article(7, "收藏", ""))
                "login" -> success(User(id = 99))
                "userInfo" -> success(UserInfo(userInfo = User(id = 99)))
                "coinInfo" -> success(CoinInfo())
                "unreadCount" -> success(0)
                else -> error(name)
            }
        }
        model.enter(key)
        advanceUntilIdle()
        model.append(key)
        model.append(key)
        advanceUntilIdle()
        assertNull(model.state.value.pages[key])
        assertEquals(0, model.storage.user.value.id)
        val login = model.pendingEffects.value.single()
        assertEquals(WanEffect.Login, login.effect)
        model.acknowledgeEffect(login.id)
        model.login("guest", "password", null) {}
        advanceUntilIdle()
        assertEquals(listOf(0, 1, 0), calls.filter { it.first == "collections" }.map { it.second.first() })
        assertEquals(1, model.state.value.pages.getValue(key).items.size)
        assertTrue(model.pendingEffects.value.isEmpty())
    }

    @Test
    fun runningAppendIgnoresRepeatedRequestAndKeepsSinglePageRequest() = check {
        val gate = CompletableDeferred<Unit>()
        respond = { name, args ->
            if (name == "articles" && args[0] == 0) {
                articlePage(false, Article(1, "首页1", ""))
            } else {
                withContext(NonCancellable) { gate.await() }
                articlePage(true, Article(2, "首页2", ""))
            }
        }
        val model = testModel(calls) { name, args -> respond(name, args) }
        val key = PageKey(Feed.HOME)
        model.enter(key)
        advanceUntilIdle()
        model.append(key)
        runCurrent()
        model.append(key)
        runCurrent()
        assertEquals("运行中的追加必须忽略重复请求", 1, calls.count { it.first == "articles" && it.second[0] == 1 })
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.state.value.pages.getValue(key).items.map { (it as Article).id })
        assertFalse(model.state.value.pages.getValue(key).error != null)
    }

    @Test
    fun latestRefreshWinsEvenWhenOldRequestIgnoresCancellation() = check {
        val gate = CompletableDeferred<Unit>()
        var round = 0
        respond = { name, _ ->
            if (name == "articles") {
                when (++round) {
                    1 -> withContext(NonCancellable) {
                        gate.await()
                        articlePage(false, Article(101, "慢响应", ""))
                    }
                    else -> articlePage(true, Article(202, "快响应", ""))
                }
            } else {
                success(emptyList<Nothing>())
            }
        }
        val model = testModel(calls) { name, args -> respond(name, args) }
        val key = PageKey(Feed.HOME)
        model.refresh(key, forceExtras = false)
        runCurrent()
        model.refresh(key, forceExtras = false)
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        val page = model.state.value.pages.getValue(key)
        assertEquals("迟到的旧响应不能覆盖最新结果", listOf(202), page.items.map { (it as Article).id })
        assertTrue(page.over)
        assertFalse(page.loading)
        assertNull(page.error)
    }

    @Test
    fun parallelFavoritesBothStartBeforeEitherCompletes() = check {
        val gate = CompletableDeferred<Unit>()
        respond = { name, _ ->
            if (name == "addCollection") {
                withContext(NonCancellable) { gate.await() }
                success(CollectionReceipt(1))
            } else {
                success(emptyList<Nothing>())
            }
        }
        val model = testModel(calls) { name, args -> respond(name, args) }
        model.favorite(Article.linkEntry("站外一", "https://example.com/one"))
        model.favorite(Article.linkEntry("站外二", "https://example.com/two"))
        runCurrent()
        assertEquals("不同条目的收藏必须并行执行", 2, calls.count { it.first == "addCollection" })
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(model.state.value.collecting.isEmpty())
        assertTrue(model.state.value.favoriteOverrides.values.all { it })
    }
}
