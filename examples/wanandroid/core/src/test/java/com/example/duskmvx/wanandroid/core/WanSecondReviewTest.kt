/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 第二轮会话与收藏回归
 *
 * 全部断言只通过生产入口与公开状态完成：接口、存储和会话容器都使用 2.0 的测试替身，
 * 不接触 SharedPreferences、Gson 或已删除的 1.x 桥接类。
 */
package com.example.duskmvx.wanandroid.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InterruptedIOException

/** 第二轮回归只通过生产入口和公开状态验证会话与请求语义。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanSecondReviewTest {
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var respond: suspend (String, List<Any?>) -> JsonElement? = { name, _ ->
        json(
            when (name) {
                "login" -> """{"id":100,"collectIds":[]}"""
                "userInfo" -> """{"userInfo":{"id":99,"collectIds":[7]}}"""
                "coinInfo" -> "{}"
                "unreadCount" -> "0"
                "addCollection" -> """{"id":567}"""
                "collections", "articles" -> """{"datas":[],"over":true}"""
                "top" -> """[{"id":7,"title":"置顶","link":"https://wanandroid.com/blog/show/3956","collect":true}]"""
                "collect", "uncollect", "uncollectOrigin", "logout" -> "null"
                else -> "[]"
            },
        )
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
    fun bannerLinkUsesExternalCollectionAndReturnedIdForCancellation() = check {
        val model = model()
        val article = Banner(30, "轮播", url = "https://www.wanandroid.com/blog/show/3352").readerArticle()
        assertNull(internalArticleId(article))
        model.favorite(article)
        advanceUntilIdle()
        assertEquals("addCollection", calls.last().first)
        model.favorite(article)
        advanceUntilIdle()
        assertEquals("uncollect" to listOf(567, -1), calls.last { it.first.startsWith("uncollect") })
        assertFalse(calls.any { it.first == "collect" || it.first == "uncollectOrigin" })
    }

    @Test
    fun savedWebsiteUsesExternalCollectionAndHistoryKeepsLinkIdentity() = check {
        val model = model()
        val article = model.client.toolArticle(json("""{"id":6,"name":"网站","link":"https://www.wanandroid.com/navi"}""").jsonObject)
        model.storage.rememberArticle(article)
        val restored = model.storage.history().single()
        assertNull(internalArticleId(restored))
        model.favorite(restored)
        advanceUntilIdle()
        assertEquals("addCollection", calls.last().first)
        model.favorite(restored)
        advanceUntilIdle()
        assertEquals("uncollect" to listOf(567, -1), calls.last { it.first.startsWith("uncollect") })
    }

    @Test
    fun actualArticleUsesResponseIdForCollectAndCancel() = check {
        val model = model()
        val article = model.client.article(json("""{"id":32031,"title":"文章","link":"https://wanandroid.com/blog/show/3956"}""").jsonObject)
        assertEquals(32031, internalArticleId(article))
        model.favorite(article)
        advanceUntilIdle()
        assertEquals("collect" to listOf(32031), calls.last())
        model.favorite(article)
        advanceUntilIdle()
        assertEquals("uncollectOrigin" to listOf(32031), calls.last())
    }

    @Test
    fun logoutImmediatelyClearsPinnedSelectionAfterServerCompletes() = check {
        val model = model()
        model.homeExtras()
        advanceUntilIdle()
        val article = model.state.value.top.single()
        assertTrue(model.isFavorite(article))
        model.logout()
        advanceUntilIdle()
        assertFalse(model.isFavorite(article))
        assertFalse(model.isFavorite(model.state.value.top.single()))
        assertFalse(model.state.value.top.single().collect)
        assertTrue(model.state.value.favoriteSnapshots.isEmpty())
        assertTrue(model.state.value.collected.isEmpty())
        model.storage.saveUser(User(id = 100))
        assertFalse(model.isFavorite(model.state.value.top.single()))
    }

    @Test
    fun guestsNeverSelectServerSnapshotsOrCollectionRows() = check {
        val model = model()
        model.storage.saveUser(User())
        assertFalse(model.isFavorite(Article(7, "旧快照", "https://wanandroid.com/a", collect = true)))
        assertFalse(model.isFavorite(Article(567, "旧收藏", "https://wanandroid.com/b", collect = true, originId = 7)))
    }

    @Test
    fun accountExpiryClearsAllFavoriteState() = check {
        val model = model()
        model.favorite(Article(7, "文章", "https://wanandroid.com/a"))
        advanceUntilIdle()
        assertTrue(model.state.value.favoriteOverrides.isNotEmpty())
        respond = { _, _ -> throw WanFailure.LoginRequired }
        model.account()
        advanceUntilIdle()
        assertEquals(0, model.storage.user.value.id)
        assertTrue(model.state.value.collected.isEmpty())
        assertTrue(model.state.value.favoriteOverrides.isEmpty())
    }

    @Test
    fun pageExpiryClearsAllFavoriteState() = check {
        val model = model()
        model.favorite(Article(7, "文章", "https://wanandroid.com/a"))
        advanceUntilIdle()
        val fallback = respond
        respond = { name, args -> if (name == "collections") throw WanFailure.LoginRequired else fallback(name, args) }
        model.enter(PageKey(Feed.COLLECTIONS))
        advanceUntilIdle()
        assertEquals(0, model.storage.user.value.id)
        assertTrue(model.state.value.collected.isEmpty())
        assertTrue(model.state.value.favoriteOverrides.isEmpty())
    }

    @Test
    fun loginAfterExpiryDoesNotReuseThePreviousFavoriteOverrides() = check {
        val model = model()
        val article = Article(7, "文章", "https://wanandroid.com/a")
        model.favorite(article)
        advanceUntilIdle()
        val fallback = respond
        respond = { name, args -> when (name) { "userInfo" -> throw WanFailure.LoginRequired; else -> fallback(name, args) } }
        model.account()
        advanceUntilIdle()
        respond = { name, args -> if (name == "userInfo") json("""{"userInfo":{"id":100,"collectIds":[]}}""") else fallback(name, args) }
        model.login("读者", "口令", null) {}
        advanceUntilIdle()
        assertEquals(100, model.storage.user.value.id)
        assertFalse(model.isFavorite(article))
    }

    @Test
    fun failedHomeExtrasRetryOnNextEntryWhileSuccessfulEntryReusesThem() = check {
        val model = model()
        val fallback = respond
        var failed = true
        respond = { name, args -> if (failed && name in setOf("banners", "top", "popularQuestions")) throw IOException("离线") else fallback(name, args) }
        model.enter(PageKey(Feed.HOME))
        advanceUntilIdle()
        failed = false
        model.enter(PageKey(Feed.HOME))
        advanceUntilIdle()
        for (name in listOf("banners", "top", "popularQuestions")) assertEquals(name, 2, calls.count { it.first == name })
        repeat(2) {
            model.enter(PageKey(Feed.HOME))
            advanceUntilIdle()
        }
        for (name in listOf("banners", "top", "popularQuestions")) assertEquals(name, 2, calls.count { it.first == name })
    }

    @Test
    fun failedHotkeysRetryAndThenCacheSuccess() = check {
        val model = model()
        val fallback = respond
        var failed = true
        respond = { name, args -> if (failed && name == "hotkeys") throw IOException("离线") else fallback(name, args) }
        model.hotkeys()
        advanceUntilIdle()
        failed = false
        model.hotkeys()
        advanceUntilIdle()
        model.hotkeys()
        advanceUntilIdle()
        assertEquals(2, calls.count { it.first == "hotkeys" })
    }

    @Test
    fun dismissedLoginCannotReplayAnAbandonedFavorite() = check {
        val model = model()
        model.storage.saveUser(User())
        model.favorite(Article(7, "放弃的收藏", "https://wanandroid.com/a"))
        advanceUntilIdle()
        model.dismissLogin()
        model.login("读者", "口令", null) {}
        advanceUntilIdle()
        assertFalse(calls.any { it.first == "collect" || it.first == "addCollection" })
    }

    @Test
    fun explicitUndoBusinessCheckKeepsItsMessage() = check {
        val model = model()
        model.favorite(Article(7, "文章", "https://wanandroid.com/a"))
        advanceUntilIdle()
        val undo = (model.pendingEffects.value.last().effect as WanEffect.Notice).undo!!
        model.logout()
        advanceUntilIdle()
        model.undo(undo)
        advanceUntilIdle()
        assertEquals("账号已切换，无法撤销旧操作", (model.pendingEffects.value.last().effect as WanEffect.Notice).text)
        assertSame(WanFailure.Parse, wanFailure(SerializationException("损坏数据")))
    }

    @Test
    fun wholeCallAndSocketTimeoutAreBothTimeouts() {
        assertSame(WanFailure.Timeout, wanFailure(InterruptedIOException("timeout")))
        assertSame(WanFailure.Timeout, wanFailure(java.net.SocketTimeoutException("timeout")))
        assertSame(WanFailure.Offline, wanFailure(IOException("离线")))
    }

    @Test
    fun successfulUndoIsNotReportedFailedWhenFollowupReadsFail() = check {
        val model = model()
        val article = Article(7, "文章", "https://wanandroid.com/a")
        model.favorite(article)
        advanceUntilIdle()
        val notice = model.pendingEffects.value.last()
        val undo = (notice.effect as WanEffect.Notice).undo!!
        model.acknowledgeEffect(notice.id)
        val fallback = respond
        respond = { name, args -> if (name in setOf("userInfo", "collections")) throw IOException("后续读取失败") else fallback(name, args) }
        model.undo(undo)
        advanceUntilIdle()
        assertTrue(calls.any { it.first == "uncollectOrigin" })
        assertFalse(model.isFavorite(article))
        assertFalse(model.state.value.actionRunning)
        assertSame(WanFailure.Offline, model.state.value.pages.getValue(PageKey(Feed.COLLECTIONS)).error)
        assertFalse(model.pendingEffects.value.any { (it.effect as? WanEffect.Notice)?.text == WanFailure.Offline.message })
    }

    @Test
    fun cancelledOldPageFailureCannotExpireANewLoginSession() = check {
        val model = model()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val fallback = respond
        var first = true
        respond = { name, args ->
            when {
                name == "articles" && first -> {
                    first = false
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        gate.await()
                        throw WanFailure.LoginRequired
                    }
                }
                name == "userInfo" -> json("""{"userInfo":{"id":100,"collectIds":[]}}""")
                else -> fallback(name, args)
            }
        }
        model.enter(PageKey(Feed.HOME))
        runCurrent()
        model.logout()
        runCurrent()
        model.login("读者", "口令", null) {}
        runCurrent()
        model.enter(PageKey(Feed.HOME))
        runCurrent()
        assertEquals(100, model.storage.user.value.id)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(100, model.storage.user.value.id)
        assertFalse(model.pendingEffects.value.any { it.effect == WanEffect.Login })
        assertNull(model.state.value.pages[PageKey(Feed.HOME)]?.error)
    }

    @Test
    fun sessionChangeKeepsPublicRowsReadableAndReloadsThemOnNextEntry() = check {
        val model = model()
        val fallback = respond
        val key = PageKey(Feed.HOME)
        respond = { name, args ->
            when (name) {
                "articles" -> json("""{"datas":[{"id":7,"title":"公开文章","link":"https://wanandroid.com/a","collect":false}],"over":true}""")
                "userInfo" -> json("""{"userInfo":{"id":100,"collectIds":[]}}""")
                else -> fallback(name, args)
            }
        }
        model.enter(key)
        model.enter(PageKey(Feed.COLLECTIONS))
        advanceUntilIdle()
        model.login("读者", "口令", null) {}
        advanceUntilIdle()
        assertEquals("公开文章", model.state.value.pages[key]?.items?.single()?.text("title"))
        assertFalse(model.state.value.pages.getValue(key).started)
        assertFalse(model.state.value.pages.containsKey(PageKey(Feed.COLLECTIONS)))
        val before = calls.count { it.first == "articles" }
        model.enter(key)
        advanceUntilIdle()
        assertEquals(before + 1, calls.count { it.first == "articles" })
    }
}
