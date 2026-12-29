/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.1.0
 * @description: 断网收藏队列回归
 *
 * 覆盖入队幂等、成功清理、失败保留与重试、跨进程恢复，以及站外收藏编号的复用；
 * 入队实现用记录替身，不依赖 WorkManager 与真实网络。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import com.lzq.dusk.work.operation.DuskOperationRequest
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 收藏离线队列与同步执行。 */
class WanFavoriteQueueTest {
    private val store: KeyValueStore = FakeKeyValueStore()
    private val article = Article(7, "文章", "https://wanandroid.com/a")

    @Test
    fun submitAndDuplicateWaitForDurableRecordBeforeScheduling() = runTest {
        val release = CompletableDeferred<Unit>()
        val delayed = object : KeyValueStore by store {
            override suspend fun write(key: String, value: String) {
                release.await()
                store.write(key, value)
            }
        }
        val scheduled = mutableListOf<String>()
        val gateway = DuskFavoriteGateway(delayed, backgroundScope, { scheduled += it.payload })
        val request = favoriteRequestOf(article, USER_ID, desired = true)
        val attempts = List(2) { async(start = CoroutineStart.UNDISPATCHED) { gateway.submit(request) } }
        try {
            assertTrue("落盘前不能调度", scheduled.isEmpty())
            assertTrue("重复提交也不能提前确认", attempts.none { it.isCompleted })
            assertNull(store.read("favorite-pending"))
        } finally {
            release.complete(Unit)
        }
        attempts.forEach { assertTrue(it.await().isSuccess) }
        assertEquals(listOf(request.copy(revision = 1).encode()), scheduled)
        assertTrue(store.read("favorite-pending").orEmpty().contains(request.identity))
    }

    @Test
    fun failedPendingWriteRollsBackAndDoesNotLeakIntoNextSnapshot() = runTest {
        val error = IOException("磁盘不可写")
        val flaky = object : KeyValueStore by store {
            var fail = true
            override suspend fun write(key: String, value: String) {
                if (fail) throw error
                store.write(key, value)
            }
        }
        val scheduled = mutableListOf<String>()
        val gateway = DuskFavoriteGateway(flaky, backgroundScope, { scheduled += it.payload })
        val first = favoriteRequestOf(article, USER_ID, desired = true)
        val next = favoriteRequestOf(article.copy(id = 8), USER_ID, desired = true)
        assertEquals(error, gateway.submit(first).exceptionOrNull())
        assertTrue(gateway.pending.value.isEmpty())
        assertTrue(scheduled.isEmpty())
        flaky.fail = false
        assertTrue(gateway.submit(next).isSuccess)
        assertEquals(listOf(next.copy(revision = 1).encode()), scheduled)
        val restarted = DuskFavoriteGateway(store, backgroundScope, { })
        restarted.hydrate()
        assertEquals(setOf(next.idempotencyKey), restarted.pending.value.keys)
    }

    @Test
    fun cancelledRestoreIsNeverTreatedAsMissingData() = runTest {
        val cancelled = CancellationException("取消读取")
        val interrupted = object : KeyValueStore by store {
            override suspend fun read(key: String): String? = throw cancelled
        }
        val gateway = DuskFavoriteGateway(interrupted, backgroundScope, { })
        assertEquals(cancelled, runCatching { gateway.hydrate() }.exceptionOrNull())
    }

    @Test
    fun strictGatewayHydrateReportsStorageFailure() = runTest {
        val failure = IOException("收藏队列恢复失败")
        val interrupted = object : KeyValueStore by store {
            override suspend fun read(key: String): String? {
                if (key == "favorite-pending") throw failure
                return store.read(key)
            }
        }
        val gateway = DuskFavoriteGateway(interrupted, backgroundScope, { })

        assertSame(failure, runCatching { gateway.hydrateOrThrow() }.exceptionOrNull())
    }

