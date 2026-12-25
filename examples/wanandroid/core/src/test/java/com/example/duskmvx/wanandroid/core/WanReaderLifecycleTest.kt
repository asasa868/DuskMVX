/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:50
 * @version 2.11.0
 * @description: 阅读加载与会话切换回归
 *
 * 覆盖正文加载任务在 ViewModel 作用域内完成并忽略重复启动，以及会话切换后收藏事件订阅
 * 继续工作，配合句柄保留策略验证重置不会破坏跨会话订阅。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 阅读加载与收藏订阅生命周期回归。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanReaderLifecycleTest {
    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun api(calls: MutableList<Pair<String, List<Any?>>>): WanApi =
        fakeWanApi(calls) { name, _ ->
            when (name) {
                "logout" -> success(null)
                "unreadCount" -> success(0)
                else -> success(emptyList<Nothing>())
            }
        }

    @Test
    fun loadArticleRunsInViewModelScopeAndIgnoresDuplicateWhileRunning() = check {
        val gate = CompletableDeferred<Unit>()
        var fetches = 0
        val source = ArticleContentSource { url ->
            fetches++
            gate.await()
            "<p>$url</p>"
        }
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val storage = testStorage().apply { saveUser(User(id = 99)) }
        val model = WanViewModel(WanClient(api(calls), storage, content = source), testCookies())
        val article = Article(7, "文章", "https://example.com/7")

        model.loadArticle(article)
        model.loadArticle(article)
        runCurrent()
        assertEquals("同链接运行中忽略重复加载", 1, fetches)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            "加载任务随 ViewModel 作用域完成并写入正文状态",
            "<p>https://example.com/7</p>",
            model.articleResource(article).state.value.data?.html,
        )
    }

    @Test
    fun favoriteSyncSubscriptionSurvivesSessionReset() = check {
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val storage = testStorage().apply { saveUser(User(id = 99)) }
        val gateway = DuskFavoriteGateway(FakeKeyValueStore(), backgroundScope, { })
        val model = WanViewModel(WanClient(api(calls), storage), testCookies(), gateway)

        model.watchFavoriteSync()
        runCurrent()
        model.logout()
        advanceUntilIdle()
        assertEquals("退出后会话已切回游客", 0, model.storage.user.value.id)

        val request = favoriteRequestOf(Article(7, "文章", "https://example.com/a"), 99, desired = true)
        gateway.submit(request)
        gateway.fail(request.idempotencyKey, "同步失败原因")
        advanceUntilIdle()
        assertTrue(
            "会话切换后收藏事件订阅仍应继续工作",
            model.pendingEffects.value.any { (it.effect as? WanEffect.Notice)?.text == "同步失败原因" },
        )
    }
}
