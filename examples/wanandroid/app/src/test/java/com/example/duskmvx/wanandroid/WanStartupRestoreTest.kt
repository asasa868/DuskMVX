/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 15:18"
 * @version 2.11.5
 * @description: 示例启动水合顺序、部分失败、取消重试与会话绑定回归
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.Article
import com.example.duskmvx.wanandroid.core.DuskFavoriteGateway
import com.example.duskmvx.wanandroid.core.FavoriteCollectionIds
import com.example.duskmvx.wanandroid.core.User
import com.example.duskmvx.wanandroid.core.WanSettings
import com.example.duskmvx.wanandroid.core.WanStorage
import com.example.duskmvx.wanandroid.core.favoriteRequestOf
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.testing.fakes.FakeKeyValueStore
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WanStartupRestoreTest {
    private val base = "https://wanandroid.com/"
    private val target = base.toHttpUrl()

    @Test
    fun restoreWanStartupRestoresAllStateAndBindsPersistedUser() = runBlocking {
        val plain = FakeKeyValueStore()
        val cookieStore = FakeKeyValueStore()
        val seedScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val seedStorage = WanStorage(plain, seedScope)
            seedStorage.updateSettings { it.copy(darkMode = "dark", offlineReading = false) }
            seedStorage.saveUser(User(id = 42, nickname = "读者", collectIds = listOf(7, 8)))
            seedStorage.rememberArticle(Article(1, "本地文章", "https://wanandroid.com/1"))
            seedStorage.flush()
            val seedCookies = DuskCookieJar(cookieStore, seedScope)
            seedCookies.saveFromResponse(
                target,
                listOf(
                    Cookie.Builder()
                        .name("token")
                        .value("persisted")
                        .hostOnlyDomain("wanandroid.com")
                        .path("/")
                        .expiresAt(Long.MAX_VALUE)
                        .build(),
                ),
            )
            seedCookies.flush()
            val seedIds = FavoriteCollectionIds(plain, seedScope)
            seedIds.save("article:1", 99)
            seedIds.flush()

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val storage = WanStorage(plain, scope)
                val cookies = DuskCookieJar(cookieStore, scope)
                val collectionIds = FavoriteCollectionIds(plain, scope)
                val gateway = DuskFavoriteGateway(plain, scope, {}, collectionIds, base)
                var restoredSettings: WanSettings? = null

                val generation = restoreWanStartup(
                    storage = storage,
                    cookies = cookies,
                    collectionIds = collectionIds,
                    favoriteGateway = gateway,
                    environment = { base },
                    onStorageReady = { restoredSettings = it },
                )

                assertEquals(WanSettings(darkMode = "dark", offlineReading = false), restoredSettings)
                assertEquals(42, storage.user.value.id)
                assertEquals(listOf(7, 8), storage.user.value.collectIds)
                assertEquals("persisted", cookies.loadForRequest(target).single().value)
                assertEquals(99, collectionIds.id("article:1"))
                val request = favoriteRequestOf(
                    Article(1, "文章", "https://wanandroid.com/1"),
                    userId = 42,
                    desired = true,
                    baseUrl = base,
                ).copy(sessionGeneration = generation, environment = base)
                assertTrue("恢复完成后应绑定持久化账号", gateway.matchesCurrentSession(request))
            } finally {
                scope.cancel()
            }
        } finally {
            seedScope.cancel()
        }
    }

    @Test
    fun missingCookieAndUserDoNotBindUnknownAccount() = runBlocking {
        val plain = FakeKeyValueStore()
        val cookieStore = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val gateway = DuskFavoriteGateway(plain, scope, {}, FavoriteCollectionIds(plain, scope), base)
            val coordinator = WanStartupCoordinator()

            coordinator.restore {
                restoreWanStartup(
                    storage = WanStorage(plain, scope),
                    cookies = DuskCookieJar(cookieStore, scope),
                    collectionIds = FavoriteCollectionIds(plain, scope),
                    favoriteGateway = gateway,
                    environment = { base },
                )
            }

            assertEquals(WanStartupState.Ready(0L), coordinator.state.value)
            val request = favoriteRequestOf(
                Article(2, "文章", "https://wanandroid.com/2"),
                userId = 42,
                desired = true,
                baseUrl = base,
            ).copy(sessionGeneration = 0L, environment = base)
            assertFalse("无 Cookie 且无用户时不得绑定未知账号", gateway.matchesCurrentSession(request))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun partialFavoriteStorageFailureSurfacesAndRetrySucceeds() = runBlocking {
        val plain = FakeKeyValueStore()
        val failing = FailingReadStore(plain, "favorite-pending")
        val cookieStore = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = WanStartupCoordinator()
            coordinator.restore {
                restoreWanStartup(
                    storage = WanStorage(failing, scope),
                    cookies = DuskCookieJar(cookieStore, scope),
                    collectionIds = FavoriteCollectionIds(failing, scope),
                    favoriteGateway = DuskFavoriteGateway(failing, scope, {}, FavoriteCollectionIds(failing, scope), base),
                    environment = { base },
                )
            }

            val failed = coordinator.state.value as WanStartupState.Failed
            assertTrue(failed.error is IOException)
            assertEquals("读取失败：favorite-pending", failed.error.message)

            failing.failKey = null
            coordinator.restore {
                restoreWanStartup(
                    storage = WanStorage(failing, scope),
                    cookies = DuskCookieJar(cookieStore, scope),
                    collectionIds = FavoriteCollectionIds(failing, scope),
                    favoriteGateway = DuskFavoriteGateway(failing, scope, {}, FavoriteCollectionIds(failing, scope), base),
                    environment = { base },
                )
            }

            assertEquals(WanStartupState.Ready(0L), coordinator.state.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun slowStorageKeepsRestoringAndWorkerWaitsUntilCancellationOrRetry() = runBlocking {
        val plain = FakeKeyValueStore()
        val gate = AtomicBoolean(true)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val slow = GatedReadStore(plain, "settings", gate, started, release)
        val cookieStore = FakeKeyValueStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = WanStartupCoordinator()
            val restore = scope.launch {
                coordinator.restore {
                    restoreWanStartup(
                        storage = WanStorage(slow, scope),
                        cookies = DuskCookieJar(cookieStore, scope),
                        collectionIds = FavoriteCollectionIds(slow, scope),
                        favoriteGateway = DuskFavoriteGateway(slow, scope, {}, FavoriteCollectionIds(slow, scope), base),
                        environment = { base },
                    )
                }
            }
            withTimeout(5_000) { started.await() }
            assertEquals(WanStartupState.Restoring, coordinator.state.value)
            val worker = async { coordinator.awaitReady() }
            assertFalse("Worker 必须等待存储恢复完成", worker.isCompleted)

            restore.cancelAndJoin()
            val cancelled = coordinator.state.value as WanStartupState.Failed
            assertTrue(cancelled.error is CancellationException)
            gate.set(false)
            release.complete(Unit)
            coordinator.restore {
                restoreWanStartup(
                    storage = WanStorage(slow, scope),
                    cookies = DuskCookieJar(cookieStore, scope),
                    collectionIds = FavoriteCollectionIds(slow, scope),
                    favoriteGateway = DuskFavoriteGateway(slow, scope, {}, FavoriteCollectionIds(slow, scope), base),
                    environment = { base },
                )
            }
            assertEquals(WanStartupState.Ready(0L), coordinator.state.value)
            worker.cancelAndJoin()
        } finally {
            release.complete(Unit)
            scope.cancel()
        }
    }

    private class FailingReadStore(
        private val delegate: KeyValueStore,
        @Volatile var failKey: String?,
    ) : KeyValueStore by delegate {
        override suspend fun read(key: String): String? {
            if (key == failKey) throw IOException("读取失败：$key")
            return delegate.read(key)
        }
    }

    private class GatedReadStore(
        private val delegate: KeyValueStore,
        private val targetKey: String,
        private val blocked: AtomicBoolean,
        private val started: CompletableDeferred<Unit>,
        private val release: CompletableDeferred<Unit>,
    ) : KeyValueStore by delegate {
        override suspend fun read(key: String): String? {
            if (key == targetKey && blocked.get()) {
                started.complete(Unit)
                release.await()
            }
            return delegate.read(key)
        }
    }
}
