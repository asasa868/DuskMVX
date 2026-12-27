/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 会话、缓存与收藏编号回归
 *
 * 用可挂起假接口验证退出会话、缓存、收藏编号与取消恢复的公开行为；
 * 本地存储与会话容器全部走 2.0 的 `KeyValueStore` 契约。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/** 可控挂起接口验证退出会话、缓存、收藏编号和取消恢复的公开行为。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanReviewRegressionTest {
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var respond: suspend (String, List<Any?>) -> DuskHttpResult<*> = { name, _ ->
        when (name) {
            "userInfo" -> success(UserInfo(userInfo = User(id = 99, collectIds = listOf(7))))
            "coinInfo" -> success(CoinInfo(coinCount = 123))
            "unreadCount" -> success(2)
            "addCollection" -> success(CollectionReceipt(567))
            "collections", "articles" -> articlePage(true)
            "logout", "collect", "uncollect", "uncollectOrigin" -> success(null)
            else -> success(emptyList<Nothing>())
        }
    }

    private fun model(): WanViewModel = testModel(calls) { name, values -> respond(name, values) }

    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun repeatedGuestRequestsShareOneLoginAndResumeLatestAction() = check {
        val fallback = respond
        respond = { name, args -> if (name == "login") success(User(id = 99)) else fallback(name, args) }
        val model = model()
        model.storage.saveUser(User())
        val resumed = mutableListOf<Int>()
        model.authenticated { resumed += 1 }
        val first = model.pendingEffects.value.single()
        model.notice("请稍候")
        model.authenticated { resumed += 2 }
        assertEquals(listOf(first), model.pendingEffects.value.filter { it.effect == WanEffect.Login })
        model.acknowledgeEffect(first.id)
        model.acknowledgeEffect(first.id)
        assertEquals(WanEffect.Notice("请稍候"), model.pendingEffects.value.single().effect)
        model.login("guest", "password", null) {}
        advanceUntilIdle()
        assertEquals(listOf(2), resumed)
        assertTrue(model.pendingEffects.value.isEmpty())
    }

    @Test
    fun dismissLoginClearsContinuationAndAnyUnconsumedRequest() = check {
        val fallback = respond
        respond = { name, args -> if (name == "login") success(User(id = 99)) else fallback(name, args) }
        val model = model()
        model.storage.saveUser(User())
        var resumed = false
        model.authenticated { resumed = true }
        model.dismissLogin()
        assertTrue(model.pendingEffects.value.isEmpty())
        model.authenticated {}
        assertSame(WanEffect.Login, model.pendingEffects.value.single().effect)
        model.login("guest", "password", null) {}
        advanceUntilIdle()
        assertFalse(resumed)
    }

    @Test
    fun savedIsObservableWithoutAddingAnUnacknowledgeableUiEvent() = check {
        val model = model()
        val effects = mutableListOf<WanEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.effects.collect { effects += it } }
        model.action {}
        advanceUntilIdle()
        assertEquals(listOf(WanEffect.Saved), effects)
        assertTrue(model.pendingEffects.value.isEmpty())
    }

    @Test
    fun logoutCancelsSuspendedAccountBeforeItCanRestoreTheOldUser() = check {
        val gate = CompletableDeferred<Unit>()
        val fallback = respond
        respond = { name, args -> if (name == "userInfo") gate.await(); fallback(name, args) }
        val model = model()
        model.account()
        runCurrent()
        model.logout()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, model.storage.user.value.id)
        assertEquals(0, model.state.value.coin.coinCount)
        assertTrue(model.state.value.collected.isEmpty())
    }

    @Test
    fun logoutCancelsSuspendedFavoriteWithoutGuestLoginPrompt() = check {
        val gate = CompletableDeferred<Unit>()
        val fallback = respond
        respond = { name, args -> if (name == "addCollection") { gate.await(); throw WanFailure.LoginRequired }; fallback(name, args) }
        val model = model()
        model.favorite(Article(7, "站外", "https://example.com/a"))
        runCurrent()
        model.logout()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(model.pendingEffects.value.any { it.effect == WanEffect.Login })
        assertTrue(model.state.value.collecting.isEmpty())
        assertTrue(model.state.value.favoriteOverrides.isEmpty())
    }

    @Test
    fun nonCancellableOldSessionFailureCannotRequestLogin() = check {
        val gate = CompletableDeferred<Unit>()
        val fallback = respond
        respond = { name, args -> if (name == "userInfo") withContext(NonCancellable) { gate.await(); throw WanFailure.LoginRequired } else fallback(name, args) }
        val model = model()
        model.account()
        runCurrent()
        model.logout()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, model.storage.user.value.id)
        assertFalse(model.pendingEffects.value.any { it.effect == WanEffect.Login })
    }

    @Test
    fun logoutFinishesLocalSessionAfterServerRequestEvenWhenAlreadyExpired() = check {
        val gate = CompletableDeferred<Unit>()
        val fallback = respond
        respond = { name, args -> if (name == "logout") { gate.await(); throw WanFailure.LoginRequired } else fallback(name, args) }
        val model = model()
        model.logout()
        runCurrent()
        assertEquals(99, model.storage.user.value.id)
        model.favorite(Article(7, "退出中的操作", "https://example.com/a"))
        runCurrent()
        assertFalse(calls.any { it.first == "addCollection" })
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, model.storage.user.value.id)
        assertFalse(model.state.value.actionRunning)
        assertFalse(model.pendingEffects.value.any { it.effect == WanEffect.Login })
    }

    @Test
    fun repeatedHomeEntryReusesFourExtrasUntilExplicitRefresh() = check {
        val model = model()
        repeat(3) {
            model.homeExtras()
            advanceUntilIdle()
        }
        model.enter(PageKey(Feed.HOME))
        advanceUntilIdle()
        for (name in listOf("banners", "top", "hotkeys", "popularQuestions")) assertEquals(name, 1, calls.count { it.first == name })
    }

    @Test
    fun officialBlogAndQuestionUseResponseArticleIdInsteadOfNumericUrl() = check {
        val model = model()
        for (link in listOf("https://wanandroid.com/blog/show/999", "https://www.wanandroid.com/wenda/show/888")) {
            val article = Article(7, "站内", link)
            model.favorite(article)
            advanceUntilIdle()
            assertEquals("collect" to listOf(7), calls.last { it.first in setOf("collect", "addCollection") })
            model.favorite(article)
            advanceUntilIdle()
            assertEquals("uncollectOrigin" to listOf(7), calls.last { it.first.startsWith("uncollect") })
        }
    }

    @Test
    fun externalAndMissingArticleIdsUseReturnedCollectionIdAndUndoWithoutScanning() = check {
        val model = model()
        for (article in listOf(Article.linkEntry("站外链接", "https://example.com/a"), Article(0, "无编号", "https://wanandroid.com/blog/show/123"))) {
            model.favorite(article)
            advanceUntilIdle()
            assertEquals(article.link, calls.last { it.first == "addCollection" }.second.last())
            val notice = model.pendingEffects.value.last { (it.effect as? WanEffect.Notice)?.undo != null }
            val readsBefore = calls.count { it.first == "collections" }
            model.acknowledgeEffect(notice.id)
            model.undo(requireNotNull((notice.effect as WanEffect.Notice).undo))
            advanceUntilIdle()
            assertFalse(model.pendingEffects.value.any { it.id == notice.id })
            assertEquals("uncollect" to listOf(567, -1), calls.last { it.first == "uncollect" })
            assertEquals("撤销只刷新收藏夹，不为查编号额外扫描", 1, calls.count { it.first == "collections" } - readsBefore)
        }
    }

    @Test
    fun internalCollectionUndoRestoresOriginIdRatherThanCollectionRowId() = check {
        val model = model()
        val article = Article(567, "收藏条目", "https://wanandroid.com/wenda/show/999", collect = true, originId = 7)
        model.favorite(article)
        advanceUntilIdle()
        assertEquals("uncollect" to listOf(567, 7), calls.last { it.first == "uncollect" })
        val notice = model.pendingEffects.value.last()
        model.acknowledgeEffect(notice.id)
        model.undo(requireNotNull((notice.effect as WanEffect.Notice).undo))
        advanceUntilIdle()
        assertEquals("collect" to listOf(7), calls.last { it.first == "collect" })
    }

    @Test
    fun explicitHomeRefreshReloadsExtrasAndSearchOnlyLoadsHotkeys() = check {
        val model = model()
        repeat(3) {
            model.hotkeys()
            advanceUntilIdle()
        }
        assertEquals(listOf("hotkeys"), calls.map { it.first })
        model.enter(PageKey(Feed.HOME))
        advanceUntilIdle()
        val before = calls.count { it.first == "banners" }
        model.refresh(PageKey(Feed.HOME))
        advanceUntilIdle()
        assertEquals(before + 1, calls.count { it.first == "banners" })
        assertEquals(2, calls.count { it.first == "hotkeys" })
    }

    @Test
    fun cancelledFirstPageHasExplicitStatusAndRefreshRecovers() = check {
        val gate = CompletableDeferred<Unit>()
        val fallback = respond
        respond = { name, args -> if (name == "articles") gate.await(); fallback(name, args) }
        val model = model()
        val key = PageKey(Feed.HOME)
        model.enter(key)
        runCurrent()
        model.cancel(key)
        advanceUntilIdle()
        val cancelled = model.state.value.pages.getValue(key)
        assertTrue(cancelled.cancelled)
        assertFalse(cancelled.loading)
        assertNull(cancelled.error)
        gate.complete(Unit)
        model.refresh(key)
        advanceUntilIdle()
        assertFalse(model.state.value.pages.getValue(key).cancelled)
    }

    @Test
    fun failedAppendRetryPreservesPageAndContent() = check {
        var fail = true
        respond = { name, args ->
            when (name) {
                "articles" -> {
                    val page = args.first() as Int
                    if (page == 1 && fail) throw WanFailure.Timeout
                    articlePage(false, Article(page + 1, "", ""))
                }
                else -> success(emptyList<Nothing>())
            }
        }
        val model = model()
        val key = PageKey(Feed.HOME)
        model.enter(key)
        advanceUntilIdle()
        model.append(key)
        advanceUntilIdle()
        assertEquals(listOf(1), model.state.value.pages.getValue(key).items.map { (it as Article).id })
        assertTrue(model.state.value.pages.getValue(key).retryAppend)
        fail = false
        model.retry(key)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), model.state.value.pages.getValue(key).items.map { (it as Article).id })
        assertEquals(listOf(0, 1, 1), calls.filter { it.first == "articles" }.map { it.second.first() })
    }

    @Test
    fun pendingLoginAndUndoSurviveAbsentCollectorsUntilAcknowledged() = check {
        val model = model()
        var undone = false
        model.storage.saveUser(User())
        model.authenticated {}
        model.notice("已删除") { undone = true }
        advanceUntilIdle()
        val first = model.pendingEffects.value
        assertEquals(2, first.size)
        assertSame(WanEffect.Login, first.first().effect)
        val notice = first.last()
        model.acknowledgeEffect(notice.id)
        model.undo(requireNotNull((notice.effect as WanEffect.Notice).undo))
        advanceUntilIdle()
        assertTrue(undone)
        first.forEach { model.acknowledgeEffect(it.id) }
        assertTrue(model.pendingEffects.value.isEmpty())
    }

    @Test
    fun ignoredActionHasFeedbackAndDoesNotStartSecondOperation() = check {
        val gate = CompletableDeferred<Unit>()
        val model = model()
        var repeated = false
        model.action { gate.await() }
        runCurrent()
        model.action { repeated = true }
        runCurrent()
        assertFalse(repeated)
        assertEquals("操作正在进行，请稍后重试", (model.pendingEffects.value.last().effect as WanEffect.Notice).text)
        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun zoomPreviewPersistsOnlyWhenDraggingFinishesAndHistoryUsesCachedSnapshot() = check {
        val store = FakeKeyValueStore()
        val storage = testStorage(store)
        storage.rememberArticle(Article(7, "历史", "https://example.com/a"))
        assertSame(storage.history(), storage.history())
        assertEquals(7, storage.historyEntries.value.single().id)
        storage.previewTextZoom(125)
        assertEquals(125, storage.settings.value.textZoom)
        assertEquals(100, testStorage(store).apply { runBlocking { hydrate() } }.settings.value.textZoom)
        storage.persistSettings()
        assertEquals(125, testStorage(store).apply { runBlocking { hydrate() } }.settings.value.textZoom)
        storage.clearHistory()
        assertTrue(storage.history().isEmpty())
    }
}
