/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 11:20
 * @version 2.11.0
 * @description: 收藏离线队列并发与跨账号回归
 *
 * 覆盖多线程完成/失败/清理交错时内存与落盘一致、清理后在途请求不能写回旧账号编号，
 * 以及清理后水合读取已排队落盘结果；并发用例不依赖真实网络与工作线程调度器。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 收藏队列与站外编号的并发一致性。 */
@OptIn(ExperimentalCoroutinesApi::class)
class WanFavoriteConcurrencyTest {
    private val idsSerializer = MapSerializer(String.serializer(), Int.serializer())

    @Test
    fun workerConfirmsOnlyTheBoundSessionTarget() = runTest {
        val store = FakeKeyValueStore()
        val gateway = DuskFavoriteGateway(store, backgroundScope, { }, environmentId = "https://wanandroid.com/")
        val request = favoriteRequestOf(Article(77, "目标", "https://wanandroid.com/77"), USER_ID, true, "https://wanandroid.com/")
        gateway.bindSession(3L, USER_ID, "https://wanandroid.com/")
        assertTrue(gateway.submit(request).isSuccess)
        val active = gateway.pending.value.getValue(request.idempotencyKey).request
        assertEquals(active, gateway.resolveWorkerRequest(active))
        var executions = 0

        val result = gateway.runWorker(active, gateway::matchesCurrentSession, execute = { executions++; Result.success(Unit) })

        assertTrue(result.isSuccess)
        assertEquals(1, executions)
        assertEquals(true, gateway.confirmedState(request.identity))

        gateway.bindSession(4L, USER_ID, "https://wanandroid.com/")
        assertNull(gateway.resolveWorkerRequest(active))
        assertNull(gateway.resolveWorkerRequest(active.copy(revision = active.revision - 1L)))
        val staleResult = gateway.runWorker(active, gateway::matchesCurrentSession, execute = { executions++; Result.success(Unit) })
        assertTrue(staleResult.isFailure)
        assertEquals(1, executions)
    }