    @Test
    fun strictCollectionIdHydrateReportsDecodeFailure() = runTest {
        val corrupted = FakeKeyValueStore(mapOf("favorite-collection-ids" to "{"))
        val ids = FavoriteCollectionIds(corrupted, backgroundScope)

        val failure = runCatching { ids.hydrateOrThrow() }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun sameIdempotencyKeyIsQueuedOnlyOnce() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val request = favoriteRequestOf(article, USER_ID, desired = true)

        assertTrue(gateway.submit(request).isSuccess)
        assertTrue(gateway.submit(request).isSuccess)

        assertEquals("重复收藏只入队一次", 1, enqueued.size)
        assertEquals("favorite:99:article:7:collect", enqueued.single().idempotencyKey)
        assertEquals(DuskFavoriteGateway.HANDLER_ID, enqueued.single().handlerId)
        assertEquals(FavoriteRequest.decode(enqueued.single().payload).identity, request.identity)
        assertEquals(1, gateway.pending.value.size)
        assertEquals(FavoriteSyncState.PENDING, gateway.pending.value.getValue(request.idempotencyKey).state)
    }

    @Test
    fun successfulSyncRetainsConfirmedRecordAndEmitsEvent() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val request = favoriteRequestOf(article, USER_ID, desired = true)
        gateway.submit(request)

        gateway.complete(request.idempotencyKey)

