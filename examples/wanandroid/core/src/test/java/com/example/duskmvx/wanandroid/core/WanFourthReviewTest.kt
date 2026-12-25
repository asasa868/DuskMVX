/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 收口回归
 *
 * 覆盖繁忙撤销、首载恢复与旧版身份迁移；旧数据用 2.0 的存储键与 JSON 快照构造，
 * 不引入 SharedPreferences 或已删除的 1.x 依赖。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 收口回归覆盖繁忙撤销、首载恢复与旧版身份迁移。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanFourthReviewTest {
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var respond: suspend (String) -> DuskHttpResult<*> = { name ->
        when (name) {
            "login" -> success(User(id = 100, collectIds = listOf()))
            "userInfo" -> success(UserInfo(userInfo = User(id = 100, collectIds = listOf())))
            "coinInfo" -> success(CoinInfo())
            "unreadCount" -> success(0)
            "square", "articles" -> articlePage(true, Article(7, "公开内容", "https://example.com/a"))
            else -> success(emptyList<Nothing>())
        }
    }

    private fun model(user: User = User(id = 99)): WanViewModel = testModel(calls, user) { name, _ -> respond(name) }

    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun busyActionDoesNotDiscardUndo() = check {
        val model = model()
        val gate = CompletableDeferred<Unit>()
        var restored = false
        model.action { gate.await() }
        runCurrent()
        assertTrue(model.state.value.actionRunning)

        model.undo { restored = true }
        runCurrent()

        assertTrue("其他动作仍在途时撤销必须被接受", restored)
        assertTrue(model.state.value.actionRunning)
        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun undoFailureStillProducesFailureNotice() = check {
        val model = model()
        model.undo { throw WanFailure.Business(-1, "撤销失败，请重试") }
        advanceUntilIdle()
        assertTrue(model.pendingEffects.value.any { (it.effect as? WanEffect.Notice)?.text == "撤销失败，请重试" })
    }

    @Test
    fun rapidUndoRequestsAreBothRetainedAndRunSerially() = check {
        val model = model()
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<Int>()
        model.undo { order += 1; gate.await(); order += 2 }
        runCurrent()
        model.undo { order += 3 }
        runCurrent()
        assertEquals(listOf(1), order)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 3), order)
    }

    @Test
    fun sessionChangeCancelsQueuedAndRunningUndoWithoutLateNotice() = check {
        val model = model()
        val gate = CompletableDeferred<Unit>()
        var queued = false
        model.undo { gate.await() }
        model.undo { queued = true }
        runCurrent()
        model.login("读者", "口令", null) {}
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(queued)
        assertEquals(100, model.storage.user.value.id)
        assertFalse(model.pendingEffects.value.any { it.effect is WanEffect.Notice })
    }

    @Test
    fun sessionChangeMakesUnfinishedPublicFirstLoadEligibleForImmediateReload() = check {
        val model = model()
        val key = PageKey(Feed.SQUARE)
        val gate = CompletableDeferred<Unit>()
        val fallback = respond
        respond = { name -> if (name == "square" && calls.count { it.first == "square" } == 1) { gate.await(); fallback(name) } else fallback(name) }
        model.enter(key)
        runCurrent()
        assertTrue(model.state.value.pages.getValue(key).loading)

        model.login("读者", "口令", null) {}
        runCurrent()

        assertFalse("未完成首载不应保留为空内容页", model.state.value.pages.containsKey(key))
        model.enter(key)
        advanceUntilIdle()
        assertEquals("公开内容", (model.state.value.pages.getValue(key).items.single() as Article).title)
        assertEquals(2, calls.count { it.first == "square" })
        gate.complete(Unit)
    }

    @Test
    fun completedPublicRowsStayReadableUntilNextEntry() = check {
        val model = model()
        val key = PageKey(Feed.SQUARE)
        model.enter(key)
        advanceUntilIdle()
        model.login("读者", "口令", null) {}
        advanceUntilIdle()
        assertEquals(1, calls.count { it.first == "square" })
        assertEquals("公开内容", (model.state.value.pages.getValue(key).items.single() as Article).title)
        model.enter(key)
        advanceUntilIdle()
        assertEquals(2, calls.count { it.first == "square" })
    }

    @Test
    fun guestPrivateEntryDoesNotRequestOrOpenLogin() = check {
        val model = model(User())
        model.enter(PageKey(Feed.TODOS))
        advanceUntilIdle()
        assertTrue(calls.isEmpty())
        assertFalse(model.pendingEffects.value.any { it.effect == WanEffect.Login })
    }

    @Test
    fun legacyHistoryInfersLinkAndCollectionIdentityFromSavedFields() {
        val legacy = listOf(
            Article.linkEntry("旧链接", "https://example.com/link"),
            Article(77, "旧收藏文章", "https://example.com/collection", originId = 3956),
            Article(8, "旧文章", "https://example.com/article"),
        ).map { article ->
            val row = WanJson.encodeToJsonElement(Article.serializer(), article).jsonObject.toMutableMap()
            row.remove("collectionEntry")
            row.remove("linkOnly")
            JsonObject(row)
        }
        val store = FakeKeyValueStore(mapOf("history" to JsonArray(legacy).toString()))
        val rows = testStorage(store).apply { runBlocking { hydrate() } }.history()
        assertTrue(rows[0].linkOnly)
        assertNull(internalArticleId(rows[0]))
        assertTrue(rows[1].collectionEntry)
        assertEquals(3956, internalArticleId(rows[1]))
        assertFalse(rows[2].linkOnly)
        assertEquals(8, internalArticleId(rows[2]))
    }

    @Test
    fun explicitHistoryIdentitySurvivesStorageAndReaderRoundTrips() {
        val store = FakeKeyValueStore()
        val storage = testStorage(store)
        val entries = listOf(
            Article.linkEntry("链接", "https://example.com/link"),
            Article(77, "收藏链接", "https://example.com/collection", collectionEntry = true),
            Article(8, "文章", "https://example.com/article"),
        )
        entries.forEach(storage::rememberArticle)
        val restored = testStorage(store).apply { runBlocking { hydrate() } }.history().reversed().map { article ->
            WanJson.decodeFromString(Article.serializer(), WanJson.encodeToString(Article.serializer(), article))
        }
        assertEquals(entries, restored)
        assertEquals(listOf(null, null, 8), restored.map(::internalArticleId))
    }
}