    @Test
    fun concurrentCompleteAndFailPersistFinalStateConsistently() = runTest {
        val store = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val gateway = DuskFavoriteGateway(store, scope, { })
        try {
            val requests = (0 until 120).map { index ->
                favoriteRequestOf(Article(1000 + index, "文章$index", "https://example.com/$index"), USER_ID, desired = true)
            }
            requests.forEach { assertTrue(gateway.submit(it).isSuccess) }
            val start = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(8)
            try {
                val tasks = requests.mapIndexed { index, request ->
                    pool.submit {
                        start.await()
                        if (index % 2 == 0) gateway.complete(request.idempotencyKey)
                        else gateway.fail(request.idempotencyKey, "失败$index")
                    }
                }
                start.countDown()
                tasks.forEach { it.get(30, TimeUnit.SECONDS) }
            } finally {
                pool.shutdownNow()
            }
            gateway.flush()

            val failed = requests.filterIndexed { index, _ -> index % 2 == 1 }
            assertEquals("完成与失败并发交错后不能丢失任何更新", failed.map { it.idempotencyKey }.toSet(), gateway.pending.value.keys)
            assertTrue(failed.all { gateway.pending.value.getValue(it.idempotencyKey).state == FavoriteSyncState.FAILED })
            val persisted = WanJson.decodeFromString(
                ListSerializer(FavoritePending.serializer()),
                store.read(KEY_PENDING).orEmpty(),
            )
            assertEquals("落盘必须是最终内存状态", gateway.pending.value.values.toSet(), persisted.filter { it.state != FavoriteSyncState.CONFIRMED }.toSet())
            assertEquals(requests.size, persisted.size)
            assertTrue(persisted.filter { it.state == FavoriteSyncState.CONFIRMED }.all { it.confirmed == true })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun concurrentResetNeverLeavesStalePendingOnDisk() = runTest {
        val store = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val gateway = DuskFavoriteGateway(store, scope, { })
        try {
            val requests = (0 until 80).map { index ->
                favoriteRequestOf(Article(2000 + index, "文章$index", "https://example.com/r$index"), USER_ID, desired = true)
            }
            requests.forEach { gateway.submit(it) }
            val start = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(6)
            try {
                val tasks = mutableListOf<java.util.concurrent.Future<*>>()
                tasks += pool.submit {
                    start.await()
                    gateway.resetSession()
                }
                requests.forEachIndexed { index, request ->
                    tasks += pool.submit {
                        start.await()
                        if (index % 2 == 0) gateway.complete(request.idempotencyKey)
                        else gateway.fail(request.idempotencyKey, "失败$index")
                    }
                }
                start.countDown()
                tasks.forEach { it.get(30, TimeUnit.SECONDS) }
            } finally {
                pool.shutdownNow()
            }
            gateway.flush()

            val persisted = WanJson.decodeFromString(
                ListSerializer(FavoritePending.serializer()),
                store.read(KEY_PENDING).orEmpty(),
            )
            assertEquals("清理与同步交错后落盘必须与内存最终状态一致", gateway.pending.value.values.toSet(), persisted.toSet())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun inFlightExternalCollectDoesNotReviveCollectionIdAfterClear() = runTest {
        val store = FakeKeyValueStore()
        val calls = mutableListOf<Pair<String, List<Any?>>>()
        val gate = CompletableDeferred<Unit>()
        val api = fakeWanApi(calls) { name, _ ->
            when (name) {
                "addCollection" -> {
                    gate.await()
                    success(CollectionReceipt(567))
                }
                else -> success(null)
            }
        }
        val ids = FavoriteCollectionIds(store, backgroundScope)
        val sync = FavoriteSync(api, ids)
        val external = Article(0, "站外文章", "https://example.com/a", linkOnly = true)
        val request = favoriteRequestOf(external, USER_ID, desired = true)

        val job = launch { sync.execute(request) }
        runCurrent()
        ids.clear()
        gate.complete(Unit)
        job.join()
        runCurrent()

        assertNull("退出登录后旧请求返回的编号不能写回", ids.id(request.identity))
        ids.flush()
        val saved = WanJson.decodeFromString(idsSerializer, store.read(KEY_COLLECTION_IDS).orEmpty())
        assertTrue("清理后的落盘不能含有旧账号编号", saved.isEmpty())
    }

    @Test
    fun hydrateDiscardsSnapshotWhenSessionClearedDuringRead() = runTest {
        val base = FakeKeyValueStore(mapOf(KEY_COLLECTION_IDS to """{"link:https://example.com/a":567}"""))
        val gate = CompletableDeferred<Unit>()
        val oldRaw = """{"link:https://example.com/a":567}"""
        val store = object : KeyValueStore by base {
            override suspend fun read(key: String): String? {
                gate.await()
                return oldRaw
            }
        }
        val ids = FavoriteCollectionIds(store, backgroundScope)
        val job = launch { ids.hydrate() }
        runCurrent()
        ids.clear()
        gate.complete(Unit)
        job.join()

        assertNull("清理前发起的恢复不能复活旧账号编号", ids.id("link:https://example.com/a"))
    }

    @Test
    fun hydrateAfterClearWaitsPendingPersistAndDoesNotReviveOldIds() = runTest {
        val store = FakeKeyValueStore(mapOf(KEY_COLLECTION_IDS to """{"article:1":10}"""))
        val ids = FavoriteCollectionIds(store, backgroundScope)

        ids.clear()
        ids.hydrate()

        assertNull("清理后水合必须读到已落盘的空映射", ids.id("article:1"))
    }

    @Test
    fun concurrentCollectionIdSaveAndClearKeepsDiskMatchedToMemory() = runTest {
        val store = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ids = FavoriteCollectionIds(store, scope)
        try {
            val identities = (0 until 40).map { "article:$it" }
            val start = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(6)
            try {
                val tasks = mutableListOf<java.util.concurrent.Future<*>>()
                tasks += pool.submit {
                    start.await()
                    ids.clear()
                }
                identities.forEachIndexed { index, identity ->
                    tasks += pool.submit {
                        start.await()
                        ids.save(identity, index + 100)
                    }
                }
                start.countDown()
                tasks.forEach { it.get(30, TimeUnit.SECONDS) }
            } finally {
                pool.shutdownNow()
            }
            ids.flush()

            val saved = WanJson.decodeFromString(idsSerializer, store.read(KEY_COLLECTION_IDS).orEmpty())
            val inMemory = identities.mapNotNull { identity -> ids.id(identity)?.let { identity to it } }.toMap()
            assertEquals("落盘必须与内存最终状态一致，不能保留清理前编号", inMemory, saved)
        } finally {
            scope.cancel()
        }
    }

    private companion object {
        /** 测试用户编号。 */
        const val USER_ID = 99

        /** 待同步记录持久化键。 */
        const val KEY_PENDING = "favorite-pending"

        /** 站外收藏编号持久化键。 */
        const val KEY_COLLECTION_IDS = "favorite-collection-ids"
    }
}
