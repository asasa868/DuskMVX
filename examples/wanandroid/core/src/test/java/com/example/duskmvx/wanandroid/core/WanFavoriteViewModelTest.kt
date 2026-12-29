/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date "Created by Lzq on 2026/12/27 01:38"
 * @version 2.11.3
 * @description 收藏队列的界面反馈和登录会话隔离回归
 *
 * 使用真实队列与可暂停的后台回包，核对选中态、提示和持久化边界。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class WanFavoriteViewModelTest {
    private val article = Article(7, "文章", "https://wanandroid.com/a")
    private val identity = articleIdentity(article)
    private val base = "https://wanandroid.com/"
    private val store = FakeKeyValueStore()
    private val work = mutableListOf<FavoriteRequest>()
    private val calls = mutableListOf<Pair<String, List<Any?>>>()
    private var user = User(id = 99)
    private var onEnqueue: (FavoriteRequest) -> Unit = {}
    private lateinit var gateway: DuskFavoriteGateway
    private lateinit var model: WanViewModel
    private val notice get() = model.pendingEffects.value.last().effect as WanEffect.Notice

    private fun scenario(queueStore: KeyValueStore = store, test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val storage = testStorage().also { it.saveUser(user) }
            val api = fakeWanApi(calls) { name, _ ->
                when (name) {
                    "login" -> success(user)
                    "userInfo" -> success(UserInfo(userInfo = user))
                    "coinInfo" -> success(CoinInfo())
                    "unreadCount" -> success(0)
                    "collections" -> articlePage(true)
                    "logout" -> success(null)
                    else -> error(name)
                }
            }
            gateway = DuskFavoriteGateway(queueStore, this, {
                val request = FavoriteRequest.decode(it.payload)
                work += request
                onEnqueue(request)
            }, environmentId = base)
            gateway.bindSession(0, user.id, base)
            model = WanViewModel(WanClient(api, storage, baseUrl = base), testCookies(), gateway)
            model.watchFavoriteSync()
            advanceUntilIdle()
            test()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun acknowledgingReplacedQueueNoticeDoesNotLoseConfirmedUndo() = scenario {
        model.favorite(article)
        advanceUntilIdle()
        val queued = model.pendingEffects.value.single()
        assertTrue(gateway.complete(work.single()))
        advanceUntilIdle()
        val confirmed = model.pendingEffects.value.single()
        assertTrue(confirmed.id > queued.id)
        model.acknowledgeEffect(queued.id)
        assertEquals(confirmed, model.pendingEffects.value.single())
        val effect = confirmed.effect as WanEffect.Notice
        assertEquals("已收藏", effect.text)
        model.acknowledgeEffect(confirmed.id)
        model.undo(requireNotNull(effect.undo))
        advanceUntilIdle()
        assertEquals(listOf(true, false), work.map { it.desired })
        assertEquals("撤销已加入队列，等待同步", notice.text)
        assertNull(notice.undo)
    }

    @Test
    fun pendingAndConfirmedOverrideStaleArticleAndAccountSnapshots() = scenario {
        val stale = article.copy(collect = true)
        gateway.submit(favoriteRequestOf(article, user.id, false, base)).getOrThrow()
        assertFalse(model.isFavorite(stale))
        gateway.fail(work.single(), "断网")
        assertFalse(model.isFavorite(stale))
        assertTrue(gateway.complete(work.single()))
        assertTrue(model.favoritePending.value.isEmpty())
        assertFalse(model.isFavorite(stale))
        gateway.submit(favoriteRequestOf(article, user.id, true, base)).getOrThrow()
        assertTrue(gateway.complete(work.last()))
        assertTrue(model.isFavorite(article.copy(link = "https://wanandroid.com/new")))
    }

    @Test
    fun queueUndoFailureRetryAndConfirmationHaveDistinctFeedback() = scenario {
        model.refresh(PageKey(Feed.COLLECTIONS))
        advanceUntilIdle()
        model.favorite(article)
        model.favorite(article)
        advanceUntilIdle()
        val first = work.single()
        assertTrue(model.isFavorite(article))
        assertEquals("已加入收藏队列，等待同步", notice.text)
        val undo = requireNotNull(notice.undo)
        model.acknowledgeEffect(model.pendingEffects.value.single().id)
        model.undo(undo)
        advanceUntilIdle()
        assertEquals("撤销已加入队列，等待同步", notice.text)
        assertFalse(model.isFavorite(article))
        assertFalse(gateway.complete(first))
        assertEquals(2, work.size)
        gateway.fail(work.last(), "断网")
        advanceUntilIdle()
        assertTrue(notice.text.contains("断网"))
        assertEquals(1, model.pendingEffects.value.size)
        assertFalse(model.isFavorite(article.copy(collect = true)))
        model.retryFavorite(article)
        model.retryFavorite(article)
        advanceUntilIdle()
        assertEquals(3, work.size)
        assertEquals("重试已加入队列，等待同步", notice.text)
        assertEquals(FavoriteSyncState.PENDING, gateway.pendingFor(identity)?.state)
        assertEquals(1, calls.count { it.first == "collections" })
        assertTrue(gateway.complete(work.last()))
        advanceUntilIdle()
        assertTrue(model.favoritePending.value.isEmpty())
        assertEquals("已取消收藏", notice.text)
        assertEquals(2, calls.count { it.first == "collections" })
        model.retryFavorite(article)
        advanceUntilIdle()
        assertEquals(3, work.size)
    }

    @Test
    fun failedDurableSubmitRollsBackSelectionWithoutQueueSuccess() = scenario(object : KeyValueStore by store {
        override suspend fun write(key: String, value: String) = throw IOException("写入失败")
    }) {
        model.favorite(article)
        assertTrue(model.isFavorite(article))
        advanceUntilIdle()
        assertFalse(model.isFavorite(article))
        assertTrue(model.state.value.collecting.isEmpty())
        assertTrue(work.isEmpty())
        assertTrue(model.favoritePending.value.isEmpty())
        assertTrue(notice.text.contains("失败"))
        assertNull(notice.undo)
    }

    @Test
    fun sameUserLoginRotatesOnceAndLateWorkerCannotCompleteNewIntent() = scenario {
        model.favorite(article)
        advanceUntilIdle()
        val old = work.single()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val worker = async {
            gateway.runWorker(old, { true }) {
                started.complete(Unit)
                release.await()
                Result.success(Unit)
            }
        }
        started.await()
        try {
            model.login("same", "password", null) {}
            advanceUntilIdle()
            assertEquals(1L, gateway.sessionGeneration())
            model.favorite(article)
            advanceUntilIdle()
            assertEquals(2, work.size)
            assertEquals(1L, work.last().sessionGeneration)
        } finally {
            release.complete(Unit)
        }
        assertTrue(worker.await().isFailure)
        assertFalse(gateway.complete(old))
        assertEquals(work.last(), gateway.pendingFor(identity)?.request)
        assertNull(gateway.confirmedState(identity))
        gateway.flush()
        val restored = DuskFavoriteGateway(store, this, {}, environmentId = base)
        restored.hydrate()
        assertEquals(1L, restored.sessionGeneration())
        restored.bindSession(1, user.id, base)
        assertEquals(work.last(), restored.pendingFor(identity)?.request)
        assertNull(restored.resolveWorkerRequest(old))
    }

    @Test
    fun accountSwitchLogoutLoginAndExpirationEachRotateOnce() = scenario {
        model.favorite(article)
        advanceUntilIdle()
        val old = work.single()
        user = User(id = 42)
        model.login("other", "password", null) {}
        advanceUntilIdle()
        assertEquals(1L, gateway.sessionGeneration())
        assertFalse(gateway.complete(old))
        model.favorite(article)
        advanceUntilIdle()
        val second = work.last()
        assertEquals(42, second.userId)
        model.logout()
        advanceUntilIdle()
        assertEquals(2L, gateway.sessionGeneration())
        assertFalse(model.isFavorite(article.copy(collect = true)))
        assertNull(gateway.resolveWorkerRequest(second))
        model.login("other", "password", null) {}
        advanceUntilIdle()
        assertEquals(3L, gateway.sessionGeneration())
        model.favorite(article)
        advanceUntilIdle()
        assertFalse(gateway.complete(second))
        gateway.fail(work.last(), requireNotNull(WanFailure.LoginRequired.message))
        advanceUntilIdle()
        assertEquals(4L, gateway.sessionGeneration())
        assertEquals(0, model.storage.user.value.id)
        assertEquals(listOf(WanEffect.Login), model.pendingEffects.value.map { it.effect })
        assertNull(gateway.resolveWorkerRequest(work.last()))
    }

    @Test
    fun workerExpirationBeforeEventDoesNotRotateTwiceOrEraseOtherRecords() = scenario {
        model.favorite(article)
        advanceUntilIdle()
        val old = work.single()
        gateway.fail(old, requireNotNull(WanFailure.LoginRequired.message))
        gateway.bindSession(old.sessionGeneration + 1L, null, base)
        model.storage.saveUser(User())
        advanceUntilIdle()
        assertEquals(1L, gateway.sessionGeneration())
        assertEquals(listOf(WanEffect.Login), model.pendingEffects.value.map { it.effect })
        assertNull(gateway.pendingFor(identity))
        assertFalse(gateway.submit(old).isSuccess)
        gateway.flush()
        val restored = DuskFavoriteGateway(store, this, {}, environmentId = base)
        restored.hydrate()
        assertEquals(1L, restored.sessionGeneration())
        assertNull(restored.resolveWorkerRequest(old))
        assertTrue(store.read("favorite-pending").orEmpty().contains(identity))
    }

    @Test
    fun confirmationReplacesQueueNoticeAndKeepsUndo() = scenario {
        model.favorite(article)
        advanceUntilIdle()
        assertTrue(gateway.complete(work.single()))
        advanceUntilIdle()
        assertEquals(1, model.pendingEffects.value.size)
        assertEquals("已收藏", notice.text)
        assertTrue(model.isFavorite(article))
        val undo = requireNotNull(notice.undo)
        model.acknowledgeEffect(model.pendingEffects.value.single().id)
        model.undo(undo)
        advanceUntilIdle()
        assertEquals("撤销已加入队列，等待同步", notice.text)
        assertEquals(false, work.last().desired)
        assertFalse(model.isFavorite(article))
    }

    @Test
    fun uncertainResultKeepsReverseIntentWaitingForConfirmation() = scenario {
        model.favorite(article)
        advanceUntilIdle()
        val started = CompletableDeferred<Unit>()
        val worker = async {
            gateway.runWorker(work.single(), { true }) {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        started.await()
        worker.cancelAndJoin()
        val undo = requireNotNull(notice.undo)
        model.acknowledgeEffect(model.pendingEffects.value.single().id)
        model.undo(undo)
        advanceUntilIdle()
        assertEquals(FavoriteSyncState.AWAITING_CONFIRMATION, gateway.pendingFor(identity)?.state)
        assertEquals("收藏状态等待确认", notice.text)
        assertFalse(model.isFavorite(article.copy(collect = true)))
        model.retryFavorite(article)
        advanceUntilIdle()
        assertEquals(2, work.size)
        assertTrue(calls.none { it.first == "collections" })
    }

    @Test
    fun confirmationDuringSubmitProducesOnlyOneSuccessAndOneRefresh() = scenario {
        model.refresh(PageKey(Feed.COLLECTIONS))
        advanceUntilIdle()
        onEnqueue = { gateway.complete(it) }
        model.favorite(article)
        advanceUntilIdle()
        assertTrue(model.favoritePending.value.isEmpty())
        assertEquals(1, model.pendingEffects.value.size)
        assertEquals("已收藏", notice.text)
        assertNotNull(notice.undo)
        assertEquals(2, calls.count { it.first == "collections" })
    }

    @Test
    fun restoredSessionPublishesPersistedCollectedIdsBeforeFirstScreen() = scenario {
        model.storage.saveUser(User(id = 99, collectIds = listOf(7, 8)))
        assertEquals(emptySet<Int>(), model.state.value.collected)

        model.applyRestoredSession(3L)

        assertEquals(setOf(7, 8), model.state.value.collected)
        assertEquals(3L, model.state.value.session)
    }
}