        assertTrue(gateway.pending.value.isEmpty())
        assertNull(gateway.pendingFor(request.identity))
        gateway.flush()
        val saved = store.read("favorite-pending")
        val persisted = WanJson.decodeFromString(ListSerializer(FavoritePending.serializer()), saved.orEmpty())
        assertEquals(FavoriteSyncState.CONFIRMED, persisted.single().state)
        assertEquals(true, persisted.single().confirmed)
    }

    @Test
    fun failedSyncKeepsRecordWithMessageAndCanRetry() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val request = favoriteRequestOf(article, USER_ID, desired = true)
        gateway.submit(request)

        gateway.fail(request.idempotencyKey, "网络连接不可用，请检查后重试")

        val failed = gateway.pending.value.getValue(request.idempotencyKey)
        assertEquals(FavoriteSyncState.FAILED, failed.state)
        assertEquals("网络连接不可用，请检查后重试", failed.message)
        assertEquals(request.copy(revision = 1), failed.request)

        assertTrue("失败后允许手动重试", gateway.submit(request).isSuccess)
        assertEquals("重试必须重新入队", 2, enqueued.size)
        assertEquals(FavoriteSyncState.PENDING, gateway.pending.value.getValue(request.idempotencyKey).state)
    }

    @Test
    fun longLinkIdentityStaysWithinFrameworkKeyLimit() {
        val request = favoriteRequestOf(
            Article.linkEntry("超长链接", "https://example.com/" + "a".repeat(400)),
            USER_ID,
            desired = true,
        )
        assertTrue("原始幂等键会超过框架上限", request.idempotencyKey.length > 256)
        assertEquals("摘要必须稳定", request.workKey(), request.workKey())
        assertTrue("队列键不得超过 256 字符", request.workKey().length <= 256)
    }

    @Test
    fun pendingRecordsSurviveProcessRestart() = runTest {
        val request = favoriteRequestOf(article, USER_ID, desired = false)
        val first = DuskFavoriteGateway(store, backgroundScope, { })
        first.submit(request)
        first.flush()

        val restored = DuskFavoriteGateway(store, backgroundScope, { })
        restored.hydrate()
        assertEquals(1, restored.pending.value.size)
        assertEquals(request.copy(revision = 1), restored.pending.value.getValue(request.idempotencyKey).request)
    }

    @Test
    fun newerOppositeIntentReplacesIdentityAndOldCompletionCannotClearIt() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val collect = favoriteRequestOf(article, USER_ID, desired = true, baseUrl = "https://wanandroid.com/")
        val uncollect = favoriteRequestOf(article, USER_ID, desired = false, baseUrl = "https://wanandroid.com/")

        assertTrue(gateway.submit(collect).isSuccess)
        val first = FavoriteRequest.decode(enqueued.last().payload)
        assertTrue(gateway.submit(uncollect).isSuccess)
        val latest = FavoriteRequest.decode(enqueued.last().payload)

        assertTrue("目标反转必须提升版本", latest.revision > first.revision)
        assertEquals(1, gateway.pending.value.size)
        assertFalse("旧回调不得确认最新版本", gateway.complete(first))
        assertEquals(latest.revision, gateway.pendingFor(articleIdentity(article))?.revision)
        assertTrue(gateway.complete(latest))
        assertTrue(gateway.pending.value.isEmpty())
    }

    @Test
    fun confirmedTargetIsNotQueuedAgain() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val request = favoriteRequestOf(article, USER_ID, desired = true)
        gateway.submit(request).getOrThrow()
        val executing = FavoriteRequest.decode(enqueued.single().payload)
        assertTrue(gateway.complete(executing))
        gateway.flush()

        gateway.submit(request).getOrThrow()
        assertEquals("已确认目标的同向重复提交不能再次执行", 1, enqueued.size)
        assertTrue(gateway.pending.value.isEmpty())
    }

    @Test
    fun duplicateSameTargetKeepsOneRevisionAndOneCurrentIntent() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val request = favoriteRequestOf(article, USER_ID, desired = true, baseUrl = "https://wanandroid.com/")

        gateway.submit(request)
        val revision = gateway.pendingFor(articleIdentity(article))?.revision
        gateway.submit(request)

        assertEquals(1, gateway.pending.value.size)
        assertEquals(revision, gateway.pendingFor(articleIdentity(article))?.revision)
        assertEquals(1, enqueued.size)
    }

    @Test
    fun offlineCollectThenUndoKeepsOnlyLatestDurableTargetAndOldReplyCannotClearIt() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val collect = favoriteRequestOf(article, USER_ID, true, "https://wanandroid.com/")
        val uncollect = favoriteRequestOf(article, USER_ID, false, "https://wanandroid.com/")

        gateway.submit(collect).getOrThrow()
        val old = FavoriteRequest.decode(enqueued.last().payload)
        gateway.submit(uncollect).getOrThrow()
        val latest = FavoriteRequest.decode(enqueued.last().payload)

        assertTrue(latest.revision > old.revision)
        assertFalse(gateway.complete(old))
        assertEquals(false, gateway.pendingFor(articleIdentity(article))?.desired)
        gateway.flush()
        val persisted = WanJson.decodeFromString(ListSerializer(FavoritePending.serializer()), store.read("favorite-pending").orEmpty())
        assertEquals(false, persisted.single().desired)
    }

    @Test
    fun sameTargetAfterConfirmationDoesNotScheduleAgain() = runTest {
        val enqueued = mutableListOf<DuskOperationRequest>()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        val request = favoriteRequestOf(article, USER_ID, true, "https://wanandroid.com/")

        gateway.submit(request).getOrThrow()
        gateway.complete(FavoriteRequest.decode(enqueued.single().payload))
        gateway.flush()
        gateway.submit(request).getOrThrow()

        assertEquals(1, enqueued.size)
        assertTrue(gateway.pending.value.isEmpty())
    }

    @Test
    fun hydrateRequeuesPendingRecordThatMissedEnqueueBeforeProcessExit() = runTest {
        val request = favoriteRequestOf(article, USER_ID, desired = true)
        val first = DuskFavoriteGateway(store, backgroundScope, { })
        first.submit(request)
        first.flush()

        val enqueued = mutableListOf<DuskOperationRequest>()
        val restored = DuskFavoriteGateway(store, backgroundScope, { enqueued += it })
        restored.hydrate()

        assertEquals("重启后待同步记录必须重新入队", 1, enqueued.size)
        assertEquals(request.workKey(), enqueued.single().idempotencyKey)
        assertEquals(DuskFavoriteGateway.HANDLER_ID, enqueued.single().handlerId)
        assertEquals(request.copy(revision = 1), FavoriteRequest.decode(enqueued.single().payload))
    }

    @Test
    fun externalCollectionLookupRejectsResponseWithoutOverField() = runTest {
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        fun missingOver() = com.lzq.dusk.network.http.DuskHttpResults.parseEnvelope(
            """{"code":0,"data":{"datas":[]}}""", PageBean.serializer(Article.serializer()),
        )
        val api = fakeWanApi(calls) { name, _ -> if (name == "collections") missingOver() else success(null) }
        val external = Article(0, "站外文章", "https://example.com/a", linkOnly = true)
        val result = FavoriteSync(api, FavoriteCollectionIds()).execute(favoriteRequestOf(external, USER_ID, desired = false))

        assertTrue("缺少 over 字段必须按响应结构异常失败", result.isFailure)
        assertTrue(result.exceptionOrNull() is WanFailure.Parse)
        assertEquals(listOf("collections"), calls.map { it.first })
    }

    @Test
    fun externalCollectionLookupStopsAtPageLimitWhenOverNeverArrives() = runTest {
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val api = fakeWanApi(calls) { _, _ -> articlePage(false) }
        val external = Article(0, "站外文章", "https://example.com/a", linkOnly = true)
        val result = FavoriteSync(api, FavoriteCollectionIds()).execute(favoriteRequestOf(external, USER_ID, desired = false))

        assertTrue("分页超限必须明确失败而不是无限请求", result.isFailure)
        assertTrue(result.exceptionOrNull() is WanFailure.Business)
        assertTrue(result.exceptionOrNull()!!.message.orEmpty().contains("上限"))
        assertEquals(FavoriteSync.MAX_COLLECTION_PAGES, calls.count { it.first == "collections" })
        assertEquals(
            (0 until FavoriteSync.MAX_COLLECTION_PAGES).toList(),
            calls.filter { it.first == "collections" }.map { it.second.single() as Int },
        )
    }

    @Test
    fun externalCollectionLookupFindsMatchOnLaterPage() = runTest {
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val link = "https://example.com/a"
        val api = fakeWanApi(calls) { name, args ->
            if (name == "collections") {
                if (args.single() as Int == 0) {
                    articlePage(false, Article(1, "", "https://example.com/other"))
                } else {
                    articlePage(true, Article(568, "", link))
                }
            } else {
                success(null)
            }
        }
        val external = Article(0, "站外文章", link, linkOnly = true)
        val result = FavoriteSync(api, FavoriteCollectionIds()).execute(favoriteRequestOf(external, USER_ID, desired = false))

        assertTrue(result.isSuccess)
        assertTrue(calls.any { it.first == "uncollect" && it.second == listOf(568, -1) })
    }

    @Test
    fun internalArticleCollectsAndCancelsByArticleId() = runTest {
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val api = fakeWanApi(calls) { _, _ -> success(null) }
        val sync = FavoriteSync(api, FavoriteCollectionIds())

        assertTrue(sync.execute(favoriteRequestOf(article, USER_ID, desired = true)).isSuccess)
        assertEquals("collect" to listOf(7), calls.last())
        assertTrue(sync.execute(favoriteRequestOf(article, USER_ID, desired = false)).isSuccess)
        assertEquals("uncollectOrigin" to listOf(7), calls.last())
    }

    @Test
    fun externalArticleReusesReturnedCollectionIdWhenCancelled() = runTest {
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val api = fakeWanApi(calls) { name, _ -> if (name == "addCollection") success(CollectionReceipt(567)) else success(null) }
        val ids = FavoriteCollectionIds()
        val sync = FavoriteSync(api, ids)
        val external = Article(0, "站外文章", "https://example.com/a", linkOnly = true)

        assertTrue(sync.execute(favoriteRequestOf(external, USER_ID, desired = true)).isSuccess)
        assertEquals("addCollection", calls.last().first)
        assertEquals(567, ids.id(articleIdentity(external)))
        assertTrue(sync.execute(favoriteRequestOf(external, USER_ID, desired = false)).isSuccess)
        assertEquals("uncollect" to listOf(567, -1), calls.last())
        assertTrue("站外文章不能误用站内收藏接口", calls.none { it.first == "collect" || it.first == "uncollectOrigin" })
    }

    @Test
    fun failedSyncReturnsFailureWithoutTouchingCollectionIds() = runTest {
        val api = fakeWanApi(mutableListOf()) { name, _ -> if (name == "collect") throw IOException("离线") else success(null) }
        val ids = FavoriteCollectionIds()
        val result = FavoriteSync(api, ids).execute(favoriteRequestOf(article, USER_ID, desired = true))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
        assertNull(ids.id(articleIdentity(article)))
    }

    @Test
    fun typedFailuresKeepTheirCategoryAndCancellationEscapesSync() = runTest {
        val request = favoriteRequestOf(article, USER_ID, desired = true)
        val cancelled = kotlinx.coroutines.CancellationException("取消收藏")
        val api = fakeWanApi(mutableListOf()) { _, _ -> throw cancelled }
        val error = runCatching { FavoriteSync(api, FavoriteCollectionIds()).execute(request) }.exceptionOrNull()
        org.junit.Assert.assertSame(cancelled, error)
        val timeout = fakeWanApi(mutableListOf()) { _, _ ->
            com.lzq.dusk.network.http.DuskHttpResult.NetworkFailure(java.net.SocketTimeoutException())
        }
        val result = FavoriteSync(timeout, FavoriteCollectionIds()).execute(request)
        org.junit.Assert.assertSame(WanFailure.Timeout, result.exceptionOrNull())
    }

    private companion object {
        /** 测试用户编号。 */
        const val USER_ID = 99
    }
}
